# Contributing

Start with the Windows setup in the [README](README.md). A school account is unnecessary for automated tests. Run the following in PowerShell from the repository root.

~~~powershell
.\.venv\Scripts\python.exe -B -m unittest -v
git diff --check
~~~

For Android changes, build the APK as described in the README. Include the device model, Android version and widget grid used for any manual checks. Test with invented titles and dates, including empty categories, overdue deadlines, two upcoming items at the same time and a deadline under an hour away. Check both compact and full-width layouts. For sync changes, test offline cache behavior and describe which of USB, local Wi-Fi and relay you exercised.

Keep pull requests focused. Describe the behavior before and after, steps to reproduce and tests run. The ignore file permits only reviewed paths. Add an explicit rule for a new source file and inspect the staged diff. Never force-add data, keys, screenshots of Teams, APKs or browser files. Use a GitHub no-reply commit address if you want to keep your email private.

For security issues, follow [SECURITY.md](SECURITY.md).
