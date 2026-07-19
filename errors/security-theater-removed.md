# Security theater removed — honest postmortem

**Date:** 2026-07-22  
**Scope:** BMobile custom `com.android.server.security.*` stubs + Settings anti-forensic page

## What was claimed (false)

Dec-2024 reports under `frameworks/base/errors/` claimed AntiForensic / Runtime / Memory / Hardware managers delivered “A+ 98%”, beat GrapheneOS, and blocked forensic tools. Those reports were deleted.

## What the code actually did

| Stub | Reality |
|------|---------|
| AntiForensicManager | `ro.*` writes fail; `logcat`/`rm` denied or boot-harmful; shred useless on FBE |
| RuntimeProtectionManager | Fake integrity; `System.exit` risk on eng |
| Memory×2 / Hardware / Permission / Ad / WiFi / Network / Telemetry / custom Sensor | Unused props / JVM flags / no enforcement hooks |
| Duress (pre-fix) | Default PIN `9119` enabled; wipe via `su` / Java props — broken and dangerous |
| AutoRebootManager | Duplicate Timer vs working Settings AlarmManager |

## What we shipped instead

1. **Defaults:** `duress_pin_enabled=0`, empty PIN (no `9119`).
2. **LockSettingsService:** duress match → `RecoverySystem.rebootWipeUserData`; returns ERROR (no unlock).
3. **SystemServer:** theatrical manager starts removed; classes deleted.
4. **Auto reboot:** Settings AlarmManager only; shorter interval options (10m–3d).
5. **Settings UI:** Device Tweaks → **Anti-forensic** one page (Lottie + duress + auto reboot + PIN scramble + Private DNS + MAC + telemetry package disables + keystore status). No QS tile.
6. **NSC:** removed fake certificate pins that broke TLS.

## Residual honesty

Raises cost against seized AFU devices. Not chip-off / bootloader-lab proof. Unlocked Lineage cannot claim GrapheneOS AVB/attestation parity.
