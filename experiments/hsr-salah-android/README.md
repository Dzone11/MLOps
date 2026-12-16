# HSR Salah — Android Reminders
Android app built for Lifesight Innovation Hub, HSR Sector 7, Bengaluru.

This is an experimental debug APK, **not independently tested on a phone**. Calculated times from the AlAdhan calendar API are NOT verified Adhan or iqamah times from Madeena Masjid. The app uses Asia/Kolkata, method Karachi (1), Hanafi Asr (1) by default.

Install the APK, open it, enable reminders, allow notifications and exact alarms, and test reminders before relying on them. Android battery restrictions and force-stopping can interfere with alarms.

The source is under experiments/hsr-salah-android on a temporary branch so that the MLOps project stays isolated. The workflow .github/workflows/hsr-salah-apk.yml builds a debug APK for this branch and publishes an artifact. **Do not merge to main until compilation and phone behavior are validated and the project owner confirms the merge.**


## Download the APK (December 16, 2026)

**Latest builds:** https://github.com/Dzone11/MLOps/actions/workflows/hsr-salah-apk.yml (select the latest successful run on branch `hsr-salah-build-2026-12-16`)

- In the build page, open **Summary**, scroll to **Artifacts**, and click **HSR-Salah-v1.1.1-Timetable-Fix-Debug-APK** (on the new successful hotfix run). GitHub downloads a ZIP archive, not a raw APK.
- Check your browser's downloads with **Ctrl+J** (Windows/Linux) or **Cmd+Option+L** (Chrome on macOS) if clicking appears to do nothing. Ensure you're signed into GitHub and permit the download if the browser blocks it.
- Extract the ZIP and locate **HSR-Salah-v1.1.1-timetable-fix-debug.apk**. Transfer the APK to your Android phone and install it, allowing installation from that source when Android asks.

**Laptop fallback if the browser click does not download:** install [GitHub CLI](https://cli.github.com/), sign in with `gh auth login`, then run:

```bash
gh run download --repo Dzone11/MLOps --name HSR-Salah-v1.1.1-Timetable-Fix-Debug-APK --dir HSR-Salah-APK
```

The APK will be at `HSR-Salah-APK/HSR-Salah-v1.1.1-timetable-fix-debug.apk`. This requires permission to access the repository Actions artifact. No access token should be shared with anyone.

**Checks:** GitHub Actions compilation and package verification are required; this remains a **debug APK**, and runtime prayer reminders are not yet validated on a physical Android phone. This source branch is not merged into `main`. The downloadable artifact is due to expire January 15, 2027 unless re-built or published elsewhere.


## Version 1.1 — Apple-inspired redesign

- Native light/dark themes with selectable appearance.
- Next-prayer countdown, daily prayer card, weekly timetable, and simplified Settings.
- Technical calculation options under Advanced prayer settings.
- Free AlAdhan API with 12-hour cache, HTTPS-only network policy, strict response validation, and private lockscreen notifications.
- All five reminder alarms retained; verify notification and exact-alarm permissions.

**Android installation note:** Debug APKs generated on separate GitHub runners may have different signing certificates. If the new APK says *App not installed* or *Update not compatible*, you may need to uninstall the old debug app before installing v1.1. This clears its locally cached timetable and preferences. Re-enable reminders and adjust your settings after reinstalling. For a production update path, use a persistent private release-signing key (never check it into a public repository).

**Security:** Security hardening reduces risks but is not a guarantee that an Android app cannot be compromised. No physical-device penetration test or long-term alarm reliability test has been completed.


## v1.1.1 Timetable fetch hotfix

The v1.1 app failed to display times when AlAdhan returned an HTTP 302, because redirects were disabled. v1.1.1 follows up to three redirects, only to the same HTTPS AlAdhan API origin, and keeps timetable validation and local caching. The workflow now probes the live API and runs Android Lint before publishing a distinctly named debug APK.

**Install only an APK from a successful v1.1.1 run.** Real-phone timetable retrieval and notifications must still be tested. The project remains isolated from main.


## Version 1.2.0 — layout refresh (device review)

The v1.2.0 preview retains the working v1.1.1 timetable network handler and notifications. It upgrades the Today hero with a start-time label, clearer five-prayer daily list and next-prayer highlight, a refined seven-day calendar, larger section headings, and selected bottom navigation pills. The existing Settings and theme toggle remain available.

**New APK:** Download a successful v1.2.0 build from the GitHub Actions workflow on the temporary branch; use the artifact `HSR-Salah-v1.2-Layout-Preview-Debug-APK`, extract the ZIP, then install `HSR-Salah-v1.2-layout-preview-debug.apk`. On-device visual confirmation is still required; do not merge to main until approved.


## HSR Salah v1.3 — full usability update

This version keeps the v1.1.1 HTTPS redirect and cache fix while adding the deep emerald/mint visual theme, updated daily dashboard with past/upcoming prayer distinction, week/month calendar with date selection and cache status, per-prayer notification switches, light/dark/system theme modes, more accessible 48dp touch targets, subtle view transitions, and a home-screen widget that reads locally cached prayer times. Widget updates are scheduled through Android's widget framework and sync lifecycle, so the widget is informational rather than a second reliable alarm system.

**Artifact:** HSR-Salah-v1.3-Emerald-Upgrade-Debug-APK; unzip the artifact and install HSR-Salah-v1.3-emerald-upgrade-debug.apk from a successful build. Test the widget, each permission, and five reminders on a real Android device. Sources are still calculated AlAdhan prayer starts — not mosque-confirmed Adhan/iqamah times. The new design does not add a mosque timetable integration or independent security penetration test. Keep the app on this isolated experimental branch; do not merge into MLOps main without an explicit approval after device validation.
