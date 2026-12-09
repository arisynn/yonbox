# Contributing to Yonbox

Thank you for helping improve **Yonbox**!

## Core Safety Principles

1. **OS-Native APIs Only:** Yonbox must never modify game binaries, OBB files, APKs, or inject into third-party game memory. All tuning uses standard Android platform commands (`am`, `pm`, `cmd game`, `cmd netpolicy`, `cmd role`, `settings`, `cmd appops`).
2. **Always Reversible:** Any system/session/console change (Home role, background restrictions, `netpolicy`, refresh rate, DND, animations) must capture pre-activation state first and restore cleanly on exit or reboot.
3. **Channel Separation:** Never break side-by-side coexistence between Official (`id.yonbox.app`) and Beta (`id.yonbox.app.beta`). Always derive dynamic IDs from `BuildConfig.APPLICATION_ID` or `Context.packageName`.

## Local Development & Testing

```bash
# Unit tests for both channels
gradle testOfficialDebugUnitTest testBetaDebugUnitTest

# Assemble APKs
gradle assembleOfficialDebug assembleBetaDebug
```

## Pull Request Checklist

- Keep Compose components clean, dark/light theme aware (`YonboxTheme`), and aligned with Branding Kit v2 tokens (`#080F32` / `#0554F7`).
- Add or update unit tests in `app/src/test/java/id/yonbox/app/` for any engine/command changes.
- Verify no hardcoded `id.yonbox.app` package references break the `beta` flavor (`id.yonbox.app.beta`).
