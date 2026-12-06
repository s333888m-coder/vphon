# Native Engine Integration Guide (Termux PRoot & Twoyi AOSP)

VPhoneSim v2 already compiles a real C++ shared library (`libvphone_native_engine.so`) inside `app/src/main/cpp/vphone_native_engine.cpp`.

---

## 1. Real Termux-PRoot Setup (No Host Root Required)

Our C++ engine (`nativeExecProotCommand`) already implements `fork()` + `execv()` calling `proot --link2symlink -0 -r <rootfs> -b /dev -b /proc /bin/sh -c <cmd>`.

### Steps:
1. Obtain a statically linked or Android-compiled `proot` binary for your phone's CPU (`arm64-v8a`, e.g., from Termux's `proot` `.deb` package).
2. Open **VPhoneSim** on your phone -> Boot any instance (**Android 7.1**, **Android 10**, or **Android 12**).
3. Tap **PRoot / ROM** -> **Import PRoot Binary** and select the `proot` file.
4. Place an extracted Linux/Android rootfs (containing `/bin/sh` or `/system/bin/sh`) inside:
   `/data/user/0/com.vphonesim.emulator/files/vphone_containers/<instanceId>/rootfs/`
5. Open **Root Terminal**: VPhoneSim automatically switches to **`NATIVE_PROOT_ACTIVE`** mode and executes real shell commands inside the isolated rootfs with fake-root (`-0`) whenever the instance's Root toggle is ON.

---

## 2. Full Android-on-Android GUI Virtualization (Twoyi Integration)

To boot full graphical Android 7 / 10 / 12 apps inside a virtual window (like VPhoneGaga or VMOS):

1. **AOSP RootFS Images (~600MB–1.2GB each):**
   - Full Android virtualization cannot fit inside a lightweight GitHub source repo because each Android OS requires compiled `system.img`, `vendor.img`, and patched Binder/SurfaceFlinger services.
   - Use the open-source **[Twoyi](https://github.com/twoyi/twoyi)** project or build AOSP rootfs tarballs hosted on GitHub Releases / cloud storage, and download them at first launch using `ContainerManager.kt`.
2. **Plug Twoyi Native Engine into VPhoneSim:**
   - Copy Twoyi's compiled native `.so` libraries into `app/src/main/jniLibs/arm64-v8a/`.
   - Expose Twoyi's `SurfaceView` render surface inside `VirtualOsActivity.kt` in place of the simulated app grid when a full AOSP ROM tarball is present.
3. **Why GitHub Actions Works Seamlessly:**
   - `.github/workflows/build-apk.yml` already installs `ndk;26.3.11579264` and `cmake;3.22.1`, so any extra C/C++ virtualization code you add to `app/src/main/cpp/` will automatically compile into your APK on every `git push`.
