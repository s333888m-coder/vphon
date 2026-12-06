package com.vphonesim.emulator.engine

import com.vphonesim.emulator.model.InstanceStatus
import com.vphonesim.emulator.model.VirtualInstance

/**
 * Singleton Multi-Instance Virtual OS Runtime Manager.
 * Runs Android 7.1, Android 10, and Android 12 instances simultaneously or one-by-one.
 */
object VirtualOsEngine {

    private val runningStates = mutableMapOf<String, InstanceStatus>()
    private val rootShellSessions = mutableMapOf<String, Boolean>()

    fun getStatus(instanceId: String): InstanceStatus {
        return runningStates[instanceId] ?: InstanceStatus.STOPPED
    }

    fun isRunning(instanceId: String): Boolean {
        return runningStates[instanceId] == InstanceStatus.RUNNING
    }

    fun markBooting(instanceId: String) {
        runningStates[instanceId] = InstanceStatus.BOOTING
    }

    fun markRunning(instanceId: String) {
        runningStates[instanceId] = InstanceStatus.RUNNING
        rootShellSessions.putIfAbsent(instanceId, false)
    }

    fun stopInstance(instanceId: String) {
        runningStates.remove(instanceId)
        rootShellSessions.remove(instanceId)
    }

    fun stopAll() {
        runningStates.clear()
        rootShellSessions.clear()
    }

    fun getRunningInstanceIds(): List<String> {
        return runningStates.filterValues { it == InstanceStatus.RUNNING }.keys.toList()
    }

    fun isInRootShell(instanceId: String): Boolean {
        return rootShellSessions[instanceId] == true
    }

    fun executeShellCommand(
        instance: VirtualInstance,
        containerManager: ContainerManager,
        rawCommand: String
    ): String {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return ""

        // If user imported a real PRoot binary + rootfs, execute natively in C++ PRoot container!
        if (containerManager.isProotReady(instance.id) && cmd != "help" && cmd != "su" && cmd != "exit") {
            val prootPath = containerManager.getProotBinaryFile(instance.id).absolutePath
            val rootfsPath = containerManager.getRootfsDir(instance.id).absolutePath
            val tmpDir = containerManager.getTmpDir(instance.id).absolutePath
            val useFakeRoot = instance.rootEnabled && isInRootShell(instance.id)
            return NativeContainerBridge.executeInProot(
                prootPath = prootPath,
                rootfsPath = rootfsPath,
                tmpDir = tmpDir,
                command = cmd,
                fakeRoot = useFakeRoot
            )
        }

        val isRootNow = rootShellSessions[instance.id] == true
        val os = instance.osVersion

        return when {
            cmd == "help" -> """
                VPhoneSim Shell Commands (Android ${os.versionCodeString}):
                  su            - Elevate to root shell (requires Root ON)
                  exit          - Exit root shell
                  id / whoami   - Show UID/GID & SELinux context
                  uname -a      - Show virtual kernel info
                  getprop       - Show Android OS build properties
                  engine        - Show Native C++ JNI & PRoot status
                  pm list       - List installed virtual apps
                  ls            - List isolated container rootfs
                  free          - Show virtual RAM allocation
                  clear         - Clear terminal screen
            """.trimIndent()

            cmd == "engine" -> {
                val mode = containerManager.getRuntimeMode(instance.id)
                "${NativeContainerBridge.getEngineBanner()}
Active Mode: $mode
Container Path: ${containerManager.getContainerRoot(instance.id).absolutePath}"
            }

            cmd == "su" -> {
                if (!instance.rootEnabled) {
                    "su: Permission denied! Enable Root toggle for '${instance.name}' first."
                } else {
                    rootShellSessions[instance.id] = true
                    "Root access granted (#) for ${instance.name} [${os.shortName}]"
                }
            }

            cmd == "exit" -> {
                if (isRootNow) {
                    rootShellSessions[instance.id] = false
                    "Dropped back to standard user shell (u0_a102)."
                } else {
                    "Already in standard user shell."
                }
            }

            cmd == "whoami" -> if (isRootNow) "root" else "u0_a102"

            cmd == "id" -> {
                if (isRootNow) {
                    "uid=0(root) gid=0(root) groups=0(root) context=u:r:su:s0"
                } else {
                    "uid=10102(u0_a102) gid=10102(u0_a102) context=u:r:untrusted_app:s0"
                }
            }

            cmd.startsWith("uname") -> {
                "Linux localhost ${os.kernelVersion} #1 SMP PREEMPT aarch64 Android"
            }

            cmd.startsWith("getprop") -> """
                [ro.build.version.release]: [${os.versionCodeString}]
                [ro.build.version.sdk]: [${os.apiLevel}]
                [ro.build.id]: [${os.buildId}]
                [ro.product.model]: [VPhoneSim-${os.codename}]
                [ro.vphone.instance.id]: [${instance.id.take(8)}]
                [ro.vphone.root.enabled]: [${instance.rootEnabled}]
                [ro.vphone.native.jni]: [${NativeContainerBridge.isNativeLibraryLoaded()}]
            """.trimIndent()

            cmd.startsWith("pm list") -> {
                instance.installedApps.joinToString("
") { "package:${it.packageName}" }
            }

            cmd == "ls" -> {
                val realEntries = containerManager.listVirtualFiles(instance.id)
                if (realEntries.isNotEmpty()) {
                    realEntries.joinToString("
")
                } else {
                    "bin  data  dev  etc  proc  sdcard  sys  system  tmp"
                }
            }

            cmd == "free" -> {
                val used = (instance.ramMb * 0.32).toInt()
                val avail = instance.ramMb - used
                "              total        used        free
Mem:          ${instance.ramMb}M        ${used}M        ${avail}M"
            }

            else -> "sh: $cmd: command not found (type 'help' or import PRoot + rootfs in PRoot/ROM app)"
        }
    }
}
