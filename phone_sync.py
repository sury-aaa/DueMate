"""Opt-in private LAN transport for DueMate. Never serve the project directory."""
import argparse
import gzip
import hmac
from urllib.request import Request, urlopen
import base64
import ipaddress
import json
import logging
import os
import socket
import subprocess
import sys
import time
from datetime import datetime
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path

from parse_assignments import OUTPUT, save_json

BASE = Path(__file__).resolve().parent
CONFIG = BASE / ".phone.json"
PAIR = BASE / "DueMate-pair.json"
PORT = 43821
AAD = b"DueMate/1"


def private(host):
    return any(ipaddress.IPv4Address(host) in ipaddress.ip_network(net)
               for net in ("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16"))


def snapshot(data):
    if data["schema_version"] != 1:
        raise ValueError("Refresh DueMate first")
    synced = datetime.fromisoformat(data["last_synced"])
    if synced.utcoffset() is None:
        raise ValueError("Missing UTC offset")
    items = []
    for category in ("upcoming", "past_due", "completed"):
        for row in data[category]:
            done = category == "completed"
            local = datetime.fromisoformat(row["local_submitted_at" if done else "local_due_at"])
            # Windows local zone at the deadline, including seasonal offset changes.
            items.append(dict(id=row["id"], title=row["title"], subject=row["subject"] or "",
                              done=done, at=int(local.timestamp() * 1000)))
    return dict(version=1, synced=int(synced.timestamp() * 1000), items=items)


def encrypt(config, data):
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    nonce = os.urandom(12)
    key = base64.b64decode(config["key"], validate=True)
    return nonce + AESGCM(key).encrypt(nonce, json.dumps(snapshot(data)).encode(), AAD)


class Endpoint(BaseHTTPRequestHandler):
    def setup(self):
        self.request.settimeout(5)
        super().setup()

    def log_message(self, *args):
        pass

    def do_GET(self):
        if self.path != "/v1" or not private(self.client_address[0]):
            self.send_error(404)
            return
        data = self.server.payload
        self.send_response(200)
        self.send_header("Content-Type", "application/octet-stream")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)


class Server(HTTPServer):
    allow_reuse_address = False

    def get_request(self):
        conn, addr = super().get_request()
        conn.settimeout(3)
        return conn, addr

    def handle_error(self, *args):
        logging.warning("Phone request interrupted")


def profile(host):
    command = ("$ErrorActionPreference='Stop';"
               "$ip=Get-NetIPAddress -AddressFamily IPv4 -IPAddress '" +
               str(ipaddress.IPv4Address(host)) +
               "'; $n=Get-NetConnectionProfile -InterfaceIndex $ip.InterfaceIndex;"
               "[Console]::OutputEncoding=[Text.Encoding]::UTF8;"
               "@{name=$n.Name;category=[string]$n.NetworkCategory}|ConvertTo-Json -Compress")
    result = subprocess.run(["powershell.exe", "-NoProfile", "-Command", command],
                            capture_output=True, timeout=20, creationflags=subprocess.CREATE_NO_WINDOW)
    return None if result.returncode else json.loads(result.stdout)


def trusted(config):
    network = profile(config["host"])
    if not network:
        return False
    if config.get("network"):
        return network["name"] == config["network"]
    return network["category"] == "Private"


def serve(config):
    if not config.get("wifi") or not private(config["host"]):
        raise ValueError("Private address required")
    with Server((config["host"], PORT), Endpoint) as server:
        server.timeout = 5
        check_at = 0
        previous = None
        while CONFIG.exists():
            if time.monotonic() >= check_at:
                if not trusted(config):
                    break
                check_at = time.monotonic() + 120
            if json.loads(CONFIG.read_text()) != config:
                break
            if not OUTPUT.with_name("assignments.rollback").exists():
                stamp = OUTPUT.stat().st_mtime_ns
                if stamp != previous:
                    server.payload = encrypt(config, json.loads(OUTPUT.read_text(encoding="utf-8")))
                    previous = stamp
                server.handle_request()
            else:
                time.sleep(1)


def relay_topic(key):
    return "dm-" + hmac.digest(key, b"DueMate/relay/1", "sha256").hex()[:40]


def relay_messages(config, data):
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    key = base64.b64decode(config["key"], validate=True)
    nonce = os.urandom(12)
    packed = gzip.compress(json.dumps(snapshot(data)).encode())
    encrypted = nonce + AESGCM(key).encrypt(nonce, packed, b"DueMate/relay-gzip/1")
    body = base64.b64encode(encrypted).decode()
    parts = [body[i:i+3800] for i in range(0, len(body), 3800)]
    if len(parts) > 64:
        raise ValueError("Relay snapshot too large")
    topic = relay_topic(key)
    for index in reversed(range(len(parts))):
        suffix = "" if index == 0 else "-" + str(index)
        yield topic + suffix, f"{len(parts)}:{parts[index]}"


def publish_relay(config, data):
    for topic, message in relay_messages(config, data):
        request = Request("https://ntfy.sh/" + topic, data=message.encode(),
                          headers={"Content-Type": "text/plain"})
        with urlopen(request, timeout=30) as response:
            if json.loads(response.read(16384)).get("message") != message:
                raise ValueError("Unexpected relay response")


def launch():
    if not CONFIG.exists():
        return
    config = json.loads(CONFIG.read_text())
    snapshot_path = BASE / "DueMate-update.bin"
    with OUTPUT.open(encoding="utf-8") as f:
        data = json.load(f)
        payload = encrypt(config, data)
    temp = snapshot_path.with_suffix(".tmp")
    temp.write_bytes(payload)
    temp.replace(snapshot_path)
    if config.get("relay"):
        try:
            publish_relay(config, data)
            logging.info("Encrypted relay upload complete")
        except Exception as exc:
            logging.warning("Relay failed (%s), retrying next refresh", type(exc).__name__)
    if not config.get("wifi", False):
        print("Encrypted USB update ready.")
        return
    if not trusted(config):
        print("Wi-Fi paused. Check the selected network and adapter address.")
        return
    try:
        with socket.create_connection((config["host"], PORT), timeout=1):
            return
    except OSError:
        pass
    if CONFIG.exists():
        subprocess.Popen([sys.executable, str(Path(__file__).resolve()), "serve"],
                         cwd=BASE, creationflags=subprocess.CREATE_NO_WINDOW,
                         stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL,
                         stderr=subprocess.DEVNULL)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("mode", choices=["pair", "serve", "publish"])
    parser.add_argument("--host")
    parser.add_argument("--wifi", action="store_true")
    parser.add_argument("--current-network", action="store_true")
    parser.add_argument("--relay", action="store_true")
    args = parser.parse_args()
    (BASE / "logs").mkdir(exist_ok=True)
    logging.basicConfig(filename=BASE / "logs/phone.log", level=logging.INFO,
                        format="%(asctime)s %(message)s")
    config = json.loads(CONFIG.read_text()) if CONFIG.exists() else {}
    if args.mode == "publish":
        launch()
    elif args.mode == "pair":
        hosts = sorted({a for a in socket.gethostbyname_ex(socket.gethostname())[2] if private(a)})
        host = args.host or (hosts[0] if len(hosts) == 1 else None)
        if host not in hosts:
            raise ValueError("Select a private adapter using --host")
        config = dict(host=host, wifi=args.wifi, key=config.get("key") or base64.b64encode(os.urandom(32)).decode())
        if args.relay:
            config.update(wifi=True, relay=True)
        save_json_config = config.copy()
        if args.current_network:
            network = profile(host)
            if not args.wifi or not network or not network["name"]:
                raise ValueError("Select a connected Wi-Fi network")
            save_json_config["network"] = network["name"]
        save_json(CONFIG, save_json_config)
        save_json(PAIR, config)
        print("Existing keys retained. For a new phone, transfer DueMate-pair.json privately.")
    else:
        serve(config)


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        logging.error("Phone sharing unavailable (%s)", type(exc).__name__)
        print("Check Wi-Fi, --host, current snapshot and logs/phone.log.")
        raise SystemExit(1) from None
