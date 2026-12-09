# Privacy Policy

**Effective Date:** 9 December 2026  
**Developer:** Karisyono ([yonbox.assist@outlook.co.id](mailto:yonbox.assist@outlook.co.id))

## 1. Data Collection & Telemetry
Yonbox contains **no advertisements, no third-party analytics SDKs, and no user tracking**. All application preferences, per-game tuning profiles, ADB pairing keys, and exception lists are stored strictly offline on your device inside app-private storage (`SharedPreferences` and `filesDir`).

## 2. Network Access
Yonbox uses `INTERNET` permission solely for two user-facing features:
1. **Update Checks:** Querying the public GitHub Releases API (`api.github.com/repos/arisynn/yonbox/releases`) to check whether a newer Yonbox release is available and downloading the verified APK when initiated by the user.
2. **Optional Network Latency Probe:** Direct TCP connection timing (`1.1.1.1:443` / `8.8.8.8:443`) to measure Ping and Jitter when requested in the app UI.

No personal identifiers, installed app lists, device serial numbers, or usage statistics are transmitted to external servers.

## 3. Sensitive Permissions Explained
- **`QUERY_ALL_PACKAGES`:** Required strictly on-device to list installed games and let you pick per-app profiles or background exclusions.
- **`PACKAGE_USAGE_STATS` (ADB/Shizuku-granted):** Used locally only while **Yonbox Console** is active to detect Recents/unauthorized app switching and keep focus inside your game session. Usage data is never recorded or transmitted.
- **`SYSTEM_ALERT_WINDOW` (ADB/Shizuku-granted):** Used exclusively to draw the compact **Yonbox Sidekick** edge handle during active Console sessions.

## 4. Contact
For privacy questions, reach out at [yonbox.assist@outlook.co.id](mailto:yonbox.assist@outlook.co.id).
