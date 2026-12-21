from pathlib import Path
from playwright.sync_api import sync_playwright
from safe_browser import protect_output

protect_output()

PROFILE = str(Path(__file__).resolve().parent / "browser_profile")

with sync_playwright() as p:
    context = p.chromium.launch_persistent_context(
        user_data_dir=PROFILE,
        channel="chrome",
        headless=False,
        args=[
            "--disable-extensions",
            "--disable-background-timer-throttling",
            "--disable-renderer-backgrounding",
        ],
    )

    page = context.pages[0] if context.pages else context.new_page()

    page.goto(
        "https://teams.microsoft.com/",
        wait_until="domcontentloaded",
        timeout=60000,
    )

    print("Chrome opened.")


    input("Check whether Teams loads, then press ENTER to close...")
    context.close()