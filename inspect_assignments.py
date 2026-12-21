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
    )

    page = context.pages[0] if context.pages else context.new_page()

    page.goto(
        "https://teams.cloud.microsoft/",
        wait_until="domcontentloaded",
        timeout=60000,
    )

    print("Waiting for Teams to load...")
    page.wait_for_timeout(15000)

    print("\nOpen Assignments in the Chrome window.")
    print("Select the Upcoming tab.")
    input("Once your upcoming assignments are visible, press ENTER...")

    print("\n===== ASSIGNMENT VIEW =====\n")

    print("Visible characters:", len(page.locator("body").inner_text(timeout=30000)))



    input("\nPress ENTER to close Chrome...")
    context.close()