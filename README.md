# DueMate

**[Download Android 1.8.3](https://github.com/sury-aaa/DueMate/releases/download/v1.8.3/DueMate-1.8.3.apk)** | [Windows source ZIP](https://github.com/sury-aaa/DueMate/archive/refs/tags/v1.8.3.zip) | [Release notes](https://github.com/sury-aaa/DueMate/releases/tag/v1.8.3) | [Setup](#getting-started) | [Privacy](SECURITY.md)

See your Microsoft Teams for Education deadlines on your Android home screen. DueMate reads assignments through Chrome on Windows and sends an encrypted copy to your phone. The phone keeps your agenda and reminders available offline.

![DueMate dashboard and scrollable widget showing three fictional deadlines, including two due together](docs/preview.svg)

*Illustration of version 1.8.3 with fictional coursework. Widget sizing varies by launcher.*

**Public beta** | Windows 10/11 | Python 3.12 | Google Chrome | Android 8+

- Scroll through every captured upcoming assignment, including tasks with the same deadline. Each row shows the date, time and hours or days left.
- Check upcoming, late and completed work in the app. Amber highlights the last hour before a deadline.
- Choose [cross-network sync](#cross-network-sync), [local Wi-Fi](#local-wi-fi-fallback) or [offline USB import](#first-use-by-usb). Your Teams session stays on Windows.

DueMate is an independent project. It uses the rendered English Teams interface and is unaffiliated with Microsoft. Only use it where your institution permits automation. Confirm important deadlines in Teams.

## How it works

~~~mermaid
flowchart LR
  A[Teams in Chrome] --> B[Windows collector]
  B --> C[Validated local snapshot]
  C --> D[Encrypted USB, Wi-Fi or relay transfer]
  D --> E[Android cache]
  E --> F[Widget and reminders]
~~~

## Getting started

**New installation.** Extract the [Windows project ZIP](https://github.com/sury-aaa/DueMate/archive/refs/tags/v1.8.3.zip) and install the [signed Android APK](https://github.com/sury-aaa/DueMate/releases/download/v1.8.3/DueMate-1.8.3.apk). The APK needs the Windows collector to get new Teams data. You can verify the APK against [SHA256SUMS.txt](https://github.com/sury-aaa/DueMate/releases/download/v1.8.3/SHA256SUMS.txt).

**Upgrading.** Install the signed APK over the previous project release and open it once. Keep your existing Windows profile and pairing files private when updating the collector. A locally signed Android build needs the same signing key to update in place. If your launcher retains the previous layout, remove and re-add the widget.

Use Windows, Python 3.12, Google Chrome, and an account with access to Teams Assignments. Choose a private folder outside OneDrive or other synced locations. Run these commands from the project directory in PowerShell.

```powershell
py -3.12 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe login.py
```

Complete sign-in and any MFA prompts in Chrome. Once Teams loads, press Enter in the terminal to close the browser. DueMate reuses the dedicated Chrome profile on subsequent runs.

Run the first capture with `.\.venv\Scripts\python.exe refresh.py`. After it succeeds, [choose a transfer mode](#android-app-and-widget) and import the pairing file once. To keep receiving new assignments, configure [Windows automation](#automatic-refresh).

## Refresh assignments

For interactive progress, run `.\.venv\Scripts\python.exe refresh.py`. For a local progress log, run `.\run_duemate.bat`. Both run Chrome headlessly. Run only one at a time.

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

- **Old deadlines:** Check the capture timestamp in DueMate and the most recent run in logs/refresh.log. A successful capture and a successful transfer are separate events. With wireless pairing, tap **Sync now** to check without waiting for the hourly job.
- **No relay update:** Look for a relay upload confirmation in the refresh log. If the laptop cannot reach ntfy.sh, the next scheduled capture retries. Keep your pairing file and relay topic private.
- **Several local adapters:** Pass --host followed by the laptop's LAN IPv4 address to the pairing command. Use the same pairing mode as before.

- If sign-in expires, run `login.py` again. Use `check_session.py` for a visual check.
- If Chrome reports a locked profile, close the previous DueMate window before retrying.
- If tabs are missing, open Assignments manually and check the language and layout. The inspection scripts report text lengths without printing the page contents.

## Privacy

Treat the browser profile as an active sign-in. Raw captures may include unrelated Teams text. Keep profiles, JSON, logs, and environment files private. Git exclusions do not control backup or sync software.

Git ignores all paths except explicitly reviewed project files. Review any new path before adding it to the allowlist. Never force-add local data. Check both the staged diff and outgoing history before pushing. Local Git hooks do not transfer to new clones.

## Android app and widget

| Mode | When to use it | What the phone needs |
| --- | --- | --- |
| [Relay](#cross-network-sync) | Different Wi-Fi networks or mobile data | Internet access to ntfy.sh |
| [Local Wi-Fi](#local-wi-fi-fallback) | Both devices on a trusted LAN | Access to the paired laptop |
| [USB](#first-use-by-usb) | Offline transfer | A fresh encrypted file for each update |

After a successful capture, follow **one** setup below. Copy only the private DueMate-pair.json to the phone for wireless pairing. Tap **Choose pairing file** or **Settings > Pair again**, select the file, then remove it from shared storage. Never publish or share the file. It contains your decryption key.

Open **Settings** to enable reminders or add the widget. You can also long-press the home screen and choose **Widgets > DueMate**. The resizable 4 x 3 agenda shows upcoming work in deadline order. Scroll for more or tap a row to open the app. The time left updates when the widget refreshes. Under one hour it reads **&lt;1h left**. Home-screen widgets may expose titles to others.

### Automatic refresh

For unattended capture, create a Windows Task Scheduler task for your user. Choose **Run only when user is logged on**. Use an **At log on** trigger with a five-minute delay and repeat every 15 minutes indefinitely. Run run_duemate.bat with the project folder as the working directory. A fresh clone does not install a task. Keep Windows awake and signed in to Teams. The laptop and Teams should use the same display time zone. The phone displays deadlines in its local zone.

DueMate requests hourly Android sync. Opening the app checks when due. Sync now bypasses the interval. Android can defer background jobs. The last successful snapshot remains available offline. The phone schedules inexact local reminders at 24 hours, 6 hours, 1 hour, 15 minutes and the deadline. Android can delay alarms. Only the most recent threshold within an hour is eligible for a catch-up reminder. Widget updates can lag when Android delays alarms. Check Teams for important deadlines.

### First use by USB

1. Run a successful refresh first. On a new installation, run the two commands below once from the project directory to create the private pairing file and encrypted update. After pairing, every successful full refresh rebuilds DueMate-update.bin.
2. Copy DueMate-pair.json and DueMate-update.bin directly to your phone by USB. Keep the pairing file secret. It contains a key sufficient to decrypt updates. Never send these files through a public link.
3. Install the APK from your file manager. If Android requires permission to install from that app, allow it only for this installation. Open DueMate, select Choose pairing file and select DueMate-pair.json. Select **Settings > Import encrypted backup** and open DueMate-update.bin. Remove the pairing file from the phone's shared storage after import.
4. For USB-only use, transfer and import only the new .bin after each refresh. Check the sync timestamp. The app marks data older than 24 hours as stale.

~~~powershell
.\.venv\Scripts\python.exe -B phone_sync.py pair
.\.venv\Scripts\python.exe -B phone_sync.py publish
~~~

### Cross-network sync

Install the signed APK over your current app and open it once. Existing pairings enable relay polling on upgrade. To enable uploads after a successful capture, run these commands on Windows.

~~~powershell
.\.venv\Scripts\python.exe -B phone_sync.py pair --wifi --relay
.\.venv\Scripts\python.exe -B phone_sync.py publish
~~~

New phones need the resulting private pairing file once. To disable relay use, pair again without --relay and import that file on the phone.

With relay enabled, every successful full refresh sends a compressed AES-GCM encrypted snapshot over HTTPS to ntfy.sh. The topic derives from the pairing key using HMAC-SHA256. The service sees IP addresses, topic, size and timing. Anyone with the topic can read ciphertext or disrupt delivery. The key stays on paired devices. Cached messages can expire and service limits apply. The phone keeps its last valid copy and tries the local address if the relay fails. Background checks can use mobile data. The laptop must be awake and signed in to Teams for new captures.

### Local Wi-Fi fallback

Install the signed update over your existing installation and open DueMate. Upgrading a legacy pairing enables network polling once. For a new phone transfer the pairing file privately once. To return to offline use, run the USB pairing commands and import that pairing file again.

For LAN-only pairing, run Pair phone.bat on a Private Windows network. This replaces the relay setting on Windows. Import the new pairing file to match the phone. To explicitly select the current network even when Windows labels it Public, use these commands on a trusted LAN only.

~~~powershell
.\.venv\Scripts\python.exe -B phone_sync.py pair --wifi --current-network
.\.venv\Scripts\python.exe -B phone_sync.py publish
~~~

The laptop serves only the AES-GCM encrypted snapshot on TCP 43821 at the paired local address. Local devices may retrieve ciphertext. Network names can be duplicated. The server rechecks the profile every two minutes and reloads changed snapshots. Keep the laptop awake and use the same Wi-Fi. Reserve its IPv4 address in your router. If the address changes, repeat pairing with the new address. No port forwarding is needed.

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
