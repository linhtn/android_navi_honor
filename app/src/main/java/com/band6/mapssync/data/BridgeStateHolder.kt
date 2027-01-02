package com.band6.mapssync.data

import android.content.Context
import com.band6.mapssync.domain.Band6Formatter
import com.band6.mapssync.domain.Band6Payload
import com.band6.mapssync.domain.DispatchLogEntry
import com.band6.mapssync.domain.GoogleMapsParser
import com.band6.mapssync.domain.NavigationThrottleEngine
import com.band6.mapssync.domain.ParsedNavigationStep
import com.band6.mapssync.domain.RawMapNotification
import com.band6.mapssync.domain.ThrottleAction
import com.band6.mapssync.service.Band6NotificationEmitter
import com.band6.mapssync.service.KeepAliveForegroundService
import com.band6.mapssync.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class BridgeRuntimeState(
    val syncRunning: Boolean = false,
    val syncPaused: Boolean = false,
    val liveUpdatesWarning: Boolean = false,
    val activeStep: ParsedNavigationStep? = null,
    val activePayload: Band6Payload? = null,
    val lastRawNotification: RawMapNotification? = null,
    val pushedCount: Int = 0,
    val filteredCount: Int = 0,
    val nextThresholdMeters: Int? = null,
    val logs: List<DispatchLogEntry> = emptyList()
)

object BridgeStateHolder {

    private const val MAX_LOGS = 200
    private val throttleEngine = NavigationThrottleEngine()
    private val logIdSeq = AtomicLong(1L)
    private val timeFormatter = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(BridgeRuntimeState())
    val state: StateFlow<BridgeRuntimeState> = _state.asStateFlow()

    fun init(context: Context) {
        SettingsRepository.init(context)
        val savedRunning = SettingsRepository.syncEnabled.value
        val nextThreshold = throttleEngine.nextThresholdAfterLast(SettingsRepository.settings.value)
        _state.update {
            it.copy(
                syncRunning = savedRunning && PermissionHelper.hasRequiredPermissions(context),
                nextThresholdMeters = nextThreshold
            )
        }
    }

    fun startSync(context: Context): Boolean {
        if (!PermissionHelper.hasRequiredPermissions(context)) return false
        SettingsRepository.setSyncEnabled(true)
        _state.update {
            it.copy(
                syncRunning = true,
                syncPaused = false,
                nextThresholdMeters = throttleEngine.nextThresholdAfterLast(SettingsRepository.settings.value)
            )
        }
        // Start KeepAliveForegroundService RIGHT NOW while app is in foreground so Android 14–17
        // grants foreground exemption cleanly without ForegroundServiceStartNotAllowedException.
        KeepAliveForegroundService.start(context)
        return true
    }

    fun togglePause() {
        _state.update { it.copy(syncPaused = !it.syncPaused) }
    }

    fun stopSync(context: Context) {
        SettingsRepository.setSyncEnabled(false)
        throttleEngine.reset()
        Band6NotificationEmitter.clearAll(context)
        KeepAliveForegroundService.stop(context)
        _state.update {
            it.copy(
                syncRunning = false,
                syncPaused = false,
                liveUpdatesWarning = false,
                activeStep = null,
                activePayload = null,
                nextThresholdMeters = SettingsRepository.settings.value.enabledThresholdsDesc.firstOrNull()
            )
        }
    }

    fun clearLiveUpdatesWarning() {
        _state.update { it.copy(liveUpdatesWarning = false) }
    }

    fun reportLiveUpdatesWarning(raw: RawMapNotification) {
        _state.update {
            it.copy(
                liveUpdatesWarning = true,
                lastRawNotification = raw,
                logs = (listOf(
                    DispatchLogEntry(
                        id = logIdSeq.getAndIncrement(),
                        timestampText = timeFormatter.format(Date()),
                        action = ThrottleAction.BLOCKED,
                        source = "LIVE_UPDATES",
                        bandTitle = "Ẩn nội dung Google Maps",
                        bandBody = "Tắt Live Updates trong Cài đặt Maps",
                        reason = "Phát hiện thông báo ongoing rỗng (Android 15/16 Live Updates)"
                    )
                ) + it.logs).take(MAX_LOGS)
            )
        }
    }

    fun onNavigationSessionEnded(context: Context? = null) {
        context?.let { KeepAliveForegroundService.stop(it) }
        throttleEngine.reset()
        _state.update {
            it.copy(
                liveUpdatesWarning = false,
                activeStep = null,
                activePayload = null,
                nextThresholdMeters = SettingsRepository.settings.value.enabledThresholdsDesc.firstOrNull()
            )
        }
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList(), pushedCount = 0, filteredCount = 0) }
    }

    fun exportDebugReport(context: Context): String {
        val st = _state.value
        val settings = SettingsRepository.settings.value
        val listenerOk = PermissionHelper.isNotificationListenerEnabled(context)
        val notifOk = PermissionHelper.isPostNotificationsGranted(context)
        val batteryOk = PermissionHelper.isIgnoringBatteryOptimizations(context)
        val locOk = PermissionHelper.isLocationGranted(context)
        val fgsMode = com.band6.mapssync.service.KeepAliveForegroundService.activeFgsMode
        val polls = com.band6.mapssync.service.KeepAliveForegroundService.pollTickCount
        val fgsErr = com.band6.mapssync.service.KeepAliveForegroundService.lastFgsError

        val sb = StringBuilder()
        sb.appendLine("=== BAND6 MAPS SYNC DEBUG LOG ===")
        sb.appendLine("Time: ${timeFormatter.format(Date())}")
        sb.appendLine("Pacing: ${settings.alertPacing.name} | Cooldown: ${settings.minCooldownSeconds}s | Style: ${settings.displayStyle.name}")
        sb.appendLine("Perms: listener=$listenerOk, postNotif=$notifOk, batteryIgnored=$batteryOk, loc=$locOk, fgs=$fgsMode, polls=$polls")
        if (!fgsErr.isNullOrBlank()) {
            sb.appendLine("FgsErr: $fgsErr")
        }
        sb.appendLine("Stats: pushed=${st.pushedCount}, filtered=${st.filteredCount}, logs=${st.logs.size}")
        sb.appendLine("---------------------------------")
        st.logs.reversed().forEach { entry ->
            val bodyOneLine = entry.bandBody.replace("\n", " / ")
            val lagText = entry.lagMs?.let { " | lag=${it}ms" }.orEmpty()
            sb.appendLine("[${entry.timestampText}] ${entry.action.name} (${entry.source})$lagText")
            if (entry.rawTitle.isNotEmpty() || entry.rawText.isNotEmpty() || entry.rawSubText.isNotEmpty() || entry.rawBigText.isNotEmpty()) {
                sb.appendLine("  RAW: t=\"${entry.rawTitle}\" | x=\"${entry.rawText}\" | sub=\"${entry.rawSubText}\" | big=\"${entry.rawBigText}\" | icon=${entry.iconHint}")
            }
            sb.appendLine("  BAND: \"${entry.bandTitle}\" :: \"$bodyOneLine\"")
            sb.appendLine("  REASON: ${entry.reason}")
        }
        return sb.toString().trim()
    }

    fun scheduleDelayedTest(
        context: Context,
        delayMs: Long = 5000L
    ) {
        val appContext = context.applicationContext
        scope.launch {
            delay(delayMs)
            processIncomingNotification(
                context = appContext,
                raw = RawMapNotification(
                    title = "150 m",
                    text = "Rẽ phải vào Đ. Nguyễn Trãi",
                    subText = "8 phút · 2,4 km",
                    ongoing = false
                ),
                sourceOverride = "MANUAL_TEST",
                bypassCooldown = true
            )
        }
    }

    fun scheduleArrowSampleTest(
        context: Context,
        delayMs: Long = 5000L
    ) {
        val appContext = context.applicationContext
        scope.launch {
            delay(delayMs)
            val samplePayload = Band6Payload(
                title = "TEST MUI",
                body = "1: ┏━━━► ◄━━━┓\n2: ▲ ▼ ┃ ╭──►\n3: →→→ ←←← ↑↑↑\n4: >>> <<< ^^^",
                distanceLabel = "TEST",
                actionLabel = "Test mũi tên",
                streetLabel = "Kiểm tra font Band 6",
                etaLabel = "",
                urgency = com.band6.mapssync.domain.UrgencyLevel.INFO,
                urgencyBadge = "FONT",
                progressPercent = 50,
                maneuver = com.band6.mapssync.domain.ManeuverType.TURN_RIGHT
            )
            Band6NotificationEmitter.emit(
                context = appContext,
                payload = samplePayload,
                autoDismissOnPhone = false
            )
        }
    }

    fun processIncomingNotification(
        context: Context,
        raw: RawMapNotification,
        sourceOverride: String? = null,
        bypassCooldown: Boolean = false
    ) {
        SettingsRepository.init(context)
        val settings = SettingsRepository.settings.value
        val parsedBase = GoogleMapsParser.parse(raw)
        val parsed = if (sourceOverride != null) parsedBase.copy(source = sourceOverride) else parsedBase
        val hasPerms = PermissionHelper.hasRequiredPermissions(context)
        val current = _state.value

        val lagMs = if (raw.postTimeMs > 0L) (raw.timestampMs - raw.postTimeMs).coerceAtLeast(0L) else null
        val decision = throttleEngine.evaluate(
            step = parsed,
            settings = settings,
            syncRunning = current.syncRunning,
            syncPaused = current.syncPaused,
            hasRequiredPermissions = hasPerms,
            nowMs = raw.timestampMs,
            bypassCooldown = bypassCooldown,
            lagMs = lagMs
        )

        val payload = Band6Formatter.format(parsed, settings)
        var emitted = false

        if (decision.action == ThrottleAction.ALLOW) {
            emitted = Band6NotificationEmitter.emit(
                context = context,
                payload = payload,
                autoDismissOnPhone = settings.autoDismissPhoneNotification
            )
            if (emitted) {
                throttleEngine.markDispatched(parsed, settings, raw.timestampMs)
            }
        }

        val finalAction = if (decision.action == ThrottleAction.ALLOW && !emitted) {
            ThrottleAction.BLOCKED
        } else {
            decision.action
        }
        val finalReason = if (decision.action == ThrottleAction.ALLOW && !emitted) {
            "Không thể phát thông báo (thiếu quyền POST_NOTIFICATIONS)"
        } else {
            decision.reason
        }

        val logEntry = DispatchLogEntry(
            id = logIdSeq.getAndIncrement(),
            timestampText = timeFormatter.format(Date()),
            action = finalAction,
            source = parsed.source,
            bandTitle = payload.title,
            bandBody = payload.body,
            reason = finalReason,
            rawTitle = raw.title,
            rawText = raw.text,
            rawSubText = raw.subText,
            rawBigText = raw.bigText,
            iconHint = raw.iconHint.name,
            lagMs = lagMs
        )

        _state.update { prev ->
            val topLog = prev.logs.firstOrNull()
            val isDuplicateFiltered = finalAction == ThrottleAction.FILTERED &&
                topLog != null &&
                topLog.action == ThrottleAction.FILTERED &&
                topLog.bandTitle == logEntry.bandTitle &&
                topLog.bandBody == logEntry.bandBody &&
                topLog.reason == logEntry.reason

            val nextLogs = if (isDuplicateFiltered) {
                prev.logs
            } else {
                (listOf(logEntry) + prev.logs).take(MAX_LOGS)
            }

            prev.copy(
                liveUpdatesWarning = false,
                lastRawNotification = raw,
                activeStep = if (finalAction == ThrottleAction.ALLOW) parsed else prev.activeStep,
                activePayload = if (finalAction == ThrottleAction.ALLOW) payload else prev.activePayload,
                pushedCount = if (finalAction == ThrottleAction.ALLOW) prev.pushedCount + 1 else prev.pushedCount,
                filteredCount = if (finalAction == ThrottleAction.FILTERED) prev.filteredCount + 1 else prev.filteredCount,
                nextThresholdMeters = throttleEngine.nextThresholdAfterLast(settings),
                logs = nextLogs
            )
        }
    }
}
