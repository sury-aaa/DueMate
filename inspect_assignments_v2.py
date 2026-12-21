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

    print("Waiting for Teams...")
    page.wait_for_timeout(15000)

    print("\n1. Open Assignments in Chrome.")
    print("2. Select Upcoming.")
    print("3. Make sure assignment titles are visible.")

    input("\nOnce assignments are visible, press ENTER here...")

    print("\n========== OPEN PAGES ==========")

    for i, tab in enumerate(context.pages):
        print(f"\nPAGE {i + 1}")


        try:
            print("Visible characters:", len(tab.locator("body").inner_text(timeout=10000)))
        except Exception as e:
            print("Error reading page:", type(e).__name__)

        print("\n========== FRAMES ==========")

        for j, frame in enumerate(tab.frames):
            print(f"\nFRAME {j + 1}")


            try:
                print("Visible characters:", len(frame.locator("body").inner_text(timeout=5000)))

            except Exception as e:
                print("Error reading frame:", type(e).__name__)

    input("\nPress ENTER to close Chrome...")
    context.close()