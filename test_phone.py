import base64
import json
import os
import subprocess
import unittest
import shutil
import tempfile
from pathlib import Path
from unittest.mock import patch
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.exceptions import InvalidTag

import phone_sync as phone
from test_assignments import sample
from parse_assignments import parse_capture


class TransferTests(unittest.TestCase):
    def setUp(self):
        self.key = os.urandom(32)
        self.config = {"host": "192.168.1.5", "key": base64.b64encode(self.key).decode()}
        self.data = parse_capture(sample())

    def test_widget_time_label(self):
        from xml.etree import ElementTree
        layout = ElementTree.parse("mobile/res/layout/agenda_row.xml")
        self.assertIsNone(layout.find(".//Chronometer"))
        ids = [v.get("{http://schemas.android.com/apk/res/android}id") for v in layout.iter("TextView")]
        self.assertIn("@+id/time_left", ids)

    def test_android_job_permissions(self):
        from xml.etree import ElementTree
        manifest = ElementTree.parse("mobile/AndroidManifest.xml")
        permissions = {entry.attrib["{http://schemas.android.com/apk/res/android}name"]
                       for entry in manifest.findall("uses-permission")}
        for name in ("INTERNET", "ACCESS_NETWORK_STATE", "RECEIVE_BOOT_COMPLETED"):
            self.assertIn("android.permission." + name, permissions)

    def test_minimal_payload(self):
        content = phone.snapshot(self.data)
        self.assertEqual(len(content["items"]), 4)
        self.assertEqual(sum(i["done"] for i in content["items"]), 1)
        for item in content["items"]:
            self.assertEqual(set(item), {"id", "title", "subject", "at", "done"})
        self.assertEqual(content["synced"], 1956501000000)

    def test_private_addresses(self):
        for address in ("127.0.0.1", "172.32.1.1", "8.8.8.8", "0.0.0.0"):
            self.assertFalse(phone.private(address))
        self.assertTrue(phone.private(self.config["host"]))

    def test_authentication(self):
        data = phone.encrypt(self.config, self.data)
        self.assertNotIn(b"Puzzle", data)
        self.assertNotEqual(data, phone.encrypt(self.config, self.data))
        with self.assertRaises(InvalidTag):
            AESGCM(self.key).decrypt(data[:12], data[12:-1]+bytes([data[-1]^1]), phone.AAD)

    def test_unpaired(self):
        with tempfile.TemporaryDirectory() as d:
            with patch.object(phone,"CONFIG",Path(d)/"missing"), patch.object(phone.subprocess,"Popen") as popen:
                phone.launch()
                popen.assert_not_called()

    @unittest.skipUnless(shutil.which("javac"), "JDK required")
    def test_java_interop(self):
        program = """
import java.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.*;
class Probe {
    public static void main(String[] args) throws Exception {
        byte[] key=Base64.getDecoder().decode(args[0]);
        byte[] msg=Base64.getDecoder().decode(args[1]);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,msg,0,12));
        if(args.length==3){
            System.out.println(Crypto.topic(key));
            System.out.print(Crypto.unpack(c,msg));
        }else System.out.print(Crypto.open(c,msg));
    }
}
"""
        with tempfile.TemporaryDirectory() as d:
            source = Path(d)/"Probe.java"
            source.write_text("package app.duemate.local;\n"+program)
            subprocess.run(["javac","-d",d,"mobile/Crypto.java",str(source)],check=True)
            payload = base64.b64encode(phone.encrypt(self.config,self.data)).decode()
            result = subprocess.check_output(["java","-cp",d,"app.duemate.local.Probe",self.config["key"],payload])
            self.assertEqual(json.loads(result),phone.snapshot(self.data))

            messages = list(phone.relay_messages(self.config, self.data))
            payload = "".join(part.split(":")[1] for _,part in reversed(messages))
            result = subprocess.check_output(["java","-cp",d,"app.duemate.local.Probe",self.config["key"],payload,"relay"])
            topic, data = result.splitlines()
            self.assertEqual(topic.decode(), messages[-1][0])
            self.assertEqual(json.loads(data), phone.snapshot(self.data))

    def test_multipart_relay(self):
        import gzip
        self.data["upcoming"][0]["title"] = os.urandom(6000).hex()
        parts = list(phone.relay_messages(self.config,self.data))
        self.assertGreater(len(parts), 1)
        self.assertTrue(all(len(message)<4096 for _,message in parts))
        body = base64.b64decode("".join(message.split(":")[1] for _,message in reversed(parts)))
        raw = AESGCM(self.key).decrypt(body[:12],body[12:],b"DueMate/relay-gzip/1")
        self.assertEqual(json.loads(gzip.decompress(raw)), phone.snapshot(self.data))

    def test_local_endpoint(self):
        import threading
        from http.client import HTTPConnection
        with phone.Server(("127.0.0.1", 0), phone.Endpoint) as server:
            server.payload = phone.encrypt(self.config, self.data)
            with patch.object(phone, "private", return_value=True):
                for path, expected in (("/v1", 200), ("/assignments.json", 404)):
                    thread = threading.Thread(target=server.handle_request, daemon=True)
                    thread.start()
                    connection = HTTPConnection(*server.server_address, timeout=5)
                    connection.request("GET", path)
                    response = connection.getresponse()
                    self.assertEqual(response.status, expected)
                    if expected == 200:
                        self.assertEqual(response.read(), server.payload)
                    connection.close()
                    thread.join(timeout=5)

    def test_selected_network(self):
        with patch.object(phone, "profile", return_value={"name":"Home","category":"Public"}):
            self.assertFalse(phone.trusted(self.config))
            self.assertFalse(phone.trusted(dict(self.config, network="Away")))
            self.assertTrue(phone.trusted(dict(self.config, network="Home")))

    def test_public_network_only_exports_file(self):
        from types import SimpleNamespace
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            config = root / ".phone.json"
            out = root / "snapshot.json"
            config.write_text(json.dumps(dict(self.config, wifi=True)))
            out.write_text(json.dumps(self.data))
            with patch.multiple(phone, BASE=root, CONFIG=config, OUTPUT=out), \
                    patch.object(phone.subprocess, "run", return_value=SimpleNamespace(returncode=1)), \
                    patch.object(phone.subprocess, "Popen") as spawn:
                phone.launch()
                spawn.assert_not_called()
                self.assertTrue((root / "DueMate-update.bin").exists())
