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

    print("Looking for Assignments...")

    # Search every page and embedded frame
    found = False

    for tab in context.pages:
        for frame in tab.frames:
            try:
                assignments = frame.get_by_text(
                    "Assignments",
                    exact=True
                )

                if assignments.count() > 0:
                    assignments.first.click(timeout=10000)
                    print("Clicked Assignments!")
                    found = True
                    break

            except Exception:
                continue

        if found:
            break

    if not found:
        print("Could not find Assignments automatically.")

    page.wait_for_timeout(10000)



    input("\nCheck Chrome. Press ENTER to close...")
    context.close()