package com.example.autotapper

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

/** w, h: размер экрана в момент выбора точки */
data class Spot(val x: Int, val y: Int, val w: Int, val h: Int) {
    override fun toString() = "X $x · Y $y"
}
data class Config(val a: Spot? = null, val b: Spot? = null, val interval: Long = 1000,
    val reverse: Boolean = false, val limited: Boolean = false, val limit: Int = 100)

private val Context.ds by preferencesDataStore("settings")

class Store(private val c: Context) {
    private val A = stringPreferencesKey("a"); private val B = stringPreferencesKey("b")
    private val I = longPreferencesKey("interval"); private val R = booleanPreferencesKey("reverse")
    private val L = booleanPreferencesKey("limited"); private val N = intPreferencesKey("limit")

    private fun spot(s: String?) = s?.split(",")?.map { it.toInt() }?.let { Spot(it[0], it[1], it[2], it[3]) }
    private fun read(p: Preferences) = Config(spot(p[A]), spot(p[B]), p[I] ?: 1000, p[R] ?: false, p[L] ?: false, p[N] ?: 100)
    val flow = c.ds.data.map(::read)

    suspend fun update(f: (Config) -> Config) {
        c.ds.edit { p ->
            val n = f(read(p))
            fun put(k: Preferences.Key<String>, s: Spot?) {
                if (s == null) p.remove(k) else p[k] = "${s.x},${s.y},${s.w},${s.h}"
            }
            put(A, n.a); put(B, n.b)
            p[I] = (n.interval.coerceIn(100, 10000) + 50) / 100 * 100
            p[R] = n.reverse; p[L] = n.limited; p[N] = n.limit.coerceAtLeast(1)
        }
    }
}
