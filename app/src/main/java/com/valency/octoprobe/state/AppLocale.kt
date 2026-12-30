package com.valency.octoprobe.state

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * 把 App 内选择的语言套到 Context 上：返回的 Context 的 resources 已按该语言解析。
 *
 * 选「跟随系统」时不做任何改写，直接用系统给的配置。
 * 之所以不用 AppCompatDelegate / LocaleManager：本工程只有一个 Activity，
 * 走 attachBaseContext 换配置 + recreate 这一条路就够了，不必为语言再多引一个依赖。
 */
fun Context.withAppLocale(): Context {
    val tag = AppSettings.language.tag
    val locale = if (tag == null) {
        // 跟随系统：把 JVM 默认值也还原，避免上一次覆盖残留到时间/数字格式
        val system = runCatching { resources.configuration.locales[0] }.getOrNull() ?: Locale.getDefault()
        Locale.setDefault(system)
        return this
    } else {
        Locale.forLanguageTag(tag)
    }
    Locale.setDefault(locale)
    val config = Configuration(resources.configuration)
    config.setLocale(locale)
    config.setLayoutDirection(locale)
    return createConfigurationContext(config)
}
