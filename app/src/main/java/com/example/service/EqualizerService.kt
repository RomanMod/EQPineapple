package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.PresetRepository
import com.example.model.EqMode
import com.example.model.EqPreset
import com.example.model.OverlayStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class EqualizerService : Service() {

    companion object {
        const val CHANNEL_ID = "pro_eq_service_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.example.service.ACTION_START"
        const val ACTION_STOP = "com.example.service.ACTION_STOP"
        const val ACTION_TOGGLE = "com.example.service.ACTION_TOGGLE"
        const val ACTION_REFRESH = "com.example.service.ACTION_REFRESH"
        const val ACTION_SHOW_OVERLAY = "com.example.service.ACTION_SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "com.example.service.ACTION_HIDE_OVERLAY"
        const val ACTION_TOGGLE_OVERLAY = "com.example.service.ACTION_TOGGLE_OVERLAY"
        const val ACTION_SET_OVERLAY_STYLE = "com.example.service.ACTION_SET_OVERLAY_STYLE"
        const val EXTRA_OVERLAY_STYLE = "extra_overlay_style"

        fun start(context: Context) {
            val intent = Intent(context, EqualizerService::class.java).apply {
                action = ACTION_START
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Throwable) {}
        }

        fun setOverlayVisible(context: Context, visible: Boolean) {
            val intent = Intent(context, EqualizerService::class.java).apply {
                action = if (visible) ACTION_SHOW_OVERLAY else ACTION_HIDE_OVERLAY
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Throwable) {}
        }

        fun setOverlayStyle(context: Context, style: OverlayStyle) {
            val intent = Intent(context, EqualizerService::class.java).apply {
                action = ACTION_SET_OVERLAY_STYLE
                putExtra(EXTRA_OVERLAY_STYLE, style.name)
            }
            try {
                context.startService(intent)
            } catch (_: Throwable) {}
        }

        fun refreshNotification(context: Context) {
            val intent = Intent(context, EqualizerService::class.java).apply {
                action = ACTION_REFRESH
            }
            try {
                context.startService(intent)
            } catch (_: Throwable) {}
        }

        fun stop(context: Context) {
            val intent = Intent(context, EqualizerService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Throwable) {}
        }
    }

    private lateinit var audioManager: AudioEffectManager
    private lateinit var repository: PresetRepository
    private lateinit var floatingOverlay: FloatingVolumeOverlay
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Dynamic broadcast receiver with RECEIVER_EXPORTED - critical for Spotify, AIMP, Poweramp on Android 8-15
    private val dynamicAudioReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            val action = intent.action ?: return
            val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR)
            val packageName = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: "Unknown"

            if (sessionId == AudioEffect.ERROR || sessionId < 0) return

            when (action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                    audioManager.attachAudioSession(sessionId, packageName)
                    updateNotification()
                }
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                    audioManager.detachAudioSession(sessionId)
                    updateNotification()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = AudioEffectManager.getInstance(applicationContext)
        repository = PresetRepository(applicationContext)
        floatingOverlay = FloatingVolumeOverlay(
            context = applicationContext,
            onGainChanged = { db ->
                audioManager.setMasterGain(db)
            }
        )
        createNotificationChannel()
        hydrateSavedAudioSettingsIfNeeded()

        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            priority = 1000
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(dynamicAudioReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(dynamicAudioReceiver, filter)
            }
        } catch (_: Throwable) {}

        // Automatically sync shade notification, QS Tile, and floating overlay whenever state changes
        serviceScope.launch {
            combine(
                audioManager.enabledFlow,
                audioManager.statusInfo,
                audioManager.attachedApps,
                audioManager.activeEngineLabel,
                audioManager.hasGlobalControl
            ) { _, _, _, _, _ -> Unit }.collect {
                updateNotification()
                EqualizerTileService.requestTileUpdate(applicationContext)
                if (floatingOverlay.isShowing) {
                    floatingOverlay.updateState(audioManager.getMasterGainDb(), audioManager.isEnabled())
                }
            }
        }

        serviceScope.launch {
            audioManager.masterGainFlow.collect { gainDb ->
                if (floatingOverlay.isShowing) {
                    floatingOverlay.updateState(gainDb, audioManager.isEnabled())
                }
            }
        }

        audioManager.rebindAllSessions()
    }

    private fun showOverlayInternal() {
        if (!FloatingVolumeOverlay.canDrawOverlays(this)) {
            audioManager.setOverlayVisibleState(false)
            return
        }
        val style = repository.loadFloatingOverlayStyle()
        floatingOverlay.show(audioManager.getMasterGainDb(), audioManager.isEnabled(), style)
        repository.saveFloatingOverlayEnabled(floatingOverlay.isShowing)
        audioManager.setOverlayVisibleState(floatingOverlay.isShowing)
        updateNotification()
    }

    private fun hideOverlayInternal() {
        floatingOverlay.hide()
        repository.saveFloatingOverlayEnabled(false)
        audioManager.setOverlayVisibleState(false)
        updateNotification()
    }

    private fun hydrateSavedAudioSettingsIfNeeded() {
        val savedEnabled = repository.loadIsEnabled()
        val mode = repository.loadMode()
        val bands = if (mode == EqMode.ULTRA_40_BAND) repository.loadBands40() else repository.loadBands16()
        val presetId = repository.loadActivePresetId()
        val presetName = repository.getAllPresets().find { it.id == presetId }?.name ?: EqPreset.FLAT.name
        val masterGain = repository.loadMasterGain()
        val preamp = repository.loadPreamp()
        val bassBoost = repository.loadBassBoost()
        val virtualizer = repository.loadVirtualizer()
        val phaseShift = repository.loadPhaseShiftDeg()
        val phaseInverted = repository.loadPhaseInverted()
        val modeShort = when (mode) {
            EqMode.SIMPLE_3_BAND -> "3 пол."
            EqMode.PRO_16_BAND -> "16 пол."
            EqMode.ULTRA_40_BAND -> "40 пол."
        }

        audioManager.initSystemVolumeMode(repository.loadSystemVolumeMode())
        audioManager.setEnabled(savedEnabled)
        audioManager.applyBands(bands)
        audioManager.setBassBoost(bassBoost)
        audioManager.setVirtualizer(virtualizer)
        audioManager.setPreamp(preamp)
        audioManager.setMasterGain(masterGain, applyToSystemStream = false)
        audioManager.setPhaseShift(phaseShift)
        audioManager.setPhaseInvert(phaseInverted)
        audioManager.updateShadeStatus(
            presetName = presetName,
            masterGainDb = masterGain,
            preampDb = preamp,
            modeTitle = modeShort,
            bassBoostPercent = bassBoost,
            virtualizerPercent = virtualizer
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START

        when (action) {
            ACTION_STOP -> {
                hideOverlayInternal()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                val newState = !audioManager.isEnabled()
                audioManager.setEnabled(newState)
                repository.saveIsEnabled(newState)
                updateNotification()
                EqualizerTileService.requestTileUpdate(applicationContext)
            }
            ACTION_SHOW_OVERLAY -> {
                ensureForegroundStarted()
                showOverlayInternal()
            }
            ACTION_HIDE_OVERLAY -> {
                hideOverlayInternal()
            }
            ACTION_TOGGLE_OVERLAY -> {
                ensureForegroundStarted()
                if (floatingOverlay.isShowing) {
                    hideOverlayInternal()
                } else {
                    showOverlayInternal()
                }
            }
            ACTION_SET_OVERLAY_STYLE -> {
                val styleName = intent?.getStringExtra(EXTRA_OVERLAY_STYLE)
                val style = styleName?.let {
                    try {
                        OverlayStyle.valueOf(it)
                    } catch (_: Throwable) {
                        null
                    }
                } ?: repository.loadFloatingOverlayStyle()
                repository.saveFloatingOverlayStyle(style)
                floatingOverlay.setStyle(style)
            }
            ACTION_REFRESH -> {
                updateNotification()
                EqualizerTileService.requestTileUpdate(applicationContext)
            }
            ACTION_START -> {
                ensureForegroundStarted()
                audioManager.rebindAllSessions()
                EqualizerTileService.requestTileUpdate(applicationContext)
                if (repository.loadFloatingOverlayEnabled() && FloatingVolumeOverlay.canDrawOverlays(this)) {
                    showOverlayInternal()
                }
            }
        }

        return START_STICKY
    }

    private fun ensureForegroundStarted() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::floatingOverlay.isInitialized && floatingOverlay.isShowing) {
            floatingOverlay.onConfigurationChanged()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::floatingOverlay.isInitialized) {
            floatingOverlay.hide()
        }
        serviceScope.cancel()
        try {
            unregisterReceiver(dynamicAudioReceiver)
        } catch (_: Throwable) {}
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Управление из шторки (EQPineapple)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Отображает статус эквалайзера (ВКЛ/ВЫКЛ) и позволяет управлять им из шторки"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun formatDb(db: Float): String {
        val rounded = (db * 10f).roundToInt() / 10f
        return when {
            rounded > 0f -> "+$rounded дБ"
            rounded == 0f || rounded == -0f -> "0 дБ"
            else -> "$rounded дБ"
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, EqualizerService::class.java).apply {
            action = ACTION_TOGGLE
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            1,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isEnabled = audioManager.isEnabled()
        val status = audioManager.statusInfo.value
        val attached = audioManager.attachedApps.value.filter { it != "Система (Global)" }
        val appsSummary = if (attached.isNotEmpty()) attached.joinToString(", ") else "Весь звук системы"

        val titleText = if (isEnabled) {
            "Эквалайзер: ВКЛЮЧЁН"
        } else {
            "Эквалайзер: ВЫКЛЮЧЕН (Байпас)"
        }

        val compactText = if (isEnabled) {
            "Пресет: ${status.presetName} • ${formatDb(status.masterGainDb)} • ${status.modeTitle}"
        } else {
            "Обработка звука приостановлена • Нажмите «Включить»"
        }

        val engineLabel = audioManager.activeEngineLabel.value
        val hasControl = audioManager.hasGlobalControl.value

        val expandedText = if (isEnabled) {
            buildString {
                append("Статус: Активен (обработка включена)\n")
                append("Пресет: ${status.presetName} (${status.modeTitle})\n")
                append("Усиление: ${formatDb(status.masterGainDb)} | Preamp: ${formatDb(status.preampDb)}\n")
                if (status.bassBoostPercent > 0 || status.virtualizerPercent > 0) {
                    append("Бас: ${status.bassBoostPercent}% | 3D Surround: ${status.virtualizerPercent}%\n")
                }
                if (engineLabel.isNotBlank()) {
                    val controlNote = if (hasControl) "" else " (конфликт приоритета)"
                    append("Движок: $engineLabel$controlNote\n")
                }
                append("Поток: $appsSummary")
            }
        } else {
            buildString {
                append("Статус: Выключен (звук идёт напрямую в обход эквалайзера)\n")
                append("Сохранённый пресет: ${status.presetName} (${status.modeTitle})\n")
                append("Нажмите кнопку «Включить» ниже, чтобы активировать.")
            }
        }

        val overlayIntent = Intent(this, EqualizerService::class.java).apply {
            action = ACTION_TOGGLE_OVERLAY
        }
        val overlayPendingIntent = PendingIntent.getService(
            this,
            2,
            overlayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isOverlayShowing = ::floatingOverlay.isInitialized && floatingOverlay.isShowing
        val overlayActionLabel = if (isOverlayShowing) "Скрыть окно" else "Мини-окно"

        val toggleLabel = if (isEnabled) "Выключить" else "Включить"
        val largeIconBitmap = try {
            BitmapFactory.decodeResource(resources, R.drawable.eq_fruit_icon)
        } catch (_: Throwable) {
            null
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(titleText)
            .setContentText(compactText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
            .setSmallIcon(R.drawable.ic_stat_equalizer)
            .apply {
                if (largeIconBitmap != null) setLargeIcon(largeIconBitmap)
            }
            .setColor(if (isEnabled) 0xFF00E5FF.toInt() else 0xFF64748B.toInt())
            .setContentIntent(openAppPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                R.drawable.ic_stat_equalizer,
                toggleLabel,
                togglePendingIntent
            )
            .apply {
                if (FloatingVolumeOverlay.canDrawOverlays(this@EqualizerService)) {
                    addAction(
                        R.drawable.ic_stat_equalizer,
                        overlayActionLabel,
                        overlayPendingIntent
                    )
                }
            }
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification() {
        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify(NOTIFICATION_ID, buildNotification())
        } catch (_: Throwable) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
