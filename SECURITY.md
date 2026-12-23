# Security and privacy

## Reporting a vulnerability

Please use [private vulnerability reporting](https://github.com/sury-aaa/DueMate/security/advisories/new) for the latest beta. If that option is unavailable, open an issue requesting a private contact channel without including technical details. Never attach a browser profile, pairing file, school screenshot, private key, log or real assignment.

## What stays on each device

- Windows opens the Teams website in a dedicated Chrome profile. The profile contains active sign-in material. The raw capture can include unrelated text from Teams. Parsed data, the rollback file, logs, pairing key and build signing files are local files. Use a private Windows account and a folder outside cloud backup.
- The transfer contains titles, subjects, times, completion flags, record fingerprints and the capture time. The key is separate from the update. Keep both private. DueMate does not copy the browser profile to Android.
- The phone stores the pairing key and decrypted snapshot in app-private preferences. System backup is disabled for this app. Home-screen widgets and notifications can reveal titles. Remove the widget or disable notifications when needed.
- There is no DueMate cloud service or analytics SDK. Microsoft receives normal browser traffic during collection. Use only accounts and devices you are authorized to access. Follow your school's policies.

## Transfer boundaries

USB is the default. Optional Wi-Fi mode uses HTTP on TCP 43821 to transport an AES-256-GCM encrypted snapshot. Windows must classify the network as Private unless you explicitly select the current profile by name. Names can be duplicated. The server periodically rechecks the profile. Other reachable clients can download ciphertext and observe traffic size and timing. The phone checks authentication before accepting the data and rejects older timestamps. This is a personal-device workflow. There is no server certificate, individual device revocation or managed key recovery. Never forward this port or use sharing on a public network.

With --relay, Windows sends compressed, encrypted snapshots to ntfy.sh over HTTPS. The phone derives the topic from the pairing key and polls it, including on mobile data. Upgrading a legacy phone pairing can enable polling before the laptop enables uploads. The relay sees connection metadata, topic names, timing and message sizes. Anyone with a topic name can read ciphertext or disrupt delivery. Messages can remain cached after sharing stops. To disable relay use, pair without --relay on Windows and import the updated pairing file on Android.

## If a device or key is lost

Stop sharing, retire the local .phone.json and DueMate-pair.json files and their copies, then create a new pairing and publish a new update. Removing the old key does not revoke copies of previously shared data. Clear DueMate app storage to remove the phone's local cache. If the Chrome profile may have leaked, revoke the Microsoft sessions through the account provider and contact your school administrator.
