package com.vphonesim.emulator.engine

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * Manages real per-instance isolated storage directories inside app private storage:
 *   /data/user/0/com.vphonesim.emulator/files/vphone_containers/<instanceId>/
 *     ├── bin/proot        (optional imported Termux/PRoot binary)
 *     ├── rootfs/          (real extracted rootfs / virtual filesystem)
 *     └── roms/            (imported .tar.gz / .img ROM files)
 */
class ContainerManager(private val context: Context) {

    fun getContainerRoot(instanceId: String): File {
        val dir = File(context.filesDir, "vphone_containers/$instanceId")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        NativeContainerBridge.prepareContainerDirectories(dir.absolutePath)
        return dir
    }

    fun getRootfsDir(instanceId: String): File = File(getContainerRoot(instanceId), "rootfs")

    fun getProotBinaryFile(instanceId: String): File = File(getContainerRoot(instanceId), "bin/proot")

    fun getTmpDir(instanceId: String): File = File(getContainerRoot(instanceId), "rootfs/tmp")

    fun getRomsDir(instanceId: String): File = File(getContainerRoot(instanceId), "roms")

    fun isProotReady(instanceId: String): Boolean {
        return NativeContainerBridge.isProotReady(
            getProotBinaryFile(instanceId).absolutePath,
            getRootfsDir(instanceId).absolutePath
        )
    }

    fun getRuntimeMode(instanceId: String): NativeContainerBridge.RuntimeMode {
        return NativeContainerBridge.getRuntimeModeForContainer(
            getProotBinaryFile(instanceId).absolutePath,
            getRootfsDir(instanceId).absolutePath
        )
    }

    fun importProotBinary(instanceId: String, sourceUri: Uri): Boolean {
        return try {
            val target = getProotBinaryFile(instanceId)
            target.parentFile?.mkdirs()
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                }
            } ?: return false
            target.setExecutable(true, false)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun importRomArchive(instanceId: String, sourceUri: Uri, fileName: String): File? {
        return try {
            val safeName = fileName.ifBlank { "custom_rom.img" }
            val target = File(getRomsDir(instanceId), safeName)
            target.parentFile?.mkdirs()
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            target
        } catch (e: Exception) {
            null
        }
    }

    fun listVirtualFiles(instanceId: String): List<String> {
        val rootfs = getRootfsDir(instanceId)
        val entries = rootfs.listFiles()?.sortedBy { it.name } ?: return emptyList()
        return entries.map { f ->
            val tag = if (f.isDirectory) "[DIR] " else "[FILE]"
            "$tag /${f.name}"
        }
    }

    fun deleteContainer(instanceId: String) {
        val dir = File(context.filesDir, "vphone_containers/$instanceId")
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }
}
