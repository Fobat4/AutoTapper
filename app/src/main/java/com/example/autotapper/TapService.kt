package com.example.autotapper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.*
import android.content.res.Configuration
import android.graphics.Path
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.coroutines.resume

data class Run(val active: Boolean = false, val paused: Boolean = false, val count: Int = 0)

class TapService : AccessibilityService() {
    companion object {
        val instance = MutableStateFlow<TapService?>(null)
        val run = MutableStateFlow(Run())
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    var cfg = Config(); private set
    lateinit var overlay: Overlay; private set
    private val store by lazy { Store(this) }
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) = stop()
    }

    override fun onServiceConnected() {
        overlay = Overlay(this)
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        scope.launch { store.flow.collect { cfg = it; overlay.refresh() } }
        scope.launch { run.collect { overlay.refresh() } }
        instance.value = this
    }
    fun save(f: (Config) -> Config) { scope.launch { store.update(f) } }
    fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    private fun valid(s: Spot?): Boolean {
        val (w, h) = overlay.screen()
        return s != null && s.w == w && s.h == h && !overlay.covers(s)
    }
    private fun check(vararg s: Spot?) = s.all(::valid).also {
        if (!it) toast("Задайте точки заново для этой ориентации и уберите с них панель")
    }

    fun start() {
        if (job?.isActive == true || !check(cfg.a, cfg.b)) return
        val c = cfg
        val points = listOf(c.a!!, c.b!!).let { if (c.reverse) it.reversed() else it }
        run.value = Run(active = true)
        job = scope.launch {
            var failures = 0
            delay(500)
            while (!c.limited || run.value.count < c.limit) {
                if (run.value.paused) { delay(50); continue }
                val p = points[run.value.count % 2]
                if (!check(p)) break
                val began = SystemClock.elapsedRealtime()
                if (tap(p)) { failures = 0; run.value = run.value.copy(count = run.value.count + 1) }
                else if (++failures >= 3) { toast("Система отклоняет нажатия"); break }
                delay((c.interval - (SystemClock.elapsedRealtime() - began)).coerceAtLeast(20))
            }
            run.value = run.value.copy(active = false, paused = false)
        }
    }
    fun pause() { if (run.value.active) run.value = run.value.copy(paused = !run.value.paused) }
    fun stop() {
        job?.cancel()
        run.value = run.value.copy(active = false, paused = false)
    }
    fun test() {
        if (job?.isActive == true || !check(cfg.a)) return
        job = scope.launch { if (!tap(cfg.a!!)) toast("Нажатие не выполнено") }
    }
    private suspend fun tap(s: Spot): Boolean = suspendCancellableCoroutine { cont ->
        val path = Path().apply { moveTo(s.x.toFloat(), s.y.toFloat()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 40)).build()
        val callback = object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) { if (cont.isActive) cont.resume(true) }
            override fun onCancelled(g: GestureDescription?) { if (cont.isActive) cont.resume(false) }
        }
        if (!dispatchGesture(gesture, callback, null)) cont.resume(false)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        stop(); overlay.refresh()
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() = stop()
    override fun onUnbind(intent: Intent?): Boolean {
        stop(); scope.cancel(); overlay.destroy(); unregisterReceiver(screenOff)
        instance.value = null
        return false
    }
}
