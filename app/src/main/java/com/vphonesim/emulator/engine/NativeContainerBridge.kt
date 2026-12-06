package com.vphonesim.emulator.engine

import com.vphonesim.emulator.model.VirtualInstance

/**
 * Real JNI Bridge to libvphone_native_engine.so (compiled with Android NDK + CMake).
 * Provides:
 *  - Isolated container filesystem provisioning
 *  - Native PRoot / Twoyi container command execution with fake-root (-0) support
 *  - Automatic fallback to built-in Virtual Sandbox when external rootfs/proot is not yet imported
 */
object NativeContainerBridge {

    enum class RuntimeMode {
        NATIVE_PROOT_ACTIVE,
        NATIVE_JNI_SANDBOX,
        KOTLIN_FALLBACK
    }

    private var nativeLoaded: Boolean = false

    init {
        nativeLoaded = try {
            System.loadLibrary("vphone_native_engine")
            true
        } catch (e: UnsatisfiedLinkError) {
            false
        }
    }

    private external fun nativeGetEngineInfo(): String
    private external fun nativePrepareContainerDirs(containerRoot: String): Boolean
    private external fun nativeIsProotRuntimeReady(prootBinaryPath: String, rootfsPath: String): Boolean
    private external fun nativeExecProotCommand(
        prootPath: String,
        rootfsPath: String,
        tmpDir: String,
        command: String,
        fakeRoot: Boolean
    ): String

    fun isNativeLibraryLoaded(): Boolean = nativeLoaded

    fun getEngineBanner(): String {
        return if (nativeLoaded) {
            try {
                nativeGetEngineInfo()
            } catch (e: Throwable) {
                "Native JNI loaded (info unavailable)"
            }
        } else {
            "Kotlin Sandbox Mode (libvphone_native_engine.so not loaded)"
        }
    }

    fun prepareContainerDirectories(containerRoot: String): Boolean {
        return if (nativeLoaded) {
            try {
                nativePrepareContainerDirs(containerRoot)
            } catch (e: Throwable) {
                false
            }
        } else {
            false
        }
    }

    fun isProotReady(prootPath: String, rootfsPath: String): Boolean {
        return if (nativeLoaded) {
            try {
                nativeIsProotRuntimeReady(prootPath, rootfsPath)
            } catch (e: Throwable) {
                false
            }
        } else {
            false
        }
    }

    fun getRuntimeModeForContainer(prootPath: String, rootfsPath: String): RuntimeMode {
        if (!nativeLoaded) return RuntimeMode.KOTLIN_FALLBACK
        return if (isProotReady(prootPath, rootfsPath)) {
            RuntimeMode.NATIVE_PROOT_ACTIVE
        } else {
            RuntimeMode.NATIVE_JNI_SANDBOX
        }
    }

    fun executeInProot(
        prootPath: String,
        rootfsPath: String,
        tmpDir: String,
        command: String,
        fakeRoot: Boolean
    ): String {
        if (!nativeLoaded) {
            return "[error] Native JNI library not loaded."
        }
        return try {
            nativeExecProotCommand(prootPath, rootfsPath, tmpDir, command, fakeRoot)
        } catch (e: Throwable) {
            "[native-exception] ${e.message}"
        }
    }

    fun getBootSequenceLogs(
        instance: VirtualInstance,
        containerRoot: String,
        prootReady: Boolean
    ): List<String> {
        val os = instance.osVersion
        val rootMsg = if (instance.rootEnabled) {
            "[su-daemon] Superuser active (/system/xbin/su & proot -0 ROOT ON)"
        } else {
            "[su-daemon] Root disabled by instance policy (Standard User Mode)"
        }
        val engineMsg = when {
            prootReady -> "[engine] NATIVE PROOT CONTAINER ACTIVE (Real Linux/AOSP rootfs)"
            nativeLoaded -> "[engine] libvphone_native_engine.so LOADED (Isolated JNI Sandbox)"
            else -> "[engine] Kotlin Fallback Sandbox"
        }
        val romSource = instance.customRomPath ?: "built-in://${os.codename.lowercase()}-api${os.apiLevel}.vrom"

        return listOf(
            "[kernel] Booting ${os.kernelVersion} (API ${os.apiLevel})",
            engineMsg,
            "[storage] Mounting container: $containerRoot",
            "[mount] Profile/ROM: $romSource",
            "[memory] Allocating ${instance.ramMb} MB virtual RAM (${instance.resolution})",
            "[binder] Isolated namespace for instance ${instance.id.take(8)}",
            "[zygote] Starting Android ${os.versionCodeString} (${os.codename}) runtime",
            rootMsg,
            "[sysui] Virtual Desktop ready."
        )
    }
}
