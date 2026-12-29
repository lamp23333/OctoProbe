package com.valency.octoprobe.state

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * 极简设置存储：SharedPreferences + Compose 状态。
 * 不引入 DataStore，避免为一个开关加依赖。
 */
object AppSettings {
    private const val PREF = "ghc_settings"
    private var prefs: SharedPreferences? = null

    var themeMode by mutableStateOf(ThemeMode.SYSTEM)
        private set
    var autoRefresh by mutableStateOf(true)
        private set
    var intervalSec by mutableStateOf(15)
        private set
    var concurrency by mutableStateOf(8)
        private set
    var timeoutSec by mutableStateOf(6)
        private set
    var showStageStrip by mutableStateOf(true)
        private set
    var hapticEnabled by mutableStateOf(true)
        private set
    /** 主色种子（ARGB）。0xFF4F46E5 = 默认 Indigo */
    var primarySeed by mutableStateOf(0xFF4F46E5L)
        private set
    /** 壁纸取色（系统取色 / Material You）。开启后忽略 primarySeed，直接用系统配色。 */
    var dynamicColor by mutableStateOf(false)
        private set
    /** 是否已看过引导（预留） */
    var seenIntro by mutableStateOf(false)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        prefs = p
        themeMode = runCatching {
            ThemeMode.valueOf(p.getString("theme", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
        autoRefresh = p.getBoolean("auto", true)
        intervalSec = p.getInt("interval", 15)
        concurrency = p.getInt("concurrency", 8)
        timeoutSec = p.getInt("timeout", 6)
        showStageStrip = p.getBoolean("strip", true)
        hapticEnabled = p.getBoolean("haptic", true)
        primarySeed = p.getLong("seed", 0xFF4F46E5L)
        dynamicColor = p.getBoolean("dynamic", false)
    }

    fun updateTheme(mode: ThemeMode) {
        themeMode = mode
        prefs?.edit()?.putString("theme", mode.name)?.apply()
    }

    fun updateAutoRefresh(value: Boolean) {
        autoRefresh = value
        prefs?.edit()?.putBoolean("auto", value)?.apply()
    }

    fun updateInterval(sec: Int) {
        intervalSec = sec
        prefs?.edit()?.putInt("interval", sec)?.apply()
    }

    fun updateConcurrency(value: Int) {
        concurrency = value
        prefs?.edit()?.putInt("concurrency", value)?.apply()
    }

    fun updateTimeout(sec: Int) {
        timeoutSec = sec
        prefs?.edit()?.putInt("timeout", sec)?.apply()
    }

    fun updateShowStageStrip(value: Boolean) {
        showStageStrip = value
        prefs?.edit()?.putBoolean("strip", value)?.apply()
    }

    fun updatePrimarySeed(value: Long, persist: Boolean = true) {
        primarySeed = value
        if (persist) prefs?.edit()?.putLong("seed", value)?.apply()
    }

    /** 拖动调色盘时只更新内存，抬手再落盘。 */
    fun persistPrimarySeed() {
        prefs?.edit()?.putLong("seed", primarySeed)?.apply()
    }

    fun updateDynamicColor(value: Boolean) {
        dynamicColor = value
        prefs?.edit()?.putBoolean("dynamic", value)?.apply()
    }
    fun updateHaptic(value: Boolean) {
        hapticEnabled = value
        prefs?.edit()?.putBoolean("haptic", value)?.apply()
    }
}
