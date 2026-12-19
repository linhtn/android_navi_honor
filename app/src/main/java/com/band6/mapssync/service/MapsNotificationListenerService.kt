package com.band6.mapssync.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.band6.mapssync.data.BridgeStateHolder
import com.band6.mapssync.domain.RawMapNotification
import com.band6.mapssync.util.PermissionHelper

class MapsNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        BridgeStateHolder.init(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != PermissionHelper.GOOGLE_MAPS_PACKAGE) return
        val notification = sbn.notification ?: return

        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (!isOngoing) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty().trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()

        val raw = RawMapNotification(
            title = title,
            text = text,
            subText = subText,
            bigText = bigText,
            ongoing = true,
            timestampMs = System.currentTimeMillis()
        )

        if (title.isBlank() && text.isBlank() && bigText.isBlank()) {
            BridgeStateHolder.reportLiveUpdatesWarning(raw)
            return
        }

        BridgeStateHolder.processIncomingNotification(
            context = applicationContext,
            raw = raw
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName != PermissionHelper.GOOGLE_MAPS_PACKAGE) return
        BridgeStateHolder.onNavigationSessionEnded()
    }
}
