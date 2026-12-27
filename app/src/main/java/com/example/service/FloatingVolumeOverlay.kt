package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.example.MainActivity
import com.example.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Draggable system-wide floating mini-window over other apps (TikTok, YouTube, Spotify, games)
 * for quick master gain (-24..+20 dB) adjustment and EQ ON/OFF toggling.
 * Built with lightweight native Android Views to stay rock-solid across API 24–36 and OEM ROMs.
 */
class FloatingVolumeOverlay(
    private val context: Context,
    private val onGainChanged: (Float) -> Unit,
    private val onToggleEnabled: () -> Unit,
    private val onCloseRequested: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val prefs = context.getSharedPreferences("pro_eq_prefs", Context.MODE_PRIVATE)

    private var rootView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var expandedPanel: LinearLayout? = null
    private var bubbleView: LinearLayout? = null
    private var bubbleLabel: TextView? = null
    private var bubbleStrokeBg: GradientDrawable? = null

    private var statusDotBg: GradientDrawable? = null
    private var powerPill: TextView? = null
    private var gainBadge: TextView? = null
    private var gainSeekBar: SeekBar? = null
    private var minusBtn: TextView? = null
    private var zeroBtn: TextView? = null
    private var plusBtn: TextView? = null
    private var panelBorderBg: GradientDrawable? = null

    private var isCollapsedToBubble = false
    private var currentGainDb = 0f
    private var currentEnabled = true
    private var isUserSeeking = false
    private var lastAppliedAccent: Int? = null

    val isShowing: Boolean
        get() = rootView != null

    fun show(gainDb: Float, enabled: Boolean) {
        currentGainDb = gainDb.coerceIn(MIN_DB, MAX_DB)
        currentEnabled = enabled

        if (!canDrawOverlays(context)) return
        if (rootView != null) {
            updateState(currentGainDb, currentEnabled)
            return
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt(KEY_OVERLAY_X, dp(16))
            y = prefs.getInt(KEY_OVERLAY_Y, dp(160))
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val bubble = buildBubbleView(params, container)
        val panel = buildExpandedPanel(params, container)

        bubbleView = bubble
        expandedPanel = panel
        container.addView(bubble)
        container.addView(panel)

        isCollapsedToBubble = prefs.getBoolean(KEY_OVERLAY_COLLAPSED, false)
        applyModeVisibility()

        try {
            windowManager.addView(container, params)
            rootView = container
            layoutParams = params
            clampToScreenBounds()
            updateState(currentGainDb, currentEnabled)
        } catch (_: Throwable) {
            rootView = null
            layoutParams = null
        }
    }

    fun hide() {
        val view = rootView ?: return
        try {
            windowManager.removeView(view)
        } catch (_: Throwable) {}
        rootView = null
        layoutParams = null
        expandedPanel = null
        bubbleView = null
    }

    fun updateState(gainDb: Float, enabled: Boolean) {
        currentGainDb = gainDb.coerceIn(MIN_DB, MAX_DB)
        currentEnabled = enabled

        val accent = accentColorFor(currentGainDb, currentEnabled)
        val formatted = formatDb(currentGainDb)

        statusDotBg?.setColor(if (currentEnabled) COLOR_GREEN else COLOR_DISABLED)

        powerPill?.apply {
            text = if (currentEnabled) "ВКЛ" else "ВЫКЛ"
            setTextColor(if (currentEnabled) COLOR_GREEN else COLOR_TEXT_SECONDARY)
            background = roundedRect(
                fillColor = if (currentEnabled) adjustAlpha(COLOR_GREEN, 0.18f) else COLOR_SURFACE_VARIANT,
                strokeColor = if (currentEnabled) COLOR_GREEN else COLOR_BORDER,
                strokeWidthPx = dp(1),
                radiusPx = dp(8)
            )
        }

        panelBorderBg?.setStroke(dp(1.2f), adjustAlpha(accent, if (currentEnabled) 0.72f else 0.45f))

        gainBadge?.apply {
            text = formatted
            setTextColor(accent)
            background = roundedRect(
                fillColor = adjustAlpha(accent, if (currentEnabled) 0.16f else 0.08f),
                strokeColor = adjustAlpha(accent, if (currentEnabled) 0.7f else 0.3f),
                strokeWidthPx = dp(1),
                radiusPx = dp(6)
            )
        }

        gainSeekBar?.apply {
            isEnabled = currentEnabled
            if (!isUserSeeking) {
                progress = dbToProgress(currentGainDb)
            }
            if (lastAppliedAccent != accent) {
                applySeekBarColors(this, accent)
                lastAppliedAccent = accent
            }
        }

        listOf(minusBtn to COLOR_CYAN, zeroBtn to COLOR_TEXT_PRIMARY, plusBtn to COLOR_AMBER).forEach { (btn, color) ->
            btn?.apply {
                isEnabled = currentEnabled
                setTextColor(if (currentEnabled) color else COLOR_DISABLED)
                alpha = if (currentEnabled) 1f else 0.55f
            }
        }

        bubbleStrokeBg?.setStroke(dp(1.8f), accent)
        bubbleLabel?.apply {
            text = if (currentEnabled) formatDbShort(currentGainDb) else "OFF"
            setTextColor(accent)
        }
    }

    fun onConfigurationChanged() {
        clampToScreenBounds()
    }

    private fun applyModeVisibility() {
        bubbleView?.visibility = if (isCollapsedToBubble) View.VISIBLE else View.GONE
        expandedPanel?.visibility = if (isCollapsedToBubble) View.GONE else View.VISIBLE
        prefs.edit().putBoolean(KEY_OVERLAY_COLLAPSED, isCollapsedToBubble).apply()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildBubbleView(
        params: WindowManager.LayoutParams,
        container: LinearLayout
    ): LinearLayout {
        val bg = roundedRect(
            fillColor = adjustAlpha(COLOR_SURFACE, 0.96f),
            strokeColor = COLOR_CYAN,
            strokeWidthPx = dp(1.8f),
            radiusPx = dp(28)
        )
        bubbleStrokeBg = bg

        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = bg
            val size = dp(56)
            layoutParams = LinearLayout.LayoutParams(size, size)
            elevation = dp(10).toFloat()

            val icon = ImageView(context).apply {
                setImageResource(R.drawable.eq_fruit_icon)
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
            }
            val label = TextView(context).apply {
                text = "0dB"
                setTextColor(COLOR_CYAN)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            bubbleLabel = label
            addView(icon)
            addView(label)

            attachDragListener(
                view = this,
                params = params,
                container = container,
                onTap = {
                    isCollapsedToBubble = false
                    applyModeVisibility()
                    clampToScreenBounds()
                }
            )
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildExpandedPanel(
        params: WindowManager.LayoutParams,
        container: LinearLayout
    ): LinearLayout {
        val bg = roundedRect(
            fillColor = adjustAlpha(COLOR_SURFACE, 0.95f),
            strokeColor = adjustAlpha(COLOR_CYAN, 0.7f),
            strokeWidthPx = dp(1.2f),
            radiusPx = dp(16)
        )
        panelBorderBg = bg

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            layoutParams = LinearLayout.LayoutParams(dp(256), LinearLayout.LayoutParams.WRAP_CONTENT)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            elevation = dp(12).toFloat()
        }

        // Row 1: Draggable header (status dot + title + ON/OFF + collapse-to-bubble + close)
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val dotBg = roundedRect(COLOR_GREEN, COLOR_GREEN, 0, dp(4))
        statusDotBg = dotBg
        val dot = View(context).apply {
            background = dotBg
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(6)
            }
        }

        val title = TextView(context).apply {
            text = "EQPineapple"
            setTextColor(COLOR_TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val pPill = TextView(context).apply {
            text = "ВКЛ"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { onToggleEnabled() }
        }
        powerPill = pPill

        val minBtn = buildIconTextButton("—", COLOR_TEXT_SECONDARY) {
            isCollapsedToBubble = true
            applyModeVisibility()
            clampToScreenBounds()
        }
        val closeBtn = buildIconTextButton("×", COLOR_TEXT_SECONDARY, marginStartDp = 4) {
            onCloseRequested()
        }

        headerRow.addView(dot)
        headerRow.addView(title)
        headerRow.addView(pPill)
        headerRow.addView(minBtn)
        headerRow.addView(closeBtn)

        // Allow dragging the mini-window by its header
        attachDragListener(headerRow, params, container, onTap = null)

        // Row 2: Caption + live dB reset badge
        val gainHeaderRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }

        val gainCaption = TextView(context).apply {
            text = "Общая громкость"
            setTextColor(COLOR_TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val badge = TextView(context).apply {
            text = "0 dB"
            setTextColor(COLOR_CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(dp(8), dp(2), dp(8), dp(2))
            setOnClickListener {
                if (currentEnabled) {
                    onGainChanged(0f)
                }
            }
        }
        gainBadge = badge
        gainHeaderRow.addView(gainCaption)
        gainHeaderRow.addView(badge)

        // Row 3: Smooth SeekBar (-24.0..+20.0 dB)
        val seekBar = SeekBar(context).apply {
            max = SEEK_MAX
            progress = dbToProgress(currentGainDb)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(6)
            }
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val db = progressToDb(progress)
                    currentGainDb = db
                    gainBadge?.text = formatDb(db)
                    bubbleLabel?.text = if (currentEnabled) formatDbShort(db) else "OFF"
                    onGainChanged(db)
                }

                override fun onStartTrackingTouch(sb: SeekBar?) {
                    isUserSeeking = true
                }

                override fun onStopTrackingTouch(sb: SeekBar?) {
                    isUserSeeking = false
                }
            })
        }
        gainSeekBar = seekBar

        // Row 4: [-1] [0 dB] [+1] [Открыть]
        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val mBtn = buildStepButton("-1", COLOR_CYAN) {
            onGainChanged((currentGainDb - 1f).coerceIn(MIN_DB, MAX_DB))
        }
        val zBtn = buildStepButton("0 dB", COLOR_TEXT_PRIMARY) {
            onGainChanged(0f)
        }
        val pBtn = buildStepButton("+1", COLOR_AMBER) {
            onGainChanged((currentGainDb + 1f).coerceIn(MIN_DB, MAX_DB))
        }
        val openBtn = buildStepButton("Открыть", COLOR_CYAN, weight = 1.3f, marginEndDp = 0) {
            try {
                val launch = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                context.startActivity(launch)
            } catch (_: Throwable) {}
        }
        minusBtn = mBtn
        zeroBtn = zBtn
        plusBtn = pBtn

        actionsRow.addView(mBtn)
        actionsRow.addView(zBtn)
        actionsRow.addView(pBtn)
        actionsRow.addView(openBtn)

        panel.addView(headerRow)
        panel.addView(gainHeaderRow)
        panel.addView(seekBar)
        panel.addView(actionsRow)
        return panel
    }

    private fun buildIconTextButton(
        symbol: String,
        textColor: Int,
        marginStartDp: Int = 0,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = symbol
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedRect(COLOR_SURFACE_VARIANT, COLOR_BORDER, dp(1), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply {
                marginStart = dp(marginStartDp)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun buildStepButton(
        label: String,
        textColor: Int,
        weight: Float = 1f,
        marginEndDp: Int = 5,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            background = roundedRect(COLOR_SURFACE_VARIANT, COLOR_BORDER, dp(1), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, dp(32), weight).apply {
                marginEnd = dp(marginEndDp)
            }
            setOnClickListener { onClick() }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragListener(
        view: View,
        params: WindowManager.LayoutParams,
        container: LinearLayout,
        onTap: (() -> Unit)?
    ) {
        var startX = 0
        var startY = 0
        var touchStartX = 0f
        var touchStartY = 0f
        var moved = false
        val slop = dp(8)

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchStartX).roundToInt()
                    val dy = (event.rawY - touchStartY).roundToInt()
                    if (abs(dx) > slop || abs(dy) > slop) {
                        moved = true
                    }
                    if (moved) {
                        params.x = startX + dx
                        params.y = startY + dy
                        clampParams(params, container)
                        try {
                            windowManager.updateViewLayout(container, params)
                        } catch (_: Throwable) {}
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved && onTap != null) {
                        onTap()
                    } else if (moved) {
                        prefs.edit()
                            .putInt(KEY_OVERLAY_X, params.x)
                            .putInt(KEY_OVERLAY_Y, params.y)
                            .apply()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun clampToScreenBounds() {
        val params = layoutParams ?: return
        val view = rootView ?: return
        clampParams(params, view)
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Throwable) {}
    }

    private fun clampParams(params: WindowManager.LayoutParams, view: View) {
        val metrics = context.resources.displayMetrics
        val viewWidth = if (view.width > 0) view.width else if (isCollapsedToBubble) dp(56) else dp(256)
        val viewHeight = if (view.height > 0) view.height else if (isCollapsedToBubble) dp(56) else dp(140)
        val maxX = (metrics.widthPixels - viewWidth).coerceAtLeast(0)
        val maxY = (metrics.heightPixels - viewHeight - dp(24)).coerceAtLeast(0)
        params.x = params.x.coerceIn(0, maxX)
        params.y = params.y.coerceIn(dp(24), maxY)
    }

    private fun applySeekBarColors(seekBar: SeekBar, accent: Int) {
        val trackBg = roundedRect(COLOR_SURFACE_VARIANT, 0, 0, dp(3))
        val trackFill = ClipDrawable(
            roundedRect(accent, 0, 0, dp(3)),
            Gravity.START,
            ClipDrawable.HORIZONTAL
        )
        val layer = LayerDrawable(arrayOf(trackBg, trackFill)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
        seekBar.progressDrawable = layer

        val thumb = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setSize(dp(16), dp(16))
            setColor(accent)
            setStroke(dp(1.5f), COLOR_BACKGROUND)
        }
        seekBar.thumb = thumb
    }

    private fun roundedRect(fillColor: Int, strokeColor: Int, strokeWidthPx: Int, radiusPx: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(fillColor)
            if (strokeWidthPx > 0) {
                setStroke(strokeWidthPx, strokeColor)
            }
        }
    }

    private fun accentColorFor(gainDb: Float, enabled: Boolean): Int = when {
        !enabled -> COLOR_DISABLED
        gainDb > 6f -> COLOR_RED
        gainDb > 0f -> COLOR_AMBER
        else -> COLOR_CYAN
    }

    private fun dbToProgress(db: Float): Int {
        return ((db.coerceIn(MIN_DB, MAX_DB) - MIN_DB) * 10f).roundToInt().coerceIn(0, SEEK_MAX)
    }

    private fun progressToDb(progress: Int): Float {
        val raw = MIN_DB + (progress / 10f)
        return ((raw * 10f).roundToInt() / 10f).coerceIn(MIN_DB, MAX_DB)
    }

    private fun formatDb(db: Float): String {
        val rounded = (db * 10f).roundToInt() / 10f
        return when {
            rounded > 0f -> "+$rounded dB"
            rounded == 0f || rounded == -0f -> "0 dB"
            else -> "$rounded dB"
        }
    }

    private fun formatDbShort(db: Float): String {
        val rounded = db.roundToInt()
        return when {
            rounded > 0 -> "+$rounded"
            rounded == 0 -> "0dB"
            else -> "$rounded"
        }
    }

    private fun adjustAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).roundToInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        context.resources.displayMetrics
    ).roundToInt()

    private fun dp(value: Float): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value,
        context.resources.displayMetrics
    ).roundToInt()

    companion object {
        private const val MIN_DB = -24f
        private const val MAX_DB = 20f
        private const val SEEK_MAX = 440 // 0.1 dB precision across 44 dB range

        private const val KEY_OVERLAY_X = "floating_overlay_x"
        private const val KEY_OVERLAY_Y = "floating_overlay_y"
        private const val KEY_OVERLAY_COLLAPSED = "floating_overlay_collapsed"

        private const val COLOR_BACKGROUND = 0xFF0A0F15.toInt()
        private const val COLOR_SURFACE = 0xFF111824.toInt()
        private const val COLOR_SURFACE_VARIANT = 0xFF1A2332.toInt()
        private const val COLOR_BORDER = 0xFF283548.toInt()
        private const val COLOR_CYAN = 0xFF00E5FF.toInt()
        private const val COLOR_GREEN = 0xFF22C55E.toInt()
        private const val COLOR_AMBER = 0xFFFFB300.toInt()
        private const val COLOR_RED = 0xFFFF5252.toInt()
        private const val COLOR_TEXT_PRIMARY = 0xFFF1F5F9.toInt()
        private const val COLOR_TEXT_SECONDARY = 0xFF94A3B8.toInt()
        private const val COLOR_DISABLED = 0xFF475569.toInt()

        fun canDrawOverlays(context: Context): Boolean {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
        }
    }
}
