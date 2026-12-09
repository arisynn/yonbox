# Security Policy

## Threat Model & Privilege Boundaries

Yonbox operates **without root access** by executing commands under user-approved **UID 2000 shell privileges** via either:
- **Koneksi Langsung:** Built-in Wireless Debugging ADB client (`libadb-android` with locally generated RSA/X.509 keys stored in app-private storage).
- **Shizuku:** Official `dev.rikka.shizuku` binder service.

### Safeguards Built Into Yonbox
1. **Strict Argument Validation:** Every shell builder validates package names (`CommandBuilder.isValidPackageName`) and component names (`ConsoleModeEngine.isValidComponentName`) before interpolating arguments into shell strings, preventing shell metacharacter injection.
2. **Release APK Integrity & Certificate Pinning:** [UpdateChecker.kt](app/src/main/java/id/yonbox/app/update/UpdateChecker.kt) verifies:
   - SHA-256 digest of downloaded APKs against `sha256sums.txt` published in the GitHub Release,
   - Exact matching `packageName` (`id.yonbox.app` vs `id.yonbox.app.beta`), and
   - Matching V2/V1 APK signing certificate SHA-256 against the currently installed release before triggering Android PackageInstaller.
3. **Strict Release Signing & Lint Gate:** Distribution APKs built via CI enforce `-PstrictReleaseSigning=true` and fail immediately if the release keystore is unavailable (`abortOnError = true`, `checkReleaseBuilds = true`).
4. **Reversible Session & Crash/Reboot Recovery:**
   - Core system infrastructure (`SystemUI`, `Settings`, `Phone/Telecom`, keyboards, dialer, stock launchers, `Shizuku`, and both `Official`/`Beta` Yonbox builds) is never frozen (`pm suspend`).
   - If the device reboots during **Console Mode** or **Ultra Battery Saver**, [ConsoleBootReceiver.kt](app/src/main/java/id/yonbox/app/service/ConsoleBootReceiver.kt) disables `ConsoleHomeAlias` locally with zero ADB requirement so the stock Home launcher works immediately, and flags suspended apps for 1-tap thawing upon reopen.

## Reporting a Vulnerability

If you discover a security vulnerability (such as shell command injection, update integrity bypass, or unintended state lock persistence):
- **Email:** [yonbox.assist@outlook.co.id](mailto:yonbox.assist@outlook.co.id)
- Please avoid disclosing exploitable details in public issues until we review and patch the report (initial response target: 48–72 hours).
