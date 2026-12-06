package com.vphonesim.emulator.model

import java.util.UUID

enum class AndroidOsVersion(
    val displayName: String,
    val shortName: String,
    val versionCodeString: String,
    val apiLevel: Int,
    val codename: String,
    val kernelVersion: String,
    val buildId: String
) {
    ANDROID_7_NOUGAT(
        displayName = "Android 7.1.2 (Nougat)",
        shortName = "Android 7.1",
        versionCodeString = "7.1.2",
        apiLevel = 25,
        codename = "Nougat",
        kernelVersion = "4.4.153-vphonesim-nougat",
        buildId = "N2G48H"
    ),
    ANDROID_10_Q(
        displayName = "Android 10.0 (Q)",
        shortName = "Android 10",
        versionCodeString = "10",
        apiLevel = 29,
        codename = "Q",
        kernelVersion = "4.14.180-vphonesim-q",
        buildId = "QQ3A.200805.001"
    ),
    ANDROID_12_SNOW_CONE(
        displayName = "Android 12.0 (Snow Cone)",
        shortName = "Android 12",
        versionCodeString = "12",
        apiLevel = 31,
        codename = "SnowCone",
        kernelVersion = "5.10.107-vphonesim-s",
        buildId = "SQ3A.220705.004"
    )
}

enum class InstanceStatus {
    STOPPED,
    BOOTING,
    RUNNING
}

data class VirtualApp(
    val id: String,
    val name: String,
    val packageName: String,
    val iconText: String,
    val isSystemApp: Boolean = true,
    val rootGranted: Boolean = false
)

data class VirtualInstance(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    var osVersion: AndroidOsVersion,
    var rootEnabled: Boolean = true,
    var ramMb: Int = 2048,
    var resolution: String = "720x1280",
    var customRomPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val installedApps: MutableList<VirtualApp> = defaultVirtualApps()
) {
    companion object {
        fun defaultVirtualApps(): MutableList<VirtualApp> = mutableListOf(
            VirtualApp("terminal", "Root Terminal", "com.vphone.terminal", ">_", true, true),
            VirtualApp("superuser", "SuperUser (su)", "com.vphone.su", "#", true, true),
            VirtualApp("settings", "OS Settings", "com.android.settings", "⚙", true, false),
            VirtualApp("files", "Virtual Files", "com.vphone.files", "📁", true, false),
            VirtualApp("rom_loader", "PRoot / ROM", "com.vphone.rom", "IMG", true, false),
            VirtualApp("engine_guide", "Twoyi Guide", "com.vphone.guide", "⚡", true, false)
        )
    }
}
