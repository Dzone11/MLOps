# HSR Salah — Android Reminders
Android app built for Lifesight Innovation Hub, HSR Sector 7, Bengaluru.

This is an experimental debug APK, **not independently tested on a phone**. Calculated times from the AlAdhan calendar API are NOT verified Adhan or iqamah times from Madeena Masjid. The app uses Asia/Kolkata, method Karachi (1), Hanafi Asr (1) by default.

Install the APK, open it, enable reminders, allow notifications and exact alarms, and test reminders before relying on them. Android battery restrictions and force-stopping can interfere with alarms.

The source is under experiments/hsr-salah-android on a temporary branch so that the MLOps project stays isolated. The workflow .github/workflows/hsr-salah-apk.yml builds a debug APK for this branch and publishes an artifact. **Do not merge to main until compilation and phone behavior are validated and the project owner confirms the merge.**


## Download the APK (December 16, 2026)

**Successful build:** https://github.com/Dzone11/MLOps/actions/runs/49761431466

- In the build page, open **Summary**, scroll to **Artifacts**, and click **HSR-Salah-debug-APK** (artifact ID `16981780411`). GitHub downloads a ZIP archive, not a raw APK.
- Check your browser's downloads with **Ctrl+J** (Windows/Linux) or **Cmd+Option+L** (Chrome on macOS) if clicking appears to do nothing. Ensure you're signed into GitHub and permit the download if the browser blocks it.
- Extract the ZIP and locate **app/build/outputs/apk/debug/app-debug.apk**. Transfer the APK to your Android phone and install it, allowing installation from that source when Android asks.

**Laptop fallback if the browser click does not download:** install [GitHub CLI](https://cli.github.com/), sign in with `gh auth login`, then run:

```bash
gh run download 49761431466 --repo Dzone11/MLOps --name HSR-Salah-debug-APK --dir HSR-Salah-APK
```

The APK will be at `HSR-Salah-APK/app/build/outputs/apk/debug/app-debug.apk`. This requires permission to access the repository Actions artifact. No access token should be shared with anyone.

**Checks:** GitHub Actions compilation completed successfully; this remains a **debug APK**, and runtime prayer reminders are not yet validated on a physical Android phone. This source branch is not merged into `main`. The downloadable artifact is due to expire January 15, 2027 unless re-built or published elsewhere.
