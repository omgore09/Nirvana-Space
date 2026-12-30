# Security Policy

## Privacy & Local-Only Guarantee
- **Nirvana Space** requires **no backend, no account, and no API keys**.
- Cloud backup is explicitly disabled (`android:allowBackup="false"`, `datastore/.` excluded in backup/extraction rules).
- All user preferences, remembered device addresses, and preferred gesture profiles stay strictly on device in Jetpack DataStore.
- Foreground-only voice input (`SpeechRecognizer`) never records in the background.
- `NirvanaCallScreeningService` immediately calls `respondToCall()` with an empty `CallResponse` — it never blocks, silences, or delays incoming calls.

## Vendor Protocol Diagnostics Safety
- `AirohaRaceProbe` sends strictly **read-only** query frames (`0x1E08` `GET_BUILD_VERSION` and `0x2100 [0x0A]` state query).
- It never performs firmware flashing, NV memory writes, RAM reads, or factory resets.
- Older Airoha SDK builds (such as `AB1562E_SDK_V3.2.0.c14sp_1`) may be affected by public unauthenticated RACE disclosures (e.g., **CVE-2025-20700**). Users should update headphone firmware through the official manufacturer companion app when available.

## Reporting a Vulnerability
If you discover a security or privacy issue in Nirvana Space, please open a private security advisory on GitHub rather than posting exploit details or personal device identifiers publicly.
