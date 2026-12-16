# HSR Salah — Android Reminders
Android app built for Lifesight Innovation Hub, HSR Sector 7, Bengaluru.

This is an experimental debug APK, **not independently tested on a phone**. Calculated times from the AlAdhan calendar API are NOT verified Adhan or iqamah times from Madeena Masjid. The app uses Asia/Kolkata, method Karachi (1), Hanafi Asr (1) by default.

Install the APK, open it, enable reminders, allow notifications and exact alarms, and test reminders before relying on them. Android battery restrictions and force-stopping can interfere with alarms.

The source is under experiments/hsr-salah-android on a temporary branch so that the MLOps project stays isolated. The workflow .github/workflows/hsr-salah-apk.yml builds a debug APK for this branch and publishes an artifact. **Do not merge to main until compilation and phone behavior are validated and the project owner confirms the merge.**
