# ViP Lab for Android

[Italiano](../docs/ANDROID.md) · [English](../docs/en/ANDROID.md) · [Signed test APK](../downloads/ViP-Lab-0.3.0.apk)

Use a local Gradle 8.7 installation, JDK 17, Android SDK 34 and Python 3.11. The Android Gradle plugin is 8.5.2 and Chaquopy is 16.0.0. Set ANDROID_HOME and JAVA_HOME. First build needs Google Maven and Maven Central. From the repository root run

```sh
gradle -p android-lab assembleDebug
python -m unittest discover -s tests -q
gradle -p android-lab connectedDebugAndroidTest
```

Use a clean disposable Android emulator with an empty app vault for instrumentation. All tests use synthetic data. The release includes ARM64 and x86-64. The build copies only allowlisted Python modules from pycomeca. No local configuration is needed.

For a signed build set VIPLAB_STORE to the absolute path of your own keystore outside the checkout, with alias viplab. Provide VIPLAB_STORE_PASSWORD through the local environment, using the same password for the key. Run `gradle -p android-lab assembleRelease`. Without a keystore the release is unsigned. Your build has a different signature. Back up your access method before changing signatures, since uninstalling clears app data.

## Source map

- MainActivity handles login, optional encrypted import, user selection, one-shot consent and bounded diagnostics.
- AccountVault protects the remembered account and monitor binding. Connections reads VPL1 envelopes and checks the Comelit HTTPS service.
- lab.py checks cloud responses, manages the experimental enrollment flow and separates reads from door commands.
- The shared Python package owns OAuth, P2P, ICE, PseudoTCP and ViP framing. The CLI continues to require the existing token.
- The public package is org.pycomeca.viplab. It contains no personal hosting endpoint and does not send diagnostic reports automatically.
