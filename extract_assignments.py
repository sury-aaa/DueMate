import logging
import sys
from datetime import datetime
from pathlib import Path

from parse_assignments import CATEGORIES, INPUT, OUTPUT, parse_capture, parse_category, save_json, save_pair, sync_lock
from safe_browser import protect_output

PROFILE = str(Path(__file__).resolve().parent / "browser_profile")


def click_text(context, text):
    for page in context.pages:
        for frame in page.frames:
            try:
                locator = frame.get_by_text(text, exact=True)
                if locator.count():
                    locator.first.click(timeout=5000)
                    return
            except Exception as exc:
                logging.debug("Click failed (%s)", type(exc).__name__)
    logging.error("Could not open %s. Check Teams sign-in and navigation.", text)
    raise RuntimeError("Navigation failed")


def read_category(context, page, category, today, previous):
    last = None
    for attempt in range(12):
        page.wait_for_timeout(4000 if attempt == 0 else 750)
        candidates = []
        for tab in context.pages:
            for frame in tab.frames:
                try:
                    if frame.parent_frame and not frame.frame_element().is_visible():
                        continue
                    text = frame.locator("body").inner_text(timeout=2000)
                    rows = parse_category(text, category, today)
                except ValueError:
                    continue
                except Exception as exc:
                    logging.debug("Frame unavailable (%s)", type(exc).__name__)
                    continue
                signature = [(row["title"], row.get("due_time"), row["subject"]) for row in rows]
                if rows and signature == previous:
                    continue
                candidates.append((rows, text, signature))
        if not candidates:
            last = None
            continue
        rows, text, signature = max(candidates, key=lambda entry: len(entry[0]))
        if rows == last:
            logging.info("%s contains %d assignments", category, len(rows))
            return {"status": "captured", "content": [{"text": text}]}, signature
        last = rows
    logging.error("%s did not load a stable list or recognized empty message.", category)
    raise RuntimeError("Incomplete capture")


def collect():
    from playwright.sync_api import sync_playwright

    with sync_playwright() as p:
        context = p.chromium.launch_persistent_context(
            user_data_dir=PROFILE, channel="chrome", headless=True, viewport=dict(width=1440, height=2400),
        )
        try:
            page = context.pages[0] if context.pages else context.new_page()
            logging.info("Loading Teams")
            page.goto("https://teams.cloud.microsoft/", wait_until="domcontentloaded", timeout=60000)
            page.wait_for_timeout(15000)
            click_text(context, "Assignments")
            page.wait_for_timeout(8000)
            now = datetime.now().astimezone()
            sections = {}
            previous = None
            for category in CATEGORIES:
                logging.info("Opening %s", category)
                click_text(context, category)
                sections[category], previous = read_category(context, page, category, now.date(), previous)
            return {"last_synced": now.isoformat(), "categories": sections}
        finally:
            context.close()


def refresh(structured=True):
    with sync_lock(INPUT, OUTPUT):
        raw = collect()
        parsed = parse_capture(raw)
        if structured:
            save_pair(INPUT, OUTPUT, raw, parsed)
        else:
            save_json(INPUT, raw)


def main(structured=False):
    protect_output()
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s",
                        stream=sys.stdout)
    try:
        refresh(structured)
    except Exception as exc:
        logging.error("Sync failed (%s). Check Chrome, sign-in, Teams layout and file permissions.",
                      type(exc).__name__)
        raise SystemExit(1) from None
    logging.info("Sync completed successfully")


if __name__ == "__main__":
    main()
