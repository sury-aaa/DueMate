# DueMate

[Android beta](https://github.com/sury-aaa/DueMate/releases/tag/v1.3.0-beta.1) ? [Getting started](#getting-started) ? [Privacy](SECURITY.md) ? [Contributing](CONTRIBUTING.md) ? [MIT license](LICENSE)

DueMate turns your Microsoft Teams for Education assignments into an Android home-screen countdown. Refresh on Windows, transfer an encrypted snapshot and keep the deadlines on your phone when your laptop is off.

![Illustration of the Android dashboard and deadline widget](docs/preview.svg)

*Design preview with fictional coursework. The launcher, font size and available grid space affect the layout.*

**Public beta** ? Windows 10/11 ? Python 3.12 ? Google Chrome ? Android 8+

- View upcoming, overdue and completed assignments. The widget prioritizes the next deadline.
- Keep a local copy and schedule reminders on the phone. New assignments and changes require a fresh Windows capture and transfer.
- Use USB by default or opt into encrypted transfers on a trusted private network. The phone never needs your Teams browser session.

DueMate is an independent project. It uses the rendered English Teams interface and is unaffiliated with Microsoft. Only use it where your institution permits automation. Confirm important deadlines in Teams.

## How it works

~~~mermaid
flowchart LR
  A[Teams in Chrome] --> B[Windows collector]
  B --> C[Validated local snapshot]
  C --> D[Encrypted USB or Wi-Fi transfer]
  D --> E[Android cache]
  E --> F[Widget and reminders]
~~~

## Getting started

Download the [source archive](https://github.com/sury-aaa/DueMate/archive/refs/tags/v1.3.0-beta.1.zip) and the signed APK from the [beta release](https://github.com/sury-aaa/DueMate/releases/tag/v1.3.0-beta.1). Extract the source before running the commands. The APK alone cannot retrieve Teams data.

Use Windows, Python 3.12, Google Chrome, and an account with access to Teams Assignments. Choose a private folder outside OneDrive or other synced locations. Run these commands from the project directory in PowerShell.

```powershell
py -3.12 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe login.py
```

Complete sign-in and any MFA prompts in Chrome. Once Teams loads, press Enter in the terminal to close the browser. DueMate reuses the dedicated Chrome profile on subsequent runs.

## Refresh assignments

For interactive progress, run `.\.venv\Scripts\python.exe refresh.py`. For a local progress log, run `.\run_duemate.bat`. Both commands launch a visible window. Run only one at a time and leave Chrome open until the refresh finishes.

| Local output | Contents |
| --- | --- |
| `assignments.json` | Capture status and raw page text for Upcoming, Past due, and Completed |
| `structured_assignments.json` | Parsed upcoming, past_due and completed entries with a sync timestamp |
| `logs/refresh.log` | Progress and exit information from the batch launcher |

Refresh runs the collector and parser in one process. Each tab needs two matching reads of a visible list or a recognized English empty message such as "No upcoming assignments". Missing tabs, blank frames, unrecognized categories and timeouts fail the refresh with exit code 1 before either file is written. A Windows file lock prevents concurrent refreshes and standalone parses. Full refresh saves the previous pair in a private assignments.rollback file before replacing each JSON file atomically. A failed write restores the pair. After interruption, the next locked run restores it before proceeding. Readers needing both files should check matching last_synced values and retry while the journal exists. Keep the journal private and leave it in place for recovery. Run `python parse_assignments.py` to rebuild the structured file from the raw capture. Running `python extract_assignments.py` alone updates only the validated raw capture.

The parser reads English month and day headings, Today, Tomorrow and Yesterday, followed by titles and Due at or Submitted at times. Explicit years take priority. For yearless dates it uses the capture's local calendar date and chooses the next occurrence for Upcoming or the previous occurrence for Past due and Completed, including today. Older items can be ambiguous. Only rendered text is available. Check important deadlines in Teams.

## Structured snapshot version 1

The next successful refresh or standalone parse adds schema_version 1 and preserves the existing category arrays and display fields. Upcoming and past_due rows add local_due_at in YYYY-MM-DDTHH:MM format. Completed rows combine the displayed group date and submission time in local_submitted_at. These local values assume the Teams display timezone. The capture offset may differ from the deadline offset.

Each id is a SHA-256 fingerprint of title, subject, date, normalized time and whether the time is a deadline. Changing from Upcoming to Past due preserves this ID when those fields match. Renaming, rescheduling or submission can change it. Within a category, identical rows collapse and conflicting rows sharing an ID stop publication. Distinct Teams items with identical visible fields cannot be distinguished. Treat IDs as private and provisional until Teams identifiers are available.

## Offline tests

Run `.\.venv\Scripts\python.exe -B -m unittest -v` from the repository root. Use JDK 17 to include the Java interoperability test. Tests use fictional assignments, temporary files and mocked browser frames. No Teams sign-in is required.

## Troubleshooting

- If sign-in expires, run `login.py` again. Use `check_session.py` for a visual check.
- If Chrome reports a locked profile, close the previous DueMate window before retrying.
- If tabs are missing, open Assignments manually and check the language and layout. The inspection scripts report text lengths without printing the page contents.

## Privacy

Treat the browser profile as an active sign-in. Raw captures may include unrelated Teams text. Keep profiles, JSON, logs, and environment files private. Git exclusions do not control backup or sync software.

Git ignores all paths except explicitly reviewed project files. Review any new path before adding it to the allowlist. Never force-add local data. Check both the staged diff and outgoing history before pushing. Local Git hooks do not transfer to new clones.

## Android app and widget

Android 8 or newer. For optional Windows automation, create a Task Scheduler task for your user, select Run only when user is logged on, set At log on with a five-minute delay and no repetition, and run run_duemate.bat with the project folder as the working directory. Sleep and unlock do not trigger it. A fresh clone does not install a task. The laptop and Teams must use the same display time zone. The phone displays deadlines in its local zone.

### First use by USB

1. Run a successful refresh first. On a new installation, run the two commands below once from the project directory to create the private pairing file and encrypted update. After pairing, every successful full refresh rebuilds DueMate-update.bin.
2. Copy DueMate.apk, DueMate-pair.json and DueMate-update.bin directly to your phone by USB. Keep the pairing file secret. It contains a key sufficient to decrypt updates. Never send these files through a public link.
3. Install the APK from your file manager. If Android requires permission to install from that app, allow it only for this installation. Open DueMate, select Choose pairing file and select DueMate-pair.json. Select Import USB update and open DueMate-update.bin. Remove the pairing file from the phone's shared storage after import.
4. Select Enable reminders if offered. Use Add widget or long press on your home screen and select Widgets, then DueMate. The 4 by 2 deadline widget shows the nearest upcoming deadline, or the most recent overdue item if nothing is upcoming. The date ring fills over the final 24 hours. In that window the two-row layout uses a live countdown. A narrower layout hides the ring and a short single row prioritizes the exact time. Amber means an hour or less, coral means overdue and an asterisk marks data older than 24 hours. Tap to open the app. It may expose assignment titles to anyone who can see the screen.
5. For USB-only use, transfer and import only the new .bin after each refresh. Check the sync timestamp. The app marks data older than 24 hours as stale.

~~~powershell
.\.venv\Scripts\python.exe -B phone_sync.py pair
.\.venv\Scripts\python.exe -B phone_sync.py publish
~~~

### Optional automatic Wi-Fi updates

On your trusted home network, run Pair phone.bat and transfer the refreshed pairing file by USB. Use Pair again on the phone. To select a specific private laptop address when multiple adapters exist, run the pair command with --wifi --host followed by your laptop's private IPv4 address, then publish. Repeat pairing if the laptop address changes. For USB-only mode, rerun the two USB commands above and pair again.

With Wi-Fi enabled, publish and successful refreshes check the Windows network profile. On a Private adapter the laptop serves the encrypted update for up to an hour on TCP 43821. A second refresh within this window updates the payload without extending the original window. The HTTP endpoint /v1 sends only an AES-GCM encrypted snapshot. Other local clients could retrieve ciphertext. The phone validates it before caching assignments in app-private storage. No Microsoft session is sent. There is no firewall rule installer. If Windows blocks access or devices cannot communicate, use USB. Do not open this port to the internet.

The app requests an unmetered background job about every 15 minutes. Android can defer it. Use Sync now during the sharing window if needed. New assignments, edits and submissions appear only after a successful laptop capture and phone transfer. Missed transfers leave the existing cache intact. The phone schedules inexact local reminders at 24 hours, 6 hours, 1 hour, 15 minutes and the deadline. Android can delay alarms. Only the most recent threshold within an hour is eligible for a catch-up reminder. The countdown ticks on the home screen. The date ring, urgency colors and assignment selection update periodically or at reminder events and may lag when Android delays alarms. Check Teams for important deadlines.

### Build the Android app

Install JDK 17 and Python 3.12 on Windows. Set ANDROID_HOME to an Android SDK containing platform 35 and build tools 35.0.0. From PowerShell, run the following after reviewing the build script.

~~~powershell
.\build_android.ps1
~~~

This compiles the native Java client and signs and verifies DueMate.apk. The first build generates a local signing key in .android-tools. Protect the key and password and keep them for updates to your own builds. Local builds signed with a different key cannot update the published APK in place. Use the release APK if you want updates signed by the project.

## Beta limitations and roadmap

- English labels, inferred years, visible items and the laptop display time zone can affect results. The app cannot request missing data from Teams.
- Background execution, alarm delivery and widget sizing vary by device. Physical-device coverage is limited. The automated suite does not exercise the live Teams service or Android launcher.
- Next steps include broader date and language coverage, more reliable long-list collection and device tests for reminders, resizing and Wi-Fi recovery.

See the [privacy and security guide](SECURITY.md) before sharing a bug report. Contributions are welcome under the [MIT license](LICENSE).
