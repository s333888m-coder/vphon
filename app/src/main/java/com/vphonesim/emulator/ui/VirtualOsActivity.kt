package com.vphonesim.emulator.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import com.vphonesim.emulator.R
import com.vphonesim.emulator.data.InstanceRepository
import com.vphonesim.emulator.databinding.ActivityVirtualOsBinding
import com.vphonesim.emulator.databinding.DialogTerminalBinding
import com.vphonesim.emulator.engine.ContainerManager
import com.vphonesim.emulator.engine.NativeContainerBridge
import com.vphonesim.emulator.engine.VirtualOsEngine
import com.vphonesim.emulator.model.AndroidOsVersion
import com.vphonesim.emulator.model.VirtualApp
import com.vphonesim.emulator.model.VirtualInstance
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VirtualOsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityVirtualOsBinding
    private lateinit var repository: InstanceRepository
    private lateinit var containerManager: ContainerManager
    private lateinit var instance: VirtualInstance
    private lateinit var appAdapter: VirtualAppAdapter
    private val handler = Handler(Looper.getMainLooper())

    private val romFilePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val saved = containerManager.importRomArchive(
                instance.id,
                uri,
                uri.lastPathSegment?.substringAfterLast('/') ?: "custom_rom.img"
            )
            if (saved != null) {
                instance.customRomPath = saved.absolutePath
                repository.updateInstance(instance)
                configureWallpaperAndHeader()
                Toast.makeText(this, "ROM imported to ${saved.name}", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Failed to import ROM file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val prootBinaryPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val ok = containerManager.importProotBinary(instance.id, uri)
            if (ok) {
                configureWallpaperAndHeader()
                Toast.makeText(this, "PRoot binary installed & marked executable!", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Failed to import PRoot binary", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVirtualOsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        repository = InstanceRepository(this)
        containerManager = ContainerManager(this)

        val instanceId = intent.getStringExtra(EXTRA_INSTANCE_ID)
        val loaded = instanceId?.let { repository.getInstanceById(it) }
        if (loaded == null) {
            Toast.makeText(this, "Instance not found", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        instance = loaded
        containerManager.getContainerRoot(instance.id)

        configureWallpaperAndHeader()
        setupAppGrid()
        setupNavigationAndFloatingBall()

        if (VirtualOsEngine.isRunning(instance.id)) {
            showDesktopImmediately()
        } else {
            runBootSequence()
        }
    }

    private fun configureWallpaperAndHeader() {
        val wallpaperRes = when (instance.osVersion) {
            AndroidOsVersion.ANDROID_7_NOUGAT -> R.drawable.bg_virtual_wallpaper_7
            AndroidOsVersion.ANDROID_10_Q -> R.drawable.bg_virtual_wallpaper_10
            AndroidOsVersion.ANDROID_12_SNOW_CONE -> R.drawable.bg_virtual_wallpaper_12
        }
        binding.virtualRootContainer.setBackgroundResource(wallpaperRes)

        binding.tvVirtualStatusOs.text = "${instance.name} • ${instance.osVersion.shortName}"
        binding.tvVirtualStatusRoot.text = if (instance.rootEnabled) "# ROOT" else "NO ROOT"
        binding.tvVirtualClock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        val mode = containerManager.getRuntimeMode(instance.id)
        binding.tvDesktopTitle.text = "${instance.osVersion.displayName} Virtual OS"
        val rootState = if (instance.rootEnabled) "Enabled (su/proot -0)" else "Disabled"
        binding.tvDesktopSubtitle.text = "RAM: ${instance.ramMb}MB • Root: $rootState • $mode"
    }

    private fun setupAppGrid() {
        appAdapter = VirtualAppAdapter(instance.installedApps) { app ->
            openVirtualApp(app)
        }
        binding.rvVirtualApps.layoutManager = GridLayoutManager(this, 3)
        binding.rvVirtualApps.adapter = appAdapter
    }

    private fun runBootSequence() {
        VirtualOsEngine.markBooting(instance.id)
        binding.bootOverlay.visibility = View.VISIBLE
        binding.desktopContainer.visibility = View.GONE
        binding.floatingBall.visibility = View.GONE
        binding.tvBootOsLogo.text = instance.osVersion.shortName.uppercase(Locale.getDefault())

        val containerRoot = containerManager.getContainerRoot(instance.id).absolutePath
        val prootReady = containerManager.isProotReady(instance.id)
        val logs = NativeContainerBridge.getBootSequenceLogs(instance, containerRoot, prootReady)
        val builder = StringBuilder()

        logs.forEachIndexed { index, line ->
            handler.postDelayed({
                builder.append(line).append("
")
                binding.tvBootLog.text = builder.toString()
                if (index == logs.lastIndex) {
                    handler.postDelayed({
                        VirtualOsEngine.markRunning(instance.id)
                        showDesktopImmediately()
                    }, 300L)
                }
            }, (index * 190L))
        }
    }

    private fun showDesktopImmediately() {
        binding.bootOverlay.visibility = View.GONE
        binding.desktopContainer.visibility = View.VISIBLE
        binding.floatingBall.visibility = View.VISIBLE
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupNavigationAndFloatingBall() {
        binding.btnNavBack.setOnClickListener {
            Toast.makeText(this, "Virtual Back pressed", Toast.LENGTH_SHORT).show()
        }
        binding.btnNavHome.setOnClickListener {
            finish()
        }
        binding.btnNavSwitch.setOnClickListener {
            showInstanceSwitcherDialog()
        }

        var dX = 0f
        var dY = 0f
        var downX = 0f
        var downY = 0f

        binding.floatingBall.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dX = view.x - event.rawX
                    dY = view.y - event.rawY
                    downX = event.rawX
                    downY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    view.x = event.rawX + dX
                    view.y = event.rawY + dY
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = Math.hypot((event.rawX - downX).toDouble(), (event.rawY - downY).toDouble())
                    if (moved < 15) {
                        showFloatingBallMenu()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun showFloatingBallMenu() {
        val items = arrayOf(
            "Switch Running OS Instance",
            "Toggle Root (Currently ${if (instance.rootEnabled) "ON" else "OFF"})",
            "Minimize to Hub (Keep Running)",
            "Power Off This Instance"
        )
        AlertDialog.Builder(this)
            .setTitle("VPhone Control • ${instance.name}")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showInstanceSwitcherDialog()
                    1 -> {
                        instance.rootEnabled = !instance.rootEnabled
                        repository.updateInstance(instance)
                        configureWallpaperAndHeader()
                        Toast.makeText(
                            this,
                            "Root ${if (instance.rootEnabled) "Enabled" else "Disabled"}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    2 -> finish()
                    3 -> {
                        VirtualOsEngine.stopInstance(instance.id)
                        Toast.makeText(this, "${instance.name} powered off", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                }
            }
            .show()
    }

    private fun showInstanceSwitcherDialog() {
        val all = repository.getAllInstances()
        val labels = all.map { inst ->
            val state = if (VirtualOsEngine.isRunning(inst.id)) "RUNNING" else "STOPPED"
            val currentTag = if (inst.id == instance.id) " (Current)" else ""
            "${inst.name} [${inst.osVersion.shortName}] - $state$currentTag"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Switch Virtual OS Instance")
            .setItems(labels) { _, index ->
                val target = all[index]
                if (target.id != instance.id) {
                    val intent = Intent(this, VirtualOsActivity::class.java).apply {
                        putExtra(EXTRA_INSTANCE_ID, target.id)
                    }
                    startActivity(intent)
                    finish()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun openVirtualApp(app: VirtualApp) {
        when (app.id) {
            "terminal" -> showRootTerminalDialog()
            "superuser" -> showSuperUserDialog()
            "settings" -> showVirtualOsSettingsDialog()
            "files" -> showVirtualFilesDialog()
            "rom_loader" -> showProotAndRomDialog()
            "engine_guide" -> showTwoyiAndProotGuideDialog()
            else -> {
                Toast.makeText(
                    this,
                    "Launched ${app.name} inside ${instance.osVersion.shortName}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun showRootTerminalDialog() {
        val termBinding = DialogTerminalBinding.inflate(LayoutInflater.from(this))
        val mode = containerManager.getRuntimeMode(instance.id)
        termBinding.tvTerminalHeader.text =
            "${instance.name} (${instance.osVersion.shortName}) • $mode"

        val outputBuilder = StringBuilder()
        outputBuilder.append("${NativeContainerBridge.getEngineBanner()}
")
        outputBuilder.append("Android ${instance.osVersion.versionCodeString} (API ${instance.osVersion.apiLevel}) | Root: ${if (instance.rootEnabled) "ON" else "OFF"}
")
        outputBuilder.append("Type 'su', 'engine', 'getprop', 'ls', or 'help'.

")
        termBinding.tvTerminalOutput.text = outputBuilder.toString()

        val runCommand = {
            val cmd = termBinding.etTerminalInput.text.toString().trim()
            if (cmd.isNotEmpty()) {
                val prompt = if (VirtualOsEngine.isInRootShell(instance.id)) "root@vphone:/ # " else "u0@vphone:/ $ "
                if (cmd == "clear") {
                    outputBuilder.clear()
                } else {
                    outputBuilder.append(prompt).append(cmd).append("
")
                    val result = VirtualOsEngine.executeShellCommand(instance, containerManager, cmd)
                    if (result.isNotEmpty()) {
                        outputBuilder.append(result).append("
")
                    }
                }
                termBinding.tvTerminalOutput.text = outputBuilder.toString()
                termBinding.etTerminalInput.setText("")
                termBinding.scrollTerminal.post {
                    termBinding.scrollTerminal.fullScroll(View.FOCUS_DOWN)
                }
            }
        }

        termBinding.btnRunCmd.setOnClickListener { runCommand() }

        AlertDialog.Builder(this)
            .setView(termBinding.root)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showSuperUserDialog() {
        val status = if (instance.rootEnabled) "ACTIVE (/system/xbin/su + PRoot -0)" else "DISABLED"
        AlertDialog.Builder(this)
            .setTitle("SuperUser (Root Manager)")
            .setMessage(
                "Instance: ${instance.name}
" +
                "OS: ${instance.osVersion.displayName}
" +
                "Root Status: $status
" +
                "JNI Engine: ${if (NativeContainerBridge.isNativeLibraryLoaded()) "Loaded" else "Fallback"}

" +
                "Apps with Root Permission:
" +
                instance.installedApps.filter { it.rootGranted }.joinToString("
") { "• ${it.name} (${it.packageName})" }
            )
            .setPositiveButton(if (instance.rootEnabled) "Disable Root" else "Enable Root") { _, _ ->
                instance.rootEnabled = !instance.rootEnabled
                repository.updateInstance(instance)
                configureWallpaperAndHeader()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showVirtualOsSettingsDialog() {
        val os = instance.osVersion
        AlertDialog.Builder(this)
            .setTitle("About Virtual Phone")
            .setMessage(
                "Instance Name: ${instance.name}
" +
                "Android Version: ${os.versionCodeString} (${os.codename})
" +
                "API Level: ${os.apiLevel}
" +
                "Build ID: ${os.buildId}
" +
                "Kernel: ${os.kernelVersion}
" +
                "Virtual RAM: ${instance.ramMb} MB
" +
                "Resolution: ${instance.resolution}
" +
                "Root Access: ${if (instance.rootEnabled) "Granted" else "Off"}
" +
                "Container Path:
${containerManager.getContainerRoot(instance.id).absolutePath}
" +
                "Imported ROM: ${instance.customRomPath ?: "None"}"
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showVirtualFilesDialog() {
        val realFiles = containerManager.listVirtualFiles(instance.id)
        val listing = if (realFiles.isEmpty()) "(Empty rootfs)" else realFiles.joinToString("
")
        AlertDialog.Builder(this)
            .setTitle("Isolated Container FS (${instance.osVersion.shortName})")
            .setMessage("Path: ${containerManager.getRootfsDir(instance.id).absolutePath}

$listing")
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showProotAndRomDialog() {
        val prootInstalled = containerManager.getProotBinaryFile(instance.id).exists()
        val prootReady = containerManager.isProotReady(instance.id)
        AlertDialog.Builder(this)
            .setTitle("PRoot & AOSP ROM Manager")
            .setMessage(
                "Native C++ Library: ${if (NativeContainerBridge.isNativeLibraryLoaded()) "LOADED" else "NOT LOADED"}
" +
                "PRoot Binary: ${if (prootInstalled) "INSTALLED" else "NOT IMPORTED"}
" +
                "Real PRoot RootFS Ready: ${if (prootReady) "YES (Live Execution)" else "NO (Using Built-in Sandbox)"}
" +
                "ROM Archive: ${instance.customRomPath ?: "Default Built-in Profile"}

" +
                "Use the buttons below to import an arm64 PRoot binary or an external ROM/RootFS archive into this instance."
            )
            .setPositiveButton("Import ROM (.tar.gz/.img)") { _, _ ->
                romFilePicker.launch(arrayOf("*/*"))
            }
            .setNeutralButton("Import PRoot Binary") { _, _ ->
                prootBinaryPicker.launch(arrayOf("*/*"))
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showTwoyiAndProotGuideDialog() {
        AlertDialog.Builder(this)
            .setTitle("Twoyi / Termux-PRoot Setup Guide")
            .setMessage(
                "How to run real full-OS containers with this app:

" +
                "OPTION A — Termux PRoot (Linux/CLI RootFS):
" +
                "1. Extract the arm64 'proot' binary from Termux packages.
" +
                "2. Tap 'PRoot / ROM' -> 'Import PRoot Binary'.
" +
                "3. Extract a rootfs (containing /bin/sh or /system/bin/sh) into the instance's rootfs/ directory.
" +
                "4. Root Terminal automatically switches to NATIVE_PROOT_ACTIVE mode with real fake-root (-0)!

" +
                "OPTION B — Twoyi (Full Android UI Virtualization):
" +
                "1. Clone open-source Twoyi (github.com/twoyi/twoyi) and compile its AOSP 8/10/12 rootfs.tar.gz.
" +
                "2. Drop Twoyi's native container .so libraries into app/src/main/jniLibs/arm64-v8a/.
" +
                "3. Call Twoyi's container launcher from NativeContainerBridge.kt.

" +
                "Full step-by-step instructions are in NATIVE_ENGINE_GUIDE.md inside the repo."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }

    companion object {
        const val EXTRA_INSTANCE_ID = "extra_instance_id"
    }
}
