package com.band6.mapssync.data

import android.content.Context
import android.content.SharedPreferences
import com.band6.mapssync.domain.AlertPacing
import com.band6.mapssync.domain.BridgeSettings
import com.band6.mapssync.domain.CompanionApp
import com.band6.mapssync.domain.DisplayStyle
import com.band6.mapssync.domain.ThresholdItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object SettingsRepository {

    private const val PREFS_NAME = "band6_maps_sync_prefs"
    private const val KEY_SYNC_ENABLED = "sync_enabled"
    private const val KEY_THRESHOLDS = "thresholds"
    private const val KEY_DISPLAY_STYLE = "display_style"
    private const val KEY_STRIP_DIACRITICS = "strip_diacritics"
    private const val KEY_ALERT_PACING = "alert_pacing_v2"
    private const val KEY_COOLDOWN = "min_cooldown_sec"
    private const val KEY_AUTO_DISMISS = "auto_dismiss"
    private const val KEY_COMPANION_APP = "companion_app"

    private var prefs: SharedPreferences? = null
    private val _settings = MutableStateFlow(BridgeSettings())
    val settings: StateFlow<BridgeSettings> = _settings.asStateFlow()

    private val _syncEnabled = MutableStateFlow(false)
    val syncEnabled: StateFlow<Boolean> = _syncEnabled.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        _settings.value = readSettings(sp)
        _syncEnabled.value = sp.getBoolean(KEY_SYNC_ENABLED, false)
    }

    fun updateSettings(transform: (BridgeSettings) -> BridgeSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs?.edit()?.apply {
            putString(
                KEY_THRESHOLDS,
                next.thresholds.joinToString(",") { "${it.meters}:${if (it.enabled) 1 else 0}" }
            )
            putString(KEY_DISPLAY_STYLE, next.displayStyle.name)
            putBoolean(KEY_STRIP_DIACRITICS, next.stripDiacritics)
            putString(KEY_ALERT_PACING, next.alertPacing.name)
            putInt(KEY_COOLDOWN, next.minCooldownSeconds.coerceIn(1, 30))
            putBoolean(KEY_AUTO_DISMISS, next.autoDismissPhoneNotification)
            putString(KEY_COMPANION_APP, next.companionApp.name)
            apply()
        }
    }

    fun setSyncEnabled(enabled: Boolean) {
        _syncEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_SYNC_ENABLED, enabled)?.apply()
    }

    private fun readSettings(sp: SharedPreferences): BridgeSettings {
        val thresholdsRaw = sp.getString(KEY_THRESHOLDS, null)
        val thresholds = if (thresholdsRaw.isNullOrBlank()) {
            BridgeSettings.defaultThresholds()
        } else {
            thresholdsRaw.split(",").mapNotNull { token ->
                val parts = token.split(":")
                val meters = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                val enabled = parts.getOrNull(1) != "0"
                ThresholdItem(meters = meters, enabled = enabled)
            }.ifEmpty { BridgeSettings.defaultThresholds() }
        }

        val displayStyle = when (sp.getString(KEY_DISPLAY_STYLE, null)) {
            "SIMPLE_CLEAR", "MAP_ARROW_BIG", "UNICODE_BOLD", "CLEAN", "UNICODE" -> DisplayStyle.SIMPLE_CLEAR
            "ULTRA_SHORT" -> DisplayStyle.ULTRA_SHORT
            "COMPACT_ASCII" -> DisplayStyle.COMPACT_ASCII
            else -> DisplayStyle.SIMPLE_CLEAR
        }

        val companionApp = sp.getString(KEY_COMPANION_APP, null)
            ?.let { runCatching { CompanionApp.valueOf(it) }.getOrNull() }
            ?: CompanionApp.HUAWEI_HEALTH

        val alertPacing = sp.getString(KEY_ALERT_PACING, null)
            ?.let { runCatching { AlertPacing.valueOf(it) }.getOrNull() }
            ?: AlertPacing.PASS_THROUGH

        return BridgeSettings(
            thresholds = thresholds,
            displayStyle = displayStyle,
            stripDiacritics = sp.getBoolean(KEY_STRIP_DIACRITICS, false),
            alertPacing = alertPacing,
            minCooldownSeconds = sp.getInt(KEY_COOLDOWN, 2).coerceIn(1, 30),
            autoDismissPhoneNotification = sp.getBoolean(KEY_AUTO_DISMISS, false),
            companionApp = companionApp
        )
    }
}
