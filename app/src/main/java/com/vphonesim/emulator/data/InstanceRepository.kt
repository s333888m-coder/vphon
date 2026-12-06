package com.vphonesim.emulator.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.vphonesim.emulator.model.AndroidOsVersion
import com.vphonesim.emulator.model.VirtualInstance

class InstanceRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    fun getAllInstances(): MutableList<VirtualInstance> {
        val json = prefs.getString(KEY_INSTANCES, null)
        if (json.isNullOrEmpty()) {
            val defaults = createDefaultInstances()
            saveInstances(defaults)
            return defaults
        }
        val type = object : TypeToken<MutableList<VirtualInstance>>() {}.type
        return try {
            val loaded = gson.fromJson<MutableList<VirtualInstance>>(json, type)
            if (loaded.isNullOrEmpty()) createDefaultInstances() else loaded
        } catch (e: Exception) {
            createDefaultInstances()
        }
    }

    fun getInstanceById(id: String): VirtualInstance? {
        return getAllInstances().firstOrNull { it.id == id }
    }

    fun saveInstances(instances: List<VirtualInstance>) {
        prefs.edit().putString(KEY_INSTANCES, gson.toJson(instances)).apply()
    }

    fun addInstance(instance: VirtualInstance) {
        val list = getAllInstances()
        list.add(instance)
        saveInstances(list)
    }

    fun updateInstance(updated: VirtualInstance) {
        val list = getAllInstances()
        val index = list.indexOfFirst { it.id == updated.id }
        if (index != -1) {
            list[index] = updated
            saveInstances(list)
        }
    }

    fun deleteInstance(id: String) {
        val list = getAllInstances()
        list.removeAll { it.id == id }
        saveInstances(list)
    }

    private fun createDefaultInstances(): MutableList<VirtualInstance> {
        return mutableListOf(
            VirtualInstance(
                name = "Android 7.1 (Legacy)",
                osVersion = AndroidOsVersion.ANDROID_7_NOUGAT,
                rootEnabled = true,
                ramMb = 2048,
                resolution = "720x1280"
            ),
            VirtualInstance(
                name = "Android 10 (Balanced)",
                osVersion = AndroidOsVersion.ANDROID_10_Q,
                rootEnabled = true,
                ramMb = 4096,
                resolution = "1080x1920"
            ),
            VirtualInstance(
                name = "Android 12 (Modern)",
                osVersion = AndroidOsVersion.ANDROID_12_SNOW_CONE,
                rootEnabled = true,
                ramMb = 6144,
                resolution = "1080x2400"
            )
        )
    }

    companion object {
        private const val PREF_NAME = "vphonesim_v2_instances_prefs"
        private const val KEY_INSTANCES = "instances_json"
    }
}
