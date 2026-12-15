# ViP Lab 0.3.0 for Android

[Download APK](../../downloads/ViP-Lab-0.3.0.apk) · [SHA-256](../../downloads/SHA256SUMS) · [Build guide](../../android-lab/README.md) · [Italiano](../ANDROID.md)

This independent experimental client uses Italian labels. It requires an authorized Comelit account with an existing ViP installation. Registration could affect another phone using the selected identity. Only try it when you can restore access through the official app.

## Getting started

1. Check the SHA-256 digest and install on a personal Android 8+ device, ARM64 or x86-64. **Esegui test di rete** checks HTTPS and UDP STUN without controlling hardware.
2. **Accedi con Comelit** signs in. Check **Ricorda su questo telefono** only on a trusted device. The client looks for one MSVF monitor. Login and inventory are read-only.
3. Choose your own ViP user or reopen the list with **Collega con Comelit**. Blank and duplicate labels are disabled. **Già attivato** means the user has been activated before. Reassigning it could disconnect another phone. Firmware behavior in that case remains unverified.
4. Confirm registration and stay in the app. **Leggi via relay** becomes available after the monitor and directory have been checked. Check the official app before taking further action if the request times out. Registration never retries automatically. A pre-existing VPL1 profile remains optional.
5. Opening is a separate action. A successful relay read within two minutes and one-time confirmation within 45 seconds are required. Check the displayed name and ensure the area is supervised. Do not retry an uncertain operation. Export the log before leaving the app.

Opt-in storage uses AES-GCM with an Android Keystore key for email, password and ViP binding. Cold start signs in again. OAuth and activation codes are excluded from the saved binding. Local sessions last at most 24 hours. **Dimentica account** deletes the local archive and key. It does not revoke monitor permissions or erase exported files. **Scollega profilo** unloads the current profile. No personal server, account secrets, proprietary extracted code or inbound web control are bundled. The OAuth client identifier belongs to the application. The observed ViP transport lacks application-level end-to-end encryption. Use trusted networks and avoid traffic captures.

## Evidence and limits

| Stage | Evidence | Interpretation |
|---|---|---|
| 6741W, MSVF 2.1.0, SimpleBus2 | One physical installation | No extrapolation to other models |
| Cloud inventory | Live PC login using the Android Python module | JFS showed a monitor even when Directory was empty. User listing and monitor connection document verified |
| Cloud directory | HTTPS read | DeviceCom inventory exposed a lock. A command trial returned HTTP 400. HTTPS-only opening remains unproven |
| Shared hosting | HTTPS worked, outbound UDP send failed on the tested host | The public app contacts the Comelit relay from the phone |
| ViP Lab 0.1.0 | Android 11 x86-64 with existing binding | LAN and relay reads succeeded |
| ViP Lab 0.2.0 | App-specific LAN restrictions and virtual Wi-Fi disabled | Remote read worked while a local control read failed as expected. Following a signaling failure before any command, a fresh read and a single opening attempt produced a door event |
| ViP Lab 0.3.0 | Install and launch on Android 11 emulator, synthetic instrumentation tests | Storage integrity, deletion, simulated sign-in, binding restoration and separate consent checked |
| File-free enrollment | Reference app analysis and synthetic tests | Activation signaling, token issuance, existing phone behavior and subsequent login require live validation on a dedicated user |

[Redacted event sequence](../evidence/relay.json). Cloud signaling success establishes a session. The monitor event matches the door and post-command receive window. No transaction ID proves causality. Latch movement and subsequent closure require independent verification. The emulator's mobile indicator used the host PC's home internet connection.

## Integration and remaining tests

- OAuth with PKCE and redirect/state validation. JFS list for the monitor and authorized activations. JFS get for connection details and the selected user's document following confirmation. Owner, model, name and identity are checked again.
- P2P signaling, ICE using public UDP relay candidates and PseudoTCP. Enrollment consent expires after one minute and is cleared on pause. ViP authentication and directory read precede persistence. The public build accepts one named, non-secure door. It checks monitor, address and output. Actuators and secure locks are excluded.
- The [official registration guide](https://comelitgroup.com/comelit-app-smart-registration/) describes Wi-Fi enrollment for the 6741W. Section 4b on cloud activation is specific to the 1456B. JFS visibility does not establish support for cloud enrollment on the 6741W.
- Still needed are a recoverable dedicated user, a physical ARM64 phone with an independent carrier network, account changes and revocation, physical observation, multiple monitors and additional firmware. The 6701W, 6742W, 6842W and 1456B remain untested with this app.
