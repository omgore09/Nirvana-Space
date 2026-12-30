# Contributing to Nirvana Space

Thank you for contributing to **Nirvana Space**!

## Development Setup
1. Clone the repository and open the root folder in Android Studio.
2. Copy `local.properties.example` to `local.properties` (Android Studio usually generates this automatically).
3. If you add optional local API keys or release signing config, copy `.env.example` to `.env` — **never commit `.env`, `local.properties`, keystores, or personal device MAC addresses**.
4. Run unit tests and verify the debug build:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```

## Engineering Principles
- **No fabricated telemetry**: Never simulate Bluetooth connections or fake battery percentages. Display `N/A` / `Not supported` when hardware data isn't exposed.
- **Permissions on demand**: Request runtime permissions and system roles (`ROLE_CALL_SCREENING`, Notification Access) strictly when the user activates the feature requiring them.
- **Read-only safety for vendor probes**: Diagnostics targeting vendor protocols (such as Airoha RACE) must remain strictly read-only — no flash/NV write/reset commands.
- **Clean architecture**: Keep UI composables separated from Bluetooth, audio, and notification logic using ViewModels, repositories, and pure Kotlin use cases.
- **Privacy first**: Keep all user settings local in DataStore. No analytics or telemetry uploads.

## Adding a Vendor Protocol Provider
1. Implement `VendorCapabilityProvider` in `app/src/main/java/com/omgore/nirvanaspace/core/bluetooth/`.
2. Register your provider ahead of `StandardBluetoothCapabilityProvider` inside `AppContainer.kt`.
3. Add unit tests for binary frame parsing in `app/src/test/java/com/omgore/nirvanaspace/`.
