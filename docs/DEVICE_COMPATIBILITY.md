# Device Compatibility Matrix

| Feature | Standard Bluetooth Audio | Vendor Integration Required |
| --- | --- | --- |
| Paired device list & discovery | ✅ Supported | — |
| Connection status (A2DP / HFP) | ✅ Supported | — |
| Active audio output routing | ✅ Supported | — |
| Media volume & mute control | ✅ Supported | — |
| Play / Pause / Next / Previous | ✅ Supported | — |
| Live track metadata | ✅ Supported (with Notification Access) | — |
| Single headset battery level | ⚠️ Partial (when firmware reports HFP/GATT) | — |
| Left / Right earbud battery | ❌ Not exposed by standard Android | ✅ Required |
| Charging case battery | ❌ Not exposed by standard Android | ✅ Required |
| Hardware ANC / Ambient / Adaptive | ❌ Not exposed by standard Android | ✅ Required |
| Hardware touch-gesture remapping | ❌ Saved as local profile only | ✅ Required |
| Incoming call TTS announcements | ✅ Supported (opt-in permissions) | — |
| Notification TTS announcements | ✅ Supported (with Notification Access) | — |
| Foreground Speech-to-Text & TTS | ✅ Supported | — |
| Launch default digital assistant | ✅ Supported | — |
| Connection/Disconnect alerts | ✅ Supported (ACL events) | — |

## Verified Target Devices
- Designed and optimized for **Samsung Galaxy S25** and Android 10–17 phones.
- Gracefully degrades on emulators or devices lacking Bluetooth or microphone hardware.
