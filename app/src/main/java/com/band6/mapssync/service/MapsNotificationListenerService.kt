package com.band6.mapssync.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.band6.mapssync.data.BridgeStateHolder
import com.band6.mapssync.domain.ManeuverType
import com.band6.mapssync.domain.RawMapNotification
import com.band6.mapssync.util.PermissionHelper
import kotlin.math.abs

class MapsNotificationListenerService : NotificationListenerService() {

    companion object {
        @Volatile
        private var instance: MapsNotificationListenerService? = null

        /**
         * Actively pulls the current Google Maps navigation notification straight from
         * system_server so delayed/batched onNotificationPosted() callbacks cannot stall updates.
         */
        fun pollActiveMapsNotification() {
            val svc = instance ?: return
            if (!BridgeStateHolder.state.value.syncRunning || BridgeStateHolder.state.value.syncPaused) return
            val active = runCatching { svc.activeNotifications }.getOrNull() ?: return
            val mapsSbn = active.firstOrNull { sbn ->
                sbn.packageName == PermissionHelper.GOOGLE_MAPS_PACKAGE &&
                    sbn.notification != null &&
                    (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 &&
                    ((sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
                        sbn.notification.category == Notification.CATEGORY_NAVIGATION)
            } ?: return
            svc.handleStatusBarNotification(mapsSbn, viaPoll = true)
        }
    }

    private var lastRawSignature: String = ""
    private var lastRawAtMs: Long = 0L

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        BridgeStateHolder.init(applicationContext)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) instance = null
        // Auto-rebind if OPPO/ColorOS briefly disconnects the listener service
        runCatching {
            requestRebind(ComponentName(this, MapsNotificationListenerService::class.java))
        }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        handleStatusBarNotification(sbn, viaPoll = false)
    }

    private fun handleStatusBarNotification(sbn: StatusBarNotification, viaPoll: Boolean) {
        if (sbn.packageName != PermissionHelper.GOOGLE_MAPS_PACKAGE) return
        val notification = sbn.notification ?: return

        // Ignore group summary wrapper notifications and non-navigation alerts
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isNavCategory = notification.category == Notification.CATEGORY_NAVIGATION
        if (!isOngoing && !isNavCategory) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
            .ifEmpty { extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString().orEmpty().trim() }
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
            .ifEmpty { notification.tickerText?.toString().orEmpty().trim() }
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty().trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()

        val nowMs = System.currentTimeMillis()
        val signature = "$title|$text|$subText|$bigText"
        val dedupeWindowMs = if (viaPoll) 4_000L else 500L
        if (signature == lastRawSignature && (nowMs - lastRawAtMs) < dedupeWindowMs) {
            return
        }
        lastRawSignature = signature
        lastRawAtMs = nowMs

        val iconHint = classifyArrowFromLargeIcon(applicationContext, notification)

        val raw = RawMapNotification(
            title = title,
            text = text,
            subText = subText,
            bigText = bigText,
            ongoing = true,
            iconHint = iconHint,
            timestampMs = nowMs,
            postTimeMs = sbn.postTime
        )

        if (title.isBlank() && text.isBlank() && bigText.isBlank()) {
            if (!viaPoll) BridgeStateHolder.reportLiveUpdatesWarning(raw)
            return
        }

        // Drop obvious non-navigation ongoing Google Maps notifications only when no distance is present
        val combinedLower = "$title $text $bigText".lowercase()
        val hasDistance = Regex("""\d+\s*(?:m|km|ft)\b""").containsMatchIn(combinedLower)
        val isNoise = !hasDistance && listOf(
            "tải bản đồ", "bản đồ ngoại tuyến", "offline map", "downloading",
            "đánh giá", "chia sẻ vị trí", "sharing location"
        ).any { combinedLower.contains(it) }
        if (isNoise) return

        if (BridgeStateHolder.state.value.syncRunning && !BridgeStateHolder.state.value.syncPaused) {
            KeepAliveForegroundService.start(applicationContext)
        }

        BridgeStateHolder.processIncomingNotification(
            context = applicationContext,
            raw = raw,
            sourceOverride = if (viaPoll) "POLL" else null
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName != PermissionHelper.GOOGLE_MAPS_PACKAGE) return
        BridgeStateHolder.onNavigationSessionEnded(applicationContext)
    }

    /**
     * Fallback: when Google Maps posts only a street name ("Đ. Mễ Trì") and draws the
     * maneuver arrow inside largeIcon, compare the horizontal centroid of bright pixels
     * in the upper half (arrow head) versus the lower half (stem) to infer Left/Right/Straight.
     */
    private fun classifyArrowFromLargeIcon(
        context: Context,
        notification: Notification
    ): ManeuverType = runCatching {
        val drawable = notification.getLargeIcon()?.loadDrawable(context) ?: return@runCatching ManeuverType.UNKNOWN
        val size = 32
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)

        var topSumX = 0.0
        var topWeight = 0.0
        var botSumX = 0.0
        var botWeight = 0.0

        for (y in 2 until size - 2) {
            for (x in 2 until size - 2) {
                val pixel = bitmap.getPixel(x, y)
                val alpha = Color.alpha(pixel)
                if (alpha < 100) continue
                val lum = 0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)
                if (lum < 140.0) continue
                if (y < size / 2) {
                    topSumX += x
                    topWeight += 1.0
                } else {
                    botSumX += x
                    botWeight += 1.0
                }
            }
        }
        bitmap.recycle()

        if (topWeight < 6.0 || botWeight < 6.0) return@runCatching ManeuverType.UNKNOWN
        val delta = (topSumX / topWeight) - (botSumX / botWeight)
        when {
            delta >= 2.2 -> ManeuverType.TURN_RIGHT
            delta <= -2.2 -> ManeuverType.TURN_LEFT
            abs(delta) < 1.2 -> ManeuverType.STRAIGHT
            else -> ManeuverType.UNKNOWN
        }
    }.getOrDefault(ManeuverType.UNKNOWN)
}
