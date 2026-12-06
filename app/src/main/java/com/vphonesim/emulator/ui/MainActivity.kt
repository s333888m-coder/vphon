package com.vphonesim.emulator.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.vphonesim.emulator.data.InstanceRepository
import com.vphonesim.emulator.databinding.ActivityMainBinding
import com.vphonesim.emulator.databinding.DialogCreateInstanceBinding
import com.vphonesim.emulator.engine.ContainerManager
import com.vphonesim.emulator.engine.NativeContainerBridge
import com.vphonesim.emulator.engine.VirtualOsEngine
import com.vphonesim.emulator.model.AndroidOsVersion
import com.vphonesim.emulator.model.VirtualInstance

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repository: InstanceRepository
    private lateinit var containerManager: ContainerManager
    private lateinit var adapter: InstanceAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        repository = InstanceRepository(this)
        containerManager = ContainerManager(this)
        binding.tvEngineStatus.text = NativeContainerBridge.getEngineBanner()

        setupRecyclerView()
        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        refreshInstances()
    }

    private fun setupRecyclerView() {
        adapter = InstanceAdapter(
            items = emptyList(),
            containerManager = containerManager,
            onLaunch = { instance -> launchInstance(instance) },
            onStop = { instance ->
                VirtualOsEngine.stopInstance(instance.id)
                Toast.makeText(this, "${instance.name} powered off", Toast.LENGTH_SHORT).show()
                refreshInstances()
            },
            onEdit = { instance -> showEditOrDeleteDialog(instance) },
            onRootToggled = { instance, enabled ->
                instance.rootEnabled = enabled
                repository.updateInstance(instance)
                val state = if (enabled) "enabled" else "disabled"
                Toast.makeText(this, "Root $state for ${instance.name}", Toast.LENGTH_SHORT).show()
                refreshInstances()
            }
        )
        binding.rvInstances.layoutManager = LinearLayoutManager(this)
        binding.rvInstances.adapter = adapter
    }

    private fun setupListeners() {
        binding.fabCreateInstance.setOnClickListener {
            showCreateInstanceDialog()
        }

        binding.btnStopAll.setOnClickListener {
            val runningCount = VirtualOsEngine.getRunningInstanceIds().size
            if (runningCount == 0) {
                Toast.makeText(this, "No instances are currently running", Toast.LENGTH_SHORT).show()
            } else {
                VirtualOsEngine.stopAll()
                Toast.makeText(this, "Stopped $runningCount running instance(s)", Toast.LENGTH_SHORT).show()
                refreshInstances()
            }
        }

        binding.btnInfo.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("VPhoneSim v2 Native Engine")
                .setMessage(
                    "${NativeContainerBridge.getEngineBanner()}

" +
                    "• Supported OS Profiles:
" +
                    "  1. Android 7.1.2 (Nougat / API 25)
" +
                    "  2. Android 10.0 (Q / API 29)
" +
                    "  3. Android 12.0 (Snow Cone / API 31)

" +
                    "• Native PRoot + Twoyi Integration:
" +
                    "  Each instance gets its own isolated container folder via C++ JNI. " +
                    "Open 'PRoot / ROM' inside any booted instance to import a Termux proot binary & rootfs or follow the built-in Twoyi AOSP integration guide."
                )
                .setPositiveButton("Got it", null)
                .show()
        }
    }

    private fun refreshInstances() {
        val instances = repository.getAllInstances()
        instances.forEach { containerManager.getContainerRoot(it.id) }
        adapter.submitList(instances)

        val runningCount = VirtualOsEngine.getRunningInstanceIds().size
        binding.tvRunningSummary.text = "$runningCount Running • ${instances.size} Instances"
    }

    private fun launchInstance(instance: VirtualInstance) {
        val intent = Intent(this, VirtualOsActivity::class.java).apply {
            putExtra(VirtualOsActivity.EXTRA_INSTANCE_ID, instance.id)
        }
        startActivity(intent)
    }

    private fun showCreateInstanceDialog() {
        val dialogBinding = DialogCreateInstanceBinding.inflate(LayoutInflater.from(this))

        AlertDialog.Builder(this)
            .setTitle("Create Virtual OS Instance")
            .setView(dialogBinding.root)
            .setPositiveButton("Create") { _, _ ->
                val osVersion = when {
                    dialogBinding.rbAndroid12.isChecked -> AndroidOsVersion.ANDROID_12_SNOW_CONE
                    dialogBinding.rbAndroid10.isChecked -> AndroidOsVersion.ANDROID_10_Q
                    else -> AndroidOsVersion.ANDROID_7_NOUGAT
                }
                val ramMb = when {
                    dialogBinding.rbRam8.isChecked -> 8192
                    dialogBinding.rbRam6.isChecked -> 6144
                    dialogBinding.rbRam4.isChecked -> 4096
                    else -> 2048
                }
                val resolution = when (osVersion) {
                    AndroidOsVersion.ANDROID_7_NOUGAT -> "720x1280"
                    AndroidOsVersion.ANDROID_10_Q -> "1080x1920"
                    AndroidOsVersion.ANDROID_12_SNOW_CONE -> "1080x2400"
                }
                val rawName = dialogBinding.etInstanceName.text?.toString()?.trim().orEmpty()
                val name = rawName.ifEmpty { "${osVersion.shortName} Instance" }
                val rootEnabled = dialogBinding.switchDialogRoot.isChecked

                val newInstance = VirtualInstance(
                    name = name,
                    osVersion = osVersion,
                    rootEnabled = rootEnabled,
                    ramMb = ramMb,
                    resolution = resolution
                )
                repository.addInstance(newInstance)
                containerManager.getContainerRoot(newInstance.id)
                refreshInstances()
                Toast.makeText(this, "Created $name", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditOrDeleteDialog(instance: VirtualInstance) {
        val options = arrayOf(
            "Cycle OS Version (7.1 → 10 → 12)",
            "Clone Instance",
            "Delete Instance & Wipe Container"
        )
        AlertDialog.Builder(this)
            .setTitle(instance.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        if (VirtualOsEngine.isRunning(instance.id)) {
                            VirtualOsEngine.stopInstance(instance.id)
                        }
                        instance.osVersion = when (instance.osVersion) {
                            AndroidOsVersion.ANDROID_7_NOUGAT -> AndroidOsVersion.ANDROID_10_Q
                            AndroidOsVersion.ANDROID_10_Q -> AndroidOsVersion.ANDROID_12_SNOW_CONE
                            AndroidOsVersion.ANDROID_12_SNOW_CONE -> AndroidOsVersion.ANDROID_7_NOUGAT
                        }
                        repository.updateInstance(instance)
                        refreshInstances()
                        Toast.makeText(this, "Switched to ${instance.osVersion.displayName}", Toast.LENGTH_SHORT).show()
                    }
                    1 -> {
                        val clone = instance.copy(
                            id = java.util.UUID.randomUUID().toString(),
                            name = "${instance.name} (Copy)",
                            installedApps = instance.installedApps.toMutableList()
                        )
                        repository.addInstance(clone)
                        containerManager.getContainerRoot(clone.id)
                        refreshInstances()
                        Toast.makeText(this, "Cloned ${instance.name}", Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        VirtualOsEngine.stopInstance(instance.id)
                        containerManager.deleteContainer(instance.id)
                        repository.deleteInstance(instance.id)
                        refreshInstances()
                        Toast.makeText(this, "Deleted ${instance.name}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }
}
