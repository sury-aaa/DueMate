from pathlib import Path
from playwright.sync_api import sync_playwright
from safe_browser import protect_output

protect_output()

PROFILE = str(Path(__file__).resolve().parent / "browser_profile")

with sync_playwright() as p:
    browser = p.chromium.launch_persistent_context(
        user_data_dir=PROFILE,
        channel="chrome",
        headless=False,
    )

    page = browser.pages[0] if browser.pages else browser.new_page()

    page.on("pageerror", lambda _: print("Page error"))
    page.on("requestfailed", lambda _: print("Request failed"))

    page.goto("https://teams.microsoft.com/", wait_until="domcontentloaded")

    print("Waiting 30 seconds for Teams...")
    page.wait_for_timeout(30000)




    input("Press ENTER to close...")
    browser.close()