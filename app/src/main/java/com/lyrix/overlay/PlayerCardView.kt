package com.lyrix.overlay

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import java.util.Locale

/** Полоса перемотки с таймингом. */
class SeekView(ctx: Context) : View(ctx) {
    private val d = resources.displayMetrics.density
    var accent = Color.WHITE
    var onSeek: ((Float) -> Unit)? = null
    private var posMs = 0L
    private var durMs = 0L
    private var dragging = false
    private var dragFrac = 0f
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF8A93A6.toInt()
        textSize = 10 * d
    }

    fun setState(pos: Long, dur: Long) {
        if (dragging) return
        posMs = pos
        durMs = dur
        invalidate()
    }

    private fun fmt(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val padX = 6 * d
        val barY = 10 * d
        val frac = if (dragging) dragFrac else if (durMs > 0) (posMs.toFloat() / durMs).coerceIn(0f, 1f) else 0f
        val x = padX + (w - 2 * padX) * frac
        fill.color = 0x33FFFFFF
        c.drawRoundRect(RectF(padX, barY - 2 * d, w - padX, barY + 2 * d), 2 * d, 2 * d, fill)
        fill.color = accent
        c.drawRoundRect(RectF(padX, barY - 2 * d, x, barY + 2 * d), 2 * d, 2 * d, fill)
        c.drawCircle(x, barY, (if (dragging) 7 else 5) * d, fill)
        val shown = if (dragging) (dragFrac * durMs).toLong() else posMs
        val y = height - 3 * d
        txt.textAlign = Paint.Align.LEFT
        c.drawText(fmt(shown), padX, y, txt)
        txt.textAlign = Paint.Align.RIGHT
        c.drawText(fmt(durMs), w - padX, y, txt)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (durMs <= 0) return true
        val padX = 6 * d
        val f = ((e.x - padX) / (width - 2 * padX)).coerceIn(0f, 1f)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                dragging = true
                dragFrac = f
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                dragFrac = f
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                dragging = false
                posMs = (f * durMs).toLong()
                onSeek?.invoke(f)
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                invalidate()
            }
        }
        return true
    }
}

/**
 * Плеер поверх экрана: обложка, название, перемотка, назад / пауза / вперёд.
 * Это не кнопка меню — просто мини-плеер. Двигается за обложку и название. «⋯» открывает меню.
 */
class PlayerCardView(ctx: Context) : LinearLayout(ctx) {

    private val d = resources.displayMetrics.density
    private var s = 1f
    private fun px(v: Float) = (v * d * s).toInt()

    private val cover = ImageView(ctx)
    private val title = TextView(ctx)
    private val artist = TextView(ctx)
    private val gear = TextView(ctx)
    private val seek = SeekView(ctx)
    private val prev = iconBtn(R.drawable.ic_prev)
    private val play = iconBtn(R.drawable.ic_play)
    private val next = iconBtn(R.drawable.ic_next)
    private val playBg = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.WHITE)
    }
    private val bg = GradientDrawable()
    private val top = LinearLayout(ctx)
    private val info = LinearLayout(ctx)
    private val controls = LinearLayout(ctx)

    var wm: WindowManager? = null
    var lp: WindowManager.LayoutParams? = null
    var onMoved: ((Int, Int) -> Unit)? = null
    var onMenu: (() -> Unit)? = null

    private var shownKey: String? = "__none__"
    private var shownArt: Bitmap? = null
    private var wasPlaying: Boolean? = null
    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            val st = NowPlaying.state.value
            seek.setState(st.position(), st.track?.durationMs ?: 0L)
            handler.postDelayed(this, 250)
        }
    }

    private fun iconBtn(res: Int) = ImageButton(context).apply {
        setImageResource(res)
        setColorFilter(Color.WHITE)
        scaleType = ImageView.ScaleType.CENTER
        background = RippleDrawable(
            ColorStateList.valueOf(0x55FFFFFF), null,
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
        )
    }

    init {
        orientation = VERTICAL
        background = bg
        cover.scaleType = ImageView.ScaleType.CENTER_CROP
        cover.setBackgroundColor(0xFF1E2532.toInt())
        cover.clipToOutline = true
        cover.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, 12 * d * s)
            }
        }
        title.apply {
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setSingleLine()
            ellipsize = TextUtils.TruncateAt.MARQUEE
            marqueeRepeatLimit = -1
            isSelected = true
        }
        artist.apply {
            setTextColor(0xFF8A93A6.toInt())
            setSingleLine()
            ellipsize = TextUtils.TruncateAt.END
        }
        gear.apply {
            text = "⋯"
            setTextColor(0xFF8A93A6.toInt())
            gravity = Gravity.CENTER
            setOnClickListener { onMenu?.invoke() }
        }
        info.orientation = VERTICAL
        info.addView(title)
        info.addView(artist)
        top.orientation = HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.addView(cover)
        top.addView(info)
        top.addView(gear)
        controls.orientation = HORIZONTAL
        controls.gravity = Gravity.CENTER
        controls.addView(prev)
        controls.addView(play)
        controls.addView(next)
        addView(top)
        addView(seek)
        addView(controls)
        play.background = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), playBg, null)

        prev.setOnClickListener { NowPlaying.prev() }
        play.setOnClickListener { NowPlaying.playPause() }
        next.setOnClickListener { NowPlaying.next() }
        seek.onSeek = { f ->
            val dur = NowPlaying.state.value.track?.durationMs ?: 0L
            if (dur > 0) NowPlaying.controller?.transportControls?.seekTo((f * dur).toLong())
        }
        applySizes()
    }

    /** Размеры зависят от масштаба — пересчитываем, когда он меняется. */
    private fun applySizes() {
        setPadding(px(12f), px(12f), px(12f), px(8f))
        minimumWidth = px(268f)
        bg.cornerRadius = 20 * d * s
        bg.setColor(0xF2101420.toInt())
        bg.setStroke((1 * d).toInt().coerceAtLeast(1), 0x33FFFFFF)
        top.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        cover.layoutParams = LayoutParams(px(54f), px(54f))
        info.layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = px(10f)
            rightMargin = px(4f)
        }
        gear.layoutParams = LayoutParams(px(30f), px(30f))
        title.textSize = 14f * s
        artist.textSize = 12f * s
        gear.textSize = 20f * s
        seek.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, px(32f)).apply { topMargin = px(6f) }
        controls.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        prev.layoutParams = LayoutParams(px(44f), px(44f))
        play.layoutParams = LayoutParams(px(52f), px(52f)).apply {
            leftMargin = px(14f)
            rightMargin = px(14f)
        }
        next.layoutParams = LayoutParams(px(44f), px(44f))
        cover.invalidateOutline()
        requestLayout()
    }

    fun animateIn() {
        alpha = 0f
        scaleX = 0.88f
        scaleY = 0.88f
        animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(380)
            .setInterpolator(OvershootInterpolator(1.2f)).start()
    }

    fun bind(c: Config, t: Track?, playing: Boolean, accent: Int) {
        if (c.playerScale != s) {
            s = c.playerScale
            applySizes()
        }
        seek.visibility = if (c.playerSeek) View.VISIBLE else View.GONE
        seek.accent = accent
        seek.invalidate()

        val key = t?.key
        if (key != shownKey) {
            shownKey = key
            val art = t?.art
            shownArt = art
            title.text = t?.title ?: "Ничего не играет"
            artist.text = t?.artist ?: ""
            cover.animate().alpha(0f).setDuration(120).withEndAction {
                if (art != null) cover.setImageBitmap(art) else cover.setImageDrawable(null)
                cover.animate().alpha(1f).setDuration(220).start()
            }.start()
        } else if (t?.art !== shownArt) {
            shownArt = t?.art
            cover.setImageBitmap(shownArt)
        }
        if (wasPlaying != playing) {
            wasPlaying = playing
            play.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            play.scaleX = 0.7f
            play.scaleY = 0.7f
            play.animate().scaleX(1f).scaleY(1f).setDuration(240)
                .setInterpolator(OvershootInterpolator(2f)).start()
        }
        playBg.setColor(accent)
        play.setColorFilter(if (ColorUtils.calculateLuminance(accent) > 0.5) Color.BLACK else Color.WHITE)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        handler.post(ticker)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val p = lp ?: return super.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = e.rawX
                downRawY = e.rawY
                startX = p.x
                startY = p.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                p.x = startX + (e.rawX - downRawX).toInt()
                p.y = startY + (e.rawY - downRawY).toInt()
                try {
                    wm?.updateViewLayout(this, p)
                } catch (ex: Exception) {
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                onMoved?.invoke(p.x, p.y)
                return true
            }
        }
        return super.onTouchEvent(e)
    }
}
