# VPhoneSim v2 — Multi-OS Virtual Android (7 / 10 / 12) + Native C++ NDK Engine

VPhoneGaga-style Multi-Instance Virtual Android Simulator built with **Kotlin + C++ JNI/NDK**, supporting **Android 7.1.2 (Nougat)**, **Android 10 (Q)**, and **Android 12 (Snow Cone)** with per-instance Root (`su` / `proot -0`) and automatic **GitHub Actions APK building**.

## What's New in v2
- **Android 12 (API 31 / Snow Cone)** profile added alongside **Android 7.1.2 (API 25)** and **Android 10 (API 29)**, with 2GB / 4GB / 6GB / 8GB virtual RAM options.
- **Real C++ Native Engine (`libvphone_native_engine.so`)**: Compiled automatically via CMake + Android NDK 26 in GitHub Actions.
- **Per-Instance Isolated Container Storage**: Real container directories (`rootfs/`, `bin/`, `roms/`) provisioned per instance via C++ JNI.
- **Live PRoot Execution Hook**: Import an `arm64` `proot` binary + rootfs to execute real container commands with fake-root (`proot -0`) directly from the Root Terminal.
- **Twoyi / PRoot Integration Guide**: Included inside the app (`Twoyi Guide` icon) and in `NATIVE_ENGINE_GUIDE.md`.

---

## GitHub से APK कैसे बनाएं? (Step-by-Step)

1. `VPhoneSim-Android-Kotlin-v2.zip` फाइल को **extract** करें।
2. GitHub पर नया repository बनाएं (या पुराने repo को अपडेट करें)।
3. सभी फाइल्स और फोल्डर्स (खासकर `.github/workflows/build-apk.yml` और `app/src/main/cpp/`) को `main` branch में push/upload करें।
4. GitHub पर **Actions** टैब में जाएं — **`Build VPhoneSim v2 APK (Kotlin + Native C++ NDK)`** workflow अपने-आप JDK 17, Android SDK 34, NDK 26, और CMake 3.22 सेटअप करके `.apk` बना देगा।
5. 3–4 मिनट बाद, **Artifacts** से **`VPhoneSim-v2-Debug-APK`** डाउनलोड करें और `app-debug.apk` अपने फोन में install करें।
