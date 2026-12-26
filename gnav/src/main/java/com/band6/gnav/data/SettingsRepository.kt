package com.band6.gnav.data

import android.content.Context
import android.content.SharedPreferences
import com.band6.gnav.domain.AlertPacing
import com.band6.gnav.domain.CompanionApp
import com.band6.gnav.domain.DisplayStyle
import com.band6.gnav.domain.GNavSettings
import com.band6.gnav.domain.LatLng
import com.band6.gnav.domain.MapTheme
import com.band6.gnav.domain.MotorbikeRouteStyle
import com.band6.gnav.domain.PlaceResult
import com.band6.gnav.domain.TravelMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

object SettingsRepository {

    private const val PREFS_NAME = "band6_gnav_prefs"
    private const val KEY_MAP_THEME = "map_theme"
    private const val KEY_TRAVEL_MODE = "travel_mode"
    private const val KEY_MOTORBIKE_STYLE = "motorbike_route_style"
    private const val KEY_DISPLAY_STYLE = "display_style"
    private const val KEY_ALERT_PACING = "alert_pacing"
    private const val KEY_COOLDOWN_SEC = "cooldown_sec"
    private const val KEY_STRIP_DIACRITICS = "strip_diacritics"
    private const val KEY_AUTO_DISMISS = "auto_dismiss"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    private const val KEY_HEADING_UP = "heading_up"
    private const val KEY_COMPANION_APP = "companion_app"
    private const val KEY_RECENT_PLACES = "recent_places"
    private const val MAX_RECENT_PLACES = 8

    private var prefs: SharedPreferences? = null

    private val _settings = MutableStateFlow(GNavSettings())
    val settings: StateFlow<GNavSettings> = _settings.asStateFlow()

    private val _recentPlaces = MutableStateFlow<List<PlaceResult>>(emptyList())
    val recentPlaces: StateFlow<List<PlaceResult>> = _recentPlaces.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        _settings.value = readSettings(sp)
        _recentPlaces.value = readRecentPlaces(sp)
    }

    fun updateSettings(transform: (GNavSettings) -> GNavSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs?.edit()?.apply {
            putString(KEY_MAP_THEME, next.mapTheme.name)
            putString(KEY_TRAVEL_MODE, next.travelMode.name)
            putString(KEY_MOTORBIKE_STYLE, next.motorbikeRouteStyle.name)
            putString(KEY_DISPLAY_STYLE, next.displayStyle.name)
            putString(KEY_ALERT_PACING, next.alertPacing.name)
            putInt(KEY_COOLDOWN_SEC, next.cooldownSeconds.coerceIn(2, 20))
            putBoolean(KEY_STRIP_DIACRITICS, next.stripDiacritics)
            putBoolean(KEY_AUTO_DISMISS, next.autoDismissOnPhone)
            putBoolean(KEY_KEEP_SCREEN_ON, next.keepScreenOn)
            putBoolean(KEY_HEADING_UP, next.headingUp)
            putString(KEY_COMPANION_APP, next.companionApp.name)
            apply()
        }
    }

    fun addRecentPlace(place: PlaceResult) {
        val updated = (listOf(place) + _recentPlaces.value.filterNot {
            it.name.equals(place.name, ignoreCase = true) &&
                kotlin.math.abs(it.location.lat - place.location.lat) < 0.0005 &&
                kotlin.math.abs(it.location.lng - place.location.lng) < 0.0005
        }).take(MAX_RECENT_PLACES)
        _recentPlaces.value = updated
        saveRecentPlaces(updated)
    }

    fun clearRecentPlaces() {
        _recentPlaces.value = emptyList()
        prefs?.edit()?.remove(KEY_RECENT_PLACES)?.apply()
    }

    private fun saveRecentPlaces(list: List<PlaceResult>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("name", p.name)
                    put("subtitle", p.subtitle)
                    put("lat", p.location.lat)
                    put("lng", p.location.lng)
                }
            )
        }
        prefs?.edit()?.putString(KEY_RECENT_PLACES, arr.toString())?.apply()
    }

    private fun readRecentPlaces(sp: SharedPreferences): List<PlaceResult> {
        val raw = sp.getString(KEY_RECENT_PLACES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val lat = obj.optDouble("lat", Double.NaN)
                    val lng = obj.optDouble("lng", Double.NaN)
                    if (lat.isNaN() || lng.isNaN()) continue
                    add(
                        PlaceResult(
                            name = obj.optString("name", "Địa điểm"),
                            subtitle = obj.optString("subtitle", ""),
                            location = LatLng(lat, lng)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun readSettings(sp: SharedPreferences): GNavSettings {
        val mapTheme = sp.getString(KEY_MAP_THEME, null)
            ?.let { runCatching { MapTheme.valueOf(it) }.getOrNull() } ?: MapTheme.LIGHT_VOYAGER
        val travelMode = when (sp.getString(KEY_TRAVEL_MODE, null)) {
            "MOTORBIKE", "MOTORBIKE_CAR" -> TravelMode.MOTORBIKE
            "CAR" -> TravelMode.CAR
            "BICYCLE" -> TravelMode.BICYCLE
            "WALK" -> TravelMode.WALK
            else -> TravelMode.MOTORBIKE
        }
        val displayStyle = sp.getString(KEY_DISPLAY_STYLE, null)
            ?.let { runCatching { DisplayStyle.valueOf(it) }.getOrNull() } ?: DisplayStyle.SIMPLE_CLEAR
        val companionApp = sp.getString(KEY_COMPANION_APP, null)
            ?.let { runCatching { CompanionApp.valueOf(it) }.getOrNull() } ?: CompanionApp.HUAWEI_HEALTH
        val alertPacing = sp.getString(KEY_ALERT_PACING, null)
            ?.let { runCatching { AlertPacing.valueOf(it) }.getOrNull() } ?: AlertPacing.BALANCED
        val motorbikeStyle = sp.getString(KEY_MOTORBIKE_STYLE, null)
            ?.let { runCatching { MotorbikeRouteStyle.valueOf(it) }.getOrNull() }
            ?: MotorbikeRouteStyle.BALANCED_MAIN

        return GNavSettings(
            mapTheme = mapTheme,
            travelMode = travelMode,
            motorbikeRouteStyle = motorbikeStyle,
            displayStyle = displayStyle,
            alertPacing = alertPacing,
            cooldownSeconds = sp.getInt(KEY_COOLDOWN_SEC, 6).coerceIn(2, 20),
            stripDiacritics = sp.getBoolean(KEY_STRIP_DIACRITICS, false),
            autoDismissOnPhone = sp.getBoolean(KEY_AUTO_DISMISS, false),
            keepScreenOn = sp.getBoolean(KEY_KEEP_SCREEN_ON, true),
            headingUp = sp.getBoolean(KEY_HEADING_UP, true),
            companionApp = companionApp
        )
    }
}
