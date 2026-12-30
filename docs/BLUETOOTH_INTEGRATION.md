# Bluetooth Integration Guide

## Standard Android APIs Used
- **`BluetoothAdapter` / `BluetoothManager`**: Adapter state, bonded device enumeration, and classic discovery (`startDiscovery`).
- **`BluetoothProfile` Proxies**: `BluetoothProfile.A2DP` and `BluetoothProfile.HEADSET` for accurate connection states.
- **Broadcast Receivers**: Dynamically registered in `BluetoothController` with `ContextCompat.RECEIVER_NOT_EXPORTED` for state, ACL, bond, profile, discovery, and `android.bluetooth.device.action.BATTERY_LEVEL_CHANGED`.
- **BLE GATT Battery Service**: Optional one-shot read of standard service UUID `0000180F-...` / characteristic `00002A19-...` for LE/dual-mode devices when classic battery info is absent.

## Extending with Vendor Integrations
Implement `VendorCapabilityProvider` in `core/bluetooth/VendorCapabilityProvider.kt` and register it inside `VendorProviderRegistry`:

```kotlin
class MyBrandVendorProvider : VendorCapabilityProvider {
    override val providerName = "MyBrand Protocol"
    override fun supports(device: BluetoothAudioDevice): Boolean =
        device.name.startsWith("MyBrand")
    // Implement detectCapabilities, readDetailedBattery, setAncMode, applyGestureProfile
}
```

## Security & Platform Restrictions
- Pairing uses the official `BluetoothDevice.createBond()` dialog flow.
- Active A2DP switching opens `Settings.ACTION_BLUETOOTH_SETTINGS` rather than using restricted hidden APIs.
- Missing battery or capability values always return `null` / `UNSUPPORTED`.
