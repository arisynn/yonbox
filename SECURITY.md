# Security Policy

## Scope & Privilege Model

Yonbox operates strictly without root by using user-approved ADB (`Koneksi Langsung` over Wireless Debugging) or `Shizuku` (UID 2000 shell privilege).
All command builders validate package names and component names (`CommandBuilder.isValidPackageName`, `ConsoleModeEngine.isValidComponentName`) before generating shell commands.

## Reporting a Vulnerability

If you discover a security issue (for example, shell argument sanitization bypass, unintended Home/Recents lock persistence, or updater integrity concern):

- **Email:** [yonbox.assist@outlook.co.id](mailto:yonbox.assist@outlook.co.id)
- Please avoid posting exploitable details in public issues before triage.
