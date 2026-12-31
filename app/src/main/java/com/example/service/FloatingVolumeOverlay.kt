package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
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
import com.example.model.OverlayStyle
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ultra-compact (~132 dp wide) Space Gray draggable floating mini-window over other apps
 * featuring a clean drag header, inline -1 / SeekBar / +1 control with a numeric-only
 * gain pill directly on the slider thumb, and collapse-to-bubble mode.
 * Built with native Views for maximum stability across API 24–36.
 */
class FloatingVolumeOverlay(
    private val context: Context,
    private val onGainChanged: (Float) -> Unit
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
    private var thumbBadge: ThumbBadgeDrawable? = null
    private var gainSeekBar: SeekBar? = null
    private var valueReadout: TextView? = null
    private var minusBtn: TextView? = null
    private var plusBtn: TextView? = null
    private var panelBorderBg: GradientDrawable? = null

    private var isCollapsedToBubble = false
    private var currentStyle: OverlayStyle = OverlayStyle.FULL
    private var currentGainDb = 0f
    private var currentEnabled = true
    private var isUserSeeking = false
    private var lastAppliedAccent: Int? = null

    val isShowing: Boolean
        get() = rootView != null

    fun setStyle(style: OverlayStyle) {
        if (currentStyle == style) return
        currentStyle = style
        if (rootView != null) {
            applyOverlayStyle()
            updateState(currentGainDb, currentEnabled)
            clampToScreenBounds(useTargetSize = true)
        }
    }

    fun show(gainDb: Float, enabled: Boolean, style: OverlayStyle = currentStyle) {
        currentGainDb = gainDb.coerceIn(MIN_DB, MAX_DB)
        currentEnabled = enabled
        currentStyle = style

        if (!canDrawOverlays(context)) return
        if (rootView != null) {
            applyOverlayStyle()
            updateState(currentGainDb, currentEnabled)
            clampToScreenBounds(useTargetSize = true)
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
        applyOverlayStyle()
        applyModeVisibility()

        try {
            windowManager.addView(container, params)
            rootView = container
            layoutParams = params
            clampToScreenBounds(useTargetSize = true)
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
        bubbleLabel = null
        bubbleStrokeBg = null
        statusDotBg = null
        thumbBadge = null
        gainSeekBar = null
        valueReadout = null
        minusBtn = null
        plusBtn = null
        panelBorderBg = null
        lastAppliedAccent = null
    }

    fun updateState(gainDb: Float, enabled: Boolean) {
        currentGainDb = gainDb.coerceIn(MIN_DB, MAX_DB)
        currentEnabled = enabled

        val accent = accentColorFor(currentGainDb, currentEnabled)
        val numText = formatNumberOnly(currentGainDb)

        statusDotBg?.setColor(if (currentEnabled) COLOR_SILVER_LIGHT else COLOR_DISABLED)

        panelBorderBg?.setStroke(
            dp(1f),
            adjustAlpha(COLOR_BORDER_STRONG, if (currentEnabled) 0.85f else 0.45f)
        )

        gainSeekBar?.apply {
            isEnabled = currentEnabled
            if (!isUserSeeking) {
                progress = dbToProgress(currentGainDb)
            }
            if (lastAppliedAccent != accent) {
                applySeekBarColors(this, accent, numText)
                lastAppliedAccent = accent
            } else {
                thumbBadge?.update(numText, accent, currentEnabled)
                invalidate()
            }
        }

        valueReadout?.apply {
            text = if (currentEnabled) numText else "OFF"
            setTextColor(accent)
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
            text = if (currentEnabled) numText else "OFF"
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

    private fun applyOverlayStyle() {
        val showSlider = currentStyle != OverlayStyle.BUTTONS_ONLY
        val showButtons = currentStyle != OverlayStyle.SLIDER_ONLY
        val isButtonsOnly = currentStyle == OverlayStyle.BUTTONS_ONLY

        val targetWidthPx = dp(
            if (isButtonsOnly) PANEL_WIDTH_BUTTONS_DP else PANEL_WIDTH_FULL_DP
        )
        expandedPanel?.let { panel ->
            val lp = panel.layoutParams
            if (lp != null && lp.width != targetWidthPx) {
                lp.width = targetWidthPx
                panel.layoutParams = lp
            }
            panel.requestLayout()
        }

        gainSeekBar?.visibility = if (showSlider) View.VISIBLE else View.GONE
        valueReadout?.visibility = if (isButtonsOnly) View.VISIBLE else View.GONE

        minusBtn?.apply {
            visibility = if (showButtons) View.VISIBLE else View.GONE
            layoutParams = if (isButtonsOnly) {
                LinearLayout.LayoutParams(0, dp(30), 1f).apply { marginEnd = dp(3) }
            } else {
                LinearLayout.LayoutParams(dp(24), dp(28)).apply { marginEnd = dp(2) }
            }
        }
        plusBtn?.apply {
            visibility = if (showButtons) View.VISIBLE else View.GONE
            layoutParams = if (isButtonsOnly) {
                LinearLayout.LayoutParams(0, dp(30), 1f).apply { marginStart = dp(3) }
            } else {
                LinearLayout.LayoutParams(dp(24), dp(28)).apply { marginStart = dp(2) }
            }
        }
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
                text = "0"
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
            layoutParams = LinearLayout.LayoutParams(dp(PANEL_WIDTH_FULL_DP), LinearLayout.LayoutParams.WRAP_CONTENT)
            setPadding(dp(4), dp(5), dp(4), dp(5))
            elevation = dp(8).toFloat()
        }

        // Row 1: Pure compact draggable header: [●] [━━ grip ━━] [—] [×]
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(24)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setPadding(dp(3), 0, 0, dp(3))
        }

        val dotBg = roundedRect(COLOR_SILVER_LIGHT, COLOR_SILVER_LIGHT, 0, dp(3))
        statusDotBg = dotBg
        val dot = View(context).apply {
            background = dotBg
            isClickable = false
            layoutParams = LinearLayout.LayoutParams(dp(6), dp(6)).apply {
                marginEnd = dp(4)
            }
        }

        // Wide draggable grip zone spanning the center of the top row
        val dragZone = FrameLayout(context).apply {
            isClickable = false
            layoutParams = LinearLayout.LayoutParams(0, dp(22), 1f).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
        }
        val dragGrip = View(context).apply {
            background = roundedRect(adjustAlpha(COLOR_TEXT_SECONDARY, 0.45f), 0, 0, dp(2))
            layoutParams = FrameLayout.LayoutParams(dp(24), dp(3)).apply {
                gravity = Gravity.CENTER
            }
        }
        dragZone.addView(dragGrip)

        val minBtn = buildIconTextButton("—", COLOR_TEXT_SECONDARY) {
            isCollapsedToBubble = true
            applyModeVisibility()
            clampToScreenBounds()
        }

        headerRow.addView(dot)
        headerRow.addView(dragZone)
        headerRow.addView(minBtn)

        attachDragListener(headerRow, params, container, onTap = null)

        // Row 2: Ultra-compact single-row control: [-1] [==[ 0 ]==] [+1]
        val sliderRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val mBtn = buildSideStepButton("-1", COLOR_TEXT_PRIMARY, marginEndDp = 2) {
            onGainChanged((currentGainDb - 1f).coerceIn(MIN_DB, MAX_DB))
        }
        val pBtn = buildSideStepButton("+1", COLOR_TEXT_PRIMARY, marginStartDp = 2) {
            onGainChanged((currentGainDb + 1f).coerceIn(MIN_DB, MAX_DB))
        }
        minusBtn = mBtn
        plusBtn = pBtn

        val seekBar = SeekBar(context).apply {
            max = SEEK_MAX
            progress = dbToProgress(currentGainDb)
            minimumHeight = dp(30)
            layoutParams = LinearLayout.LayoutParams(
                0,
                dp(30),
                1f
            )
            setPadding(dp(12), 0, dp(12), 0)
            splitTrack = false
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val db = progressToDb(progress)
                    currentGainDb = db
                    val numText = formatNumberOnly(db)
                    val accent = accentColorFor(db, currentEnabled)
                    thumbBadge?.update(numText, accent, currentEnabled)
                    sb?.invalidate()
                    valueReadout?.text = if (currentEnabled) numText else "OFF"
                    bubbleLabel?.text = if (currentEnabled) numText else "OFF"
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

        val readout = TextView(context).apply {
            text = formatNumberOnly(currentGainDb)
            setTextColor(accentColorFor(currentGainDb, currentEnabled))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            minWidth = dp(28)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(30)
            ).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
        }
        valueReadout = readout

        sliderRow.addView(mBtn)
        sliderRow.addView(seekBar)
        sliderRow.addView(readout)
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedRect(COLOR_SURFACE_VARIANT, COLOR_BORDER, dp(1), dp(5))
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            background = roundedRect(COLOR_SURFACE_VARIANT, COLOR_BORDER, dp(1), dp(7))
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(28)).apply {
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

    private fun clampToScreenBounds(useTargetSize: Boolean = false) {
        val params = layoutParams ?: return
        val view = rootView ?: return
        clampParams(params, view, useTargetSize)
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Throwable) {}
    }

    private fun clampParams(params: WindowManager.LayoutParams, view: View, useTargetSize: Boolean = false) {
        val metrics = context.resources.displayMetrics
        val panelWidthDp = if (currentStyle == OverlayStyle.BUTTONS_ONLY) {
            PANEL_WIDTH_BUTTONS_DP
        } else {
            PANEL_WIDTH_FULL_DP
        }
        val targetWidth = if (isCollapsedToBubble) dp(BUBBLE_SIZE_DP) else dp(panelWidthDp)
        val viewWidth = if (!useTargetSize && view.width > 0) view.width else targetWidth
        val viewHeight = if (!useTargetSize && view.height > 0) view.height else if (isCollapsedToBubble) dp(BUBBLE_SIZE_DP) else dp(68)
        val maxX = (metrics.widthPixels - viewWidth).coerceAtLeast(0)
        val maxY = (metrics.heightPixels - viewHeight - dp(24)).coerceAtLeast(0)
        params.x = params.x.coerceIn(0, maxX)
        params.y = params.y.coerceIn(dp(24), maxY)
    }

    private fun applySeekBarColors(seekBar: SeekBar, accent: Int, labelText: String) {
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            layer.setLayerHeight(0, dp(6))
            layer.setLayerHeight(1, dp(6))
            layer.setLayerGravity(0, Gravity.CENTER_VERTICAL)
            layer.setLayerGravity(1, Gravity.CENTER_VERTICAL)
        }
        seekBar.progressDrawable = layer

        val thumb = thumbBadge ?: ThumbBadgeDrawable(
            widthPx = dp(24),
            heightPx = dp(18),
            cornerRadiusPx = dp(6f),
            strokeWidthPx = dp(1f),
            textSizePx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP,
                9.5f,
                context.resources.displayMetrics
            )
        ).also { thumbBadge = it }
        thumb.update(labelText, accent, currentEnabled)
        seekBar.thumb = thumb
        seekBar.thumbOffset = dp(12)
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

    private fun formatNumberOnly(db: Float): String {
        val rounded = db.roundToInt()
        return when {
            rounded > 0 -> "+$rounded"
            rounded == 0 -> "0"
            else -> "$rounded"
        }
    }

    /**
     * Sleek Space Gray rounded-pill SeekBar thumb that renders the numeric gain value
     * directly on the slider track without allocating new drawables on each drag frame.
     */
    private class ThumbBadgeDrawable(
        private val widthPx: Int,
        private val heightPx: Int,
        private val cornerRadiusPx: Int,
        private val strokeWidthPx: Int,
        textSizePx: Float
    ) : Drawable() {
        private var label: String = "0"
        private var fillColor: Int = COLOR_SURFACE_VARIANT
        private var strokeColor: Int = COLOR_BORDER_STRONG
        private var textColor: Int = COLOR_TEXT_PRIMARY
        private val rect = RectF()

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeWidthPx.toFloat()
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            textSize = textSizePx
        }

        fun update(newLabel: String, accentColor: Int, enabled: Boolean) {
            label = newLabel
            fillColor = if (enabled) COLOR_SURFACE_VARIANT else COLOR_SURFACE
            strokeColor = if (enabled) accentColor else COLOR_DISABLED
            textColor = if (enabled) accentColor else COLOR_DISABLED
            invalidateSelf()
        }

        override fun getIntrinsicWidth(): Int = widthPx
        override fun getIntrinsicHeight(): Int = heightPx

        override fun draw(canvas: Canvas) {
            val b = bounds
            val cx = b.exactCenterX()
            val cy = b.exactCenterY()
            val halfW = widthPx / 2f
            val halfH = heightPx / 2f
            val inset = strokeWidthPx / 2f
            rect.set(cx - halfW + inset, cy - halfH + inset, cx + halfW - inset, cy + halfH - inset)

            fillPaint.color = fillColor
            canvas.drawRoundRect(rect, cornerRadiusPx.toFloat(), cornerRadiusPx.toFloat(), fillPaint)

            strokePaint.color = strokeColor
            canvas.drawRoundRect(rect, cornerRadiusPx.toFloat(), cornerRadiusPx.toFloat(), strokePaint)

            textPaint.color = textColor
            val fm = textPaint.fontMetrics
            val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(label, rect.centerX(), baseline, textPaint)
        }

        override fun setAlpha(alpha: Int) {
            fillPaint.alpha = alpha
            strokePaint.alpha = alpha
            textPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            fillPaint.colorFilter = colorFilter
            strokePaint.colorFilter = colorFilter
            textPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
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
        private const val PANEL_WIDTH_FULL_DP = 132
        private const val PANEL_WIDTH_BUTTONS_DP = 112
        private const val BUBBLE_SIZE_DP = 46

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
