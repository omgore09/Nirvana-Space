# Architecture — Nirvana Space

Nirvana Space follows a unidirectional MVVM + Repository architecture using Jetpack Compose, Kotlin Coroutines, StateFlow, and DataStore Preferences.

## Layer Responsibilities

1. **Presentation (`feature/*`, `navigation/*`, `core/design/*`)**
   - Stateless/lifecycle-aware Compose screens collecting immutable UI states via `collectAsStateWithLifecycle()`.
   - ViewModels combine repository flows and expose sealed/data UI state classes.
   - Custom Material 3 design tokens and reusable components (`NirvanaCard`, `BatteryRing`, `StatusPill`, `HeadphoneHeroVisual`, `PermissionBanner`).

2. **Domain (`domain/*`)**
   - Repository interfaces (`SettingsRepository`, `DeviceRepository`, `AudioRepository`).
   - Pure Kotlin use cases (`BatteryHealthEvaluator`, `FormatAnnouncementUseCase`, `ResolveCapabilitiesUseCase`) covered directly by JVM unit tests.

3. **Data (`data/repository/*`, `core/database/*`)**
   - `PreferencesDataSource` backed by Jetpack DataStore Preferences (`nirvana_space_preferences`).
   - Repository implementations bridge platform controllers and DataStore into clean Flows.

4. **Platform Integration (`core/bluetooth`, `core/audio`, `core/notifications`, `core/voice`, `core/common`)**
   - `BluetoothController`: Bonded/discovered devices, A2DP/HFP profile proxies, `ACTION_BATTERY_LEVEL_CHANGED`, optional BLE GATT Battery Service (`0x180F`/`0x2A19`).
   - `VendorCapabilityProvider`: Pluggable interface for future manufacturer SDKs.
   - `AudioController`: `AudioManager` stream volume/mute/output routing + `MediaSessionManager` with media key fallback.
   - `TtsAnnouncementEngine`: Local TTS with `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` media ducking and DND respect.
   - `CallStateMonitor`: `TelephonyCallback` (API 31+) with documented `PhoneStateListener` fallback (API 29–30).
   - `NirvanaNotificationListenerService`: Strictly opt-in per-app notification announcements.
   - `ConnectionAutomationReceiver`: Lightweight ACL broadcast handling (no polling services).

## Lifecycle & Performance
- Monitoring starts in `MainActivity.onStart()` and stops cleanly in `MainActivity.onStop()`.
- `BluetoothGatt` connections close immediately after reading battery characteristic or disconnecting.
- All animations respect the user's `AnimationIntensity` setting (`STANDARD`, `REDUCED`, `OFF`).
