package com.example.device

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DeviceTelemetry(
    val thermalStatusCode: Int = 0,
    val thermalStatusLabel: String = "Nominal",
    val thermalHeadroom: Float? = null,
    val batteryTempC: Float = 0f,
    val freeRamGb: Float = 0f,
    val totalRamGb: Float = 0f,
    val shouldPauseIngest: Boolean = false,
    val pauseReason: String? = null,
) {
    val hasEnoughRamForGemma: Boolean
        get() = totalRamGb >= 5.5f // Accounts for OS-reserved RAM on 6 GB devices
}

class ThermalMonitor(private val context: Context) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

    private val _telemetry = MutableStateFlow(readSnapshot())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private var registered = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val rawTemp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
            val tempC = rawTemp / 10f
            updateSnapshot(batteryTempOverride = tempC)
        }
    }

    private val thermalListener: PowerManager.OnThermalStatusChangedListener? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            PowerManager.OnThermalStatusChangedListener { status ->
                updateSnapshot(thermalStatusOverride = status)
            }
        } else {
            null
        }

    fun start() {
        if (registered) return
        registered = true
        try {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val sticky = context.registerReceiver(batteryReceiver, filter)
            val temp = (sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
            updateSnapshot(batteryTempOverride = temp)
        } catch (_: Exception) {
            // Safe fallback on restricted test contexts
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListener != null) {
            try {
                powerManager.addThermalStatusListener(context.mainExecutor, thermalListener)
            } catch (_: Exception) {
                // Device may not implement thermal HAL
            }
        }
    }

    fun stop() {
        if (!registered) return
        registered = false
        try {
            context.unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListener != null) {
            try {
                powerManager.removeThermalStatusListener(thermalListener)
            } catch (_: Exception) {
            }
        }
    }

    fun refresh(): DeviceTelemetry {
        val snap = readSnapshot(previousTemp = _telemetry.value.batteryTempC)
        _telemetry.value = snap
        return snap
    }

    private fun updateSnapshot(
        thermalStatusOverride: Int? = null,
        batteryTempOverride: Float? = null,
    ) {
        _telemetry.update { current ->
            readSnapshot(
                thermalStatusOverride = thermalStatusOverride,
                previousTemp = batteryTempOverride ?: current.batteryTempC,
            )
        }
    }

    private fun readSnapshot(
        thermalStatusOverride: Int? = null,
        previousTemp: Float = 0f,
    ): DeviceTelemetry {
        val statusCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            thermalStatusOverride ?: runCatching { powerManager.currentThermalStatus }.getOrDefault(0)
        } else {
            0
        }

        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val value = powerManager.getThermalHeadroom(10)
                if (value.isNaN() || value <= 0f) null else value
            }.getOrNull()
        } else {
            null
        }

        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val freeGb = memInfo.availMem / (1024f * 1024f * 1024f)
        val totalGb = memInfo.totalMem / (1024f * 1024f * 1024f)

        val statusLabel = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> when (statusCode) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
                else -> "Nominal"
            }
            previousTemp >= 43f -> "Hot"
            previousTemp >= 39f -> "Warm"
            else -> "Nominal"
        }

        val thermalHot = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            statusCode >= PowerManager.THERMAL_STATUS_SEVERE
        val batteryHot = previousTemp >= 43f
        val headroomHot = headroom != null && headroom >= 0.95f

        val reason = when {
            thermalHot -> "Device thermal status is $statusLabel"
            batteryHot -> "Battery temperature reached ${"%.1f".format(previousTemp)}°C"
            headroomHot -> "Thermal headroom nearly exhausted"
            else -> null
        }

        return DeviceTelemetry(
            thermalStatusCode = statusCode,
            thermalStatusLabel = statusLabel,
            thermalHeadroom = headroom,
            batteryTempC = previousTemp,
            freeRamGb = freeGb,
            totalRamGb = totalGb,
            shouldPauseIngest = reason != null,
            pauseReason = reason,
        )
    }
}
