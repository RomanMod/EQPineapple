package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.example.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ultra-compact draggable floating mini-window over other apps (TikTok, YouTube, Spotify, games)
 * featuring a large draggable header with dB readout (non-clickable to prevent accidental jumps),
 * inline -1 / SeekBar / +1 volume control, and collapse-to-bubble mode.
 * Built with native Views for maximum stability across API 24–36.
 */
class FloatingVolumeOverlay(
    private val context: Context,
    private val onGainChanged: (Float) -> Unit,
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
    private var gainBadge: TextView? = null
    private var gainSeekBar: SeekBar? = null
    private var minusBtn: TextView? = null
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
            x = prefs.getInt(KEY_OVERLAY_X, dp(12))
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
        lastAppliedAccent = null
    }

    fun updateState(gainDb: Float, enabled: Boolean) {
        currentGainDb = gainDb.coerceIn(MIN_DB, MAX_DB)
        currentEnabled = enabled

        val accent = accentColorFor(currentGainDb, currentEnabled)
        val formatted = formatDb(currentGainDb)

        statusDotBg?.setColor(if (currentEnabled) COLOR_SILVER_LIGHT else COLOR_DISABLED)

        panelBorderBg?.setStroke(
            dp(1f),
            adjustAlpha(COLOR_BORDER_STRONG, if (currentEnabled) 0.85f else 0.45f)
        )

        gainBadge?.apply {
            text = formatted
            setTextColor(accent)
            background = roundedRect(
                fillColor = adjustAlpha(COLOR_SURFACE_VARIANT, if (currentEnabled) 0.9f else 0.55f),
                strokeColor = adjustAlpha(COLOR_BORDER_STRONG, if (currentEnabled) 0.7f else 0.35f),
                strokeWidthPx = dp(0.8f),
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

        listOf(minusBtn, plusBtn).forEach { btn ->
            btn?.apply {
                isEnabled = currentEnabled
                setTextColor(if (currentEnabled) COLOR_TEXT_PRIMARY else COLOR_DISABLED)
                alpha = if (currentEnabled) 0.95f else 0.45f
            }
        }

        bubbleStrokeBg?.setStroke(
            dp(1.2f),
            adjustAlpha(COLOR_BORDER_STRONG, if (currentEnabled) 0.85f else 0.45f)
        )
        bubbleLabel?.apply {
            text = if (currentEnabled) formatDbShort(currentGainDb) else "OFF"
            setTextColor(if (currentEnabled) COLOR_TEXT_PRIMARY else COLOR_DISABLED)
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
            fillColor = adjustAlpha(COLOR_SURFACE, 0.86f),
            strokeColor = adjustAlpha(COLOR_BORDER_STRONG, 0.85f),
            strokeWidthPx = dp(1.2f),
            radiusPx = dp(24)
        )
        bubbleStrokeBg = bg

        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = bg
            val size = dp(BUBBLE_SIZE_DP)
            layoutParams = LinearLayout.LayoutParams(size, size)
            elevation = dp(6).toFloat()

            val icon = ImageView(context).apply {
                setImageResource(R.drawable.eq_fruit_icon)
                scaleType = ImageView.ScaleType.CENTER_CROP
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                alpha = 0.78f
                layoutParams = LinearLayout.LayoutParams(dp(19), dp(19))
            }
            val label = TextView(context).apply {
                text = "0dB"
                setTextColor(COLOR_TEXT_PRIMARY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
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
            fillColor = adjustAlpha(COLOR_SURFACE, 0.90f),
            strokeColor = adjustAlpha(COLOR_BORDER_STRONG, 0.85f),
            strokeWidthPx = dp(1f),
            radiusPx = dp(14)
        )
        panelBorderBg = bg

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            layoutParams = LinearLayout.LayoutParams(dp(PANEL_WIDTH_DP), LinearLayout.LayoutParams.WRAP_CONTENT)
            setPadding(dp(7), dp(6), dp(7), dp(6))
            elevation = dp(12).toFloat()
        }

        // Row 1: Generous draggable header (no tap-to-reset on dB badge to avoid sudden volume jumps)
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(28)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setPadding(dp(2), 0, 0, dp(4))
        }

        val dotBg = roundedRect(COLOR_SILVER_LIGHT, COLOR_SILVER_LIGHT, 0, dp(4))
        statusDotBg = dotBg
        val dot = View(context).apply {
            background = dotBg
            isClickable = false
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                marginEnd = dp(6)
            }
        }

        val badge = TextView(context).apply {
            text = "0 dB"
            setTextColor(COLOR_TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            isClickable = false
            setPadding(dp(7), dp(2), dp(7), dp(2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        gainBadge = badge

        // Wide draggable grip zone between the dB readout and window buttons
        val dragZone = FrameLayout(context).apply {
            isClickable = false
            layoutParams = LinearLayout.LayoutParams(0, dp(26), 1f).apply {
                marginStart = dp(6)
                marginEnd = dp(6)
            }
        }
        val dragGrip = View(context).apply {
            background = roundedRect(adjustAlpha(COLOR_TEXT_SECONDARY, 0.45f), 0, 0, dp(2))
            layoutParams = FrameLayout.LayoutParams(dp(28), dp(3)).apply {
                gravity = Gravity.CENTER
            }
        }
        dragZone.addView(dragGrip)

        val minBtn = buildIconTextButton("—", COLOR_TEXT_SECONDARY) {
            isCollapsedToBubble = true
            applyModeVisibility()
            clampToScreenBounds()
        }
        val closeBtn = buildIconTextButton("×", COLOR_TEXT_SECONDARY, marginStartDp = 5) {
            onCloseRequested()
        }

        headerRow.addView(dot)
        headerRow.addView(badge)
        headerRow.addView(dragZone)
        headerRow.addView(minBtn)
        headerRow.addView(closeBtn)

        attachDragListener(headerRow, params, container, onTap = null)

        // Row 2: Single-row compact volume control: [-1] [==== SeekBar ====] [+1]
        val sliderRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val mBtn = buildSideStepButton("-1", COLOR_TEXT_PRIMARY, marginEndDp = 3) {
            onGainChanged((currentGainDb - 1f).coerceIn(MIN_DB, MAX_DB))
        }
        val pBtn = buildSideStepButton("+1", COLOR_TEXT_PRIMARY, marginStartDp = 3) {
            onGainChanged((currentGainDb + 1f).coerceIn(MIN_DB, MAX_DB))
        }
        minusBtn = mBtn
        plusBtn = pBtn

        val seekBar = SeekBar(context).apply {
            max = SEEK_MAX
            progress = dbToProgress(currentGainDb)
            minimumHeight = dp(38)
            layoutParams = LinearLayout.LayoutParams(
                0,
                dp(38),
                1f
            )
            setPadding(dp(11), dp(8), dp(11), dp(8))
            splitTrack = false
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

        sliderRow.addView(mBtn)
        sliderRow.addView(seekBar)
        sliderRow.addView(pBtn)

        panel.addView(headerRow)
        panel.addView(sliderRow)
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedRect(COLOR_SURFACE_VARIANT, COLOR_BORDER, dp(1), dp(6))
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                marginStart = dp(marginStartDp)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun buildSideStepButton(
        label: String,
        textColor: Int,
        marginStartDp: Int = 0,
        marginEndDp: Int = 0,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            background = roundedRect(COLOR_SURFACE_VARIANT, COLOR_BORDER, dp(1), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                marginStart = dp(marginStartDp)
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
        val viewWidth = if (view.width > 0) view.width else if (isCollapsedToBubble) dp(BUBBLE_SIZE_DP) else dp(PANEL_WIDTH_DP)
        val viewHeight = if (view.height > 0) view.height else if (isCollapsedToBubble) dp(BUBBLE_SIZE_DP) else dp(84)
        val maxX = (metrics.widthPixels - viewWidth).coerceAtLeast(0)
        val maxY = (metrics.heightPixels - viewHeight - dp(24)).coerceAtLeast(0)
        params.x = params.x.coerceIn(0, maxX)
        params.y = params.y.coerceIn(dp(24), maxY)
    }

    private fun applySeekBarColors(seekBar: SeekBar, accent: Int) {
        val trackBg = roundedRect(COLOR_SURFACE_VARIANT, 0, 0, dp(4))
        val trackFill = ClipDrawable(
            roundedRect(accent, 0, 0, dp(4)),
            Gravity.START,
            ClipDrawable.HORIZONTAL
        )
        val layer = LayerDrawable(arrayOf(trackBg, trackFill)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
        // Explicitly thicken track height across all Android versions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            layer.setLayerHeight(0, dp(8))
            layer.setLayerHeight(1, dp(8))
            layer.setLayerGravity(0, Gravity.CENTER_VERTICAL)
            layer.setLayerGravity(1, Gravity.CENTER_VERTICAL)
        }
        seekBar.progressDrawable = layer

        val thumb = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setSize(dp(22), dp(22))
            setColor(accent)
            setStroke(dp(2f), COLOR_BACKGROUND)
        }
        seekBar.thumb = thumb
        seekBar.thumbOffset = dp(11)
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
        gainDb > 0f -> COLOR_PURE_WHITE
        else -> COLOR_SILVER_LIGHT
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
        private const val PANEL_WIDTH_DP = 250
        private const val BUBBLE_SIZE_DP = 48

        private const val KEY_OVERLAY_X = "floating_overlay_x"
        private const val KEY_OVERLAY_Y = "floating_overlay_y"
        private const val KEY_OVERLAY_COLLAPSED = "floating_overlay_collapsed"

        // Stealthy Space Gray / Matte Black / Soft White palette
        private const val COLOR_BACKGROUND = 0xFF141416.toInt()
        private const val COLOR_SURFACE = 0xFF1C1C1E.toInt()
        private const val COLOR_SURFACE_VARIANT = 0xFF2C2C2E.toInt()
        private const val COLOR_BORDER = 0xFF3A3A3C.toInt()
        private const val COLOR_BORDER_STRONG = 0xFF545458.toInt()
        private const val COLOR_PURE_WHITE = 0xFFF2F2F7.toInt()
        private const val COLOR_SILVER_LIGHT = 0xFFD1D1D6.toInt()
        private const val COLOR_TEXT_PRIMARY = 0xFFE5E5EA.toInt()
        private const val COLOR_TEXT_SECONDARY = 0xFFA1A1A6.toInt()
        private const val COLOR_DISABLED = 0xFF636366.toInt()

        fun canDrawOverlays(context: Context): Boolean {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
        }
    }
}
