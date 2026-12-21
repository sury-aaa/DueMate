from pathlib import Path
from playwright.sync_api import sync_playwright
from safe_browser import protect_output

protect_output()

PROFILE = str(Path(__file__).resolve().parent / "browser_profile")

with sync_playwright() as p:
    context = p.chromium.launch_persistent_context(
        user_data_dir=PROFILE,
        channel="chrome",
        headless=False
    )

    page = context.new_page()
    page.goto(
        "https://teams.microsoft.com/v2/",
        wait_until="domcontentloaded"
    )

    page.wait_for_timeout(10000)




    input("Check whether Teams is signed in, then press ENTER...")

    context.close()