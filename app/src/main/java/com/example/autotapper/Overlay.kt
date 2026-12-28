package com.example.autotapper

import android.annotation.SuppressLint
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.*
import android.view.WindowManager.LayoutParams as LP
import android.widget.*

private const val NEON = 0xFF39FF88.toInt()

@SuppressLint("ClickableViewAccessibility", "SetTextI18n")
class Overlay(private val s: TapService) {
    private val wm = s.getSystemService(WindowManager::class.java)
    private val dp = s.resources.displayMetrics.density
    private val size = (36 * dp).toInt()
    private var picker: View? = null
    private var collapsed = false
    var previews = true
        set(v) { field = v; refresh() }

    private fun params(w: Int, h: Int, extra: Int = 0) = LP(w, h, LP.TYPE_ACCESSIBILITY_OVERLAY,
        LP.FLAG_NOT_FOCUSABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS or extra,
        PixelFormat.TRANSLUCENT).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
    private fun label(t: String) = TextView(s).apply {
        text = t; setTextColor(NEON); textSize = 14f; gravity = Gravity.CENTER
        setPadding((10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt())
    }
    private fun marker(name: String) = label(name).apply {
        setPadding(0, 0, 0, 0)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL; setColor(0x99000000.toInt()); setStroke((2 * dp).toInt(), NEON)
        }
        visibility = View.GONE
        wm.addView(this, params(size, size, LP.FLAG_NOT_TOUCHABLE))
    }
    private val markA = marker("A")
    private val markB = marker("B")

    private val info = label("")
    private val buttons = LinearLayout(s)
    private val panel = LinearLayout(s).apply {
        orientation = LinearLayout.VERTICAL; setBackgroundColor(0xEE101010.toInt()); visibility = View.GONE
    }
    private val pos = params(LP.WRAP_CONTENT, LP.WRAP_CONTENT).apply { x = 20; y = 200 }

    init {
        fun button(t: String, f: () -> Unit) = label(t).also { it.setOnClickListener { f() }; buttons.addView(it) }
        button("START") { s.start() }
        button("PAUSE") { s.pause() }
        button("STOP") { s.stop() }
        button("A") { pick(true) }
        button("B") { pick(false) }
        button("TEST") { s.test() }
        button("✕") { s.stop(); show(false) }
        panel.addView(info); panel.addView(buttons)
        var dx = 0f; var dy = 0f; var moved = false
        info.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { dx = e.rawX - pos.x; dy = e.rawY - pos.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val x = (e.rawX - dx).toInt(); val y = (e.rawY - dy).toInt()
                    if (moved || kotlin.math.abs(x - pos.x) + kotlin.math.abs(y - pos.y) > 12) {
                        moved = true; pos.x = x; pos.y = y; wm.updateViewLayout(panel, pos)
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) { collapsed = !collapsed; refresh() }
            }
            true
        }
        wm.addView(panel, pos)
    }

    fun screen(): Pair<Int, Int> = if (Build.VERSION.SDK_INT >= 30) {
        wm.maximumWindowMetrics.bounds.let { it.width() to it.height() }
    } else {
        @Suppress("DEPRECATION") Point().also { wm.defaultDisplay.getRealSize(it) }.let { it.x to it.y }
    }
    fun covers(p: Spot): Boolean {
        if (panel.visibility != View.VISIBLE) return false
        val at = IntArray(2).also { panel.getLocationOnScreen(it) }
        return Rect(at[0], at[1], at[0] + panel.width, at[1] + panel.height).contains(p.x, p.y)
    }
    fun show(v: Boolean) { panel.visibility = if (v) View.VISIBLE else View.GONE; refresh() }

    fun refresh() {
        val r = TapService.run.value
        val state = if (r.paused) "ПАУЗА" else if (r.active) "● РАБОТАЕТ" else "СТОП"
        info.text = if (collapsed) "${r.count} ▸" else "⠿ $state · ${r.count} · ${s.cfg.interval} мс"
        buttons.visibility = if (collapsed) View.GONE else View.VISIBLE
        val (w, h) = screen()
        listOf(markA to s.cfg.a, markB to s.cfg.b).forEach { (v, p) ->
            val on = previews && panel.visibility == View.VISIBLE && p != null && p.w == w && p.h == h
            v.visibility = if (on) View.VISIBLE else View.GONE
            if (on) wm.updateViewLayout(v, params(size, size, LP.FLAG_NOT_TOUCHABLE).apply {
                x = p!!.x - size / 2; y = p.y - size / 2
            })
        }
    }

    fun pick(first: Boolean) {
        if (picker != null) return
        s.stop()
        val v = label("Коснитесь места для точки ${if (first) "A" else "B"}").apply {
            setBackgroundColor(0x88000000.toInt()); textSize = 20f
        }
        v.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_UP) {
                val (w, h) = screen()
                val spot = Spot(e.rawX.toInt().coerceIn(0, w - 1), e.rawY.toInt().coerceIn(0, h - 1), w, h)
                s.save { if (first) it.copy(a = spot) else it.copy(b = spot) }
                wm.removeView(v); picker = null; show(true)
            }
            true
        }
        picker = v
        wm.addView(v, params(LP.MATCH_PARENT, LP.MATCH_PARENT))
    }
    fun destroy() { listOfNotNull(picker, panel, markA, markB).forEach { wm.removeView(it) } }
}
