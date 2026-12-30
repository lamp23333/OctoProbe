package com.valency.octoprobe

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.core.view.WindowCompat
import com.valency.octoprobe.state.AppLanguage
import com.valency.octoprobe.state.AppSettings
import com.valency.octoprobe.state.ThemeMode
import com.valency.octoprobe.state.withAppLocale
import com.valency.octoprobe.ui.OctoProbeTheme
import com.valency.octoprobe.ui.ProvideBounceOverscroll
import com.valency.octoprobe.ui.HomeScreen
import com.valency.octoprobe.ui.SettingsPage
import com.valency.octoprobe.ui.SettingsScreen
import com.valency.octoprobe.ui.SettingsSubPage

private sealed interface NavScreen {
    data object Home : NavScreen
    data object Settings : NavScreen
    data class Sub(val page: SettingsPage) : NavScreen
}

private fun NavScreen.depth(): Int = when (this) {
    NavScreen.Home -> 0
    NavScreen.Settings -> 1
    is NavScreen.Sub -> 2
}

/**
 * 主题切换的快照过渡。
 *
 * 系统栏图标颜色只能由主题属性决定（本机 ROM 忽略运行时 APPEARANCE），而主题属性
 * 只有窗口重建时才会重新解析，所以切深浅色必须 recreate 一次。为了不让画面硬跳，
 * 重建前把旧界面画成位图，新实例先用它整屏盖住，等首帧绘制完再淡出——
 * 观感就是「旧界面淡出、新界面淡入」的交叉淡变。
 */
object ThemeTransition {
    @Volatile
    private var snapshot: android.graphics.Bitmap? = null

    /**
     * 先抓一张当前界面快照，再执行主题变更。
     *
     * 用 PixelCopy 而不是 View.draw：窗口内容（Compose 的 RenderNode / 硬件层）用软件 Canvas
     * 常常抓成空白，PixelCopy 走的是系统合成结果，可靠。它是异步的，所以把 then() 放到回调里。
     */
    fun withSnapshot(activity: android.app.Activity, then: () -> Unit) {
        val w = activity.window
        val decor = w?.decorView
        if (w == null || decor == null || decor.width <= 0 || decor.height <= 0) {
            then()
            return
        }
        val bmp = runCatching {
            android.graphics.Bitmap.createBitmap(
                decor.width,
                decor.height,
                android.graphics.Bitmap.Config.ARGB_8888,
            )
        }.getOrNull()
        if (bmp == null) {
            then()
            return
        }
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        runCatching {
            android.view.PixelCopy.request(
                w,
                bmp,
                { result ->
                    if (result == android.view.PixelCopy.SUCCESS) {
                        snapshot = bmp
                        // 先在旧窗口上铺一层，后续改主题引起的即时变色会被它盖住
                        showCover(activity, bmp)
                    } else {
                        bmp.recycle()
                    }
                    then()
                },
                handler,
            )
        }.onFailure {
            runCatching { bmp.recycle() }
            then()
        }
    }

    /** 在当前窗口最上层铺一张静态快照（不淡出，随窗口销毁一起消失）。 */
    fun showCover(activity: android.app.Activity, bitmap: android.graphics.Bitmap) {
        val decor = activity.window?.decorView as? android.view.ViewGroup ?: return
        val cover = android.widget.ImageView(activity).apply {
            setImageBitmap(bitmap)
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
        }
        decor.addView(
            cover,
            android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    fun take(): android.graphics.Bitmap? {
        val s = snapshot
        snapshot = null
        return s
    }
}

/**
 * 导航状态放在进程内，而不是 rememberSaveable。
 *
 * 主题切换靠 recreate 完成，而重建瞬间 Compose 的保存状态可能还没就绪，
 * 结果被踢回首页。放 object 里则重建前后一致；冷启动时在 onCreate 里重置。
 */
object NavState {
    var showSettings by androidx.compose.runtime.mutableStateOf(false)
    var pageName by androidx.compose.runtime.mutableStateOf<String?>(null)
}

class MainActivity : ComponentActivity() {
    @Volatile
    private var contentReady = false

    /** 当前生效的明暗（由 Compose 侧写入），供 onResume 时重新应用系统栏外观。 */
    @Volatile
    private var darkNow = false

    /** onCreate 时用于选主题的明暗；与运行中的 dark 不一致说明需要重建。 */
    @Volatile
    private var createdDark = false

    @Volatile
    private var recreating = false
    private var overlay: SplashRadialExitView? = null
    private var overlayStarted = false
    private var pendingProvider: SplashScreenViewProvider? = null

    /**
     * App 内选的语言在 Activity 挂上去之前就生效：这里换掉 base context，
     * 之后整棵视图树（包括 Compose 的 stringResource）读到的都是那份语言的资源。
     */
    override fun attachBaseContext(newBase: Context) {
        AppSettings.init(newBase.applicationContext ?: newBase)
        super.attachBaseContext(newBase.withAppLocale())
    }

    /**
     * 切语言：与主题切换同一条路——先抓旧界面快照再重建，重建时跳过开场动画。
     * 重建后 attachBaseContext 会按新语言建 resources，界面整体换成新语言。
     */
    fun applyLanguage(lang: AppLanguage) {
        ThemeTransition.withSnapshot(this) {
            AppSettings.updateLanguage(lang)
            skipSplashOnce = true
            recreate()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        contentReady = false

        // 系统栏图标明暗只认主题属性（本机 ROM 忽略运行时 APPEARANCE，
        // 详见 res/values/styles_bars.xml 的说明），且必须在窗口创建前应用。
        AppSettings.init(applicationContext)
        createdDark = resolveDarkNow()

        // 由主题切换触发的重建：跳过自绘启动覆盖层，避免每换一次深浅色就重播开场动画
        val skipSplash = skipSplashOnce
        skipSplashOnce = false
        if (!skipSplash) {
            // 冷启动：从首页开始（仍支持 intent extra 直进设置）
            NavState.showSettings = intent?.getBooleanExtra("settings", false) == true
            NavState.pageName = null
        }

        theme.applyStyle(if (createdDark) R.style.OctoBarsDark else R.style.OctoBarsLight, true)
        if (skipSplash) {
            // 系统启动窗口改成画布色、无图标：重建时那一瞬不闪异色
            theme.applyStyle(R.style.OctoNoSplash, true)
        }

        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val content = findViewById<View>(android.R.id.content)
        val splashOverlay = SplashRadialExitView(this, content) { view ->
            pendingProvider?.remove()
            (window.decorView as ViewGroup).removeView(view)
            overlay = null
        }
        overlay = splashOverlay
        if (skipSplash) {
            // 主题切换重建：不铺自绘覆盖层，系统启动图直接移除
            overlayStarted = true
            splashScreen.setOnExitAnimationListener { it.remove() }
        } else {
            (window.decorView as ViewGroup).addView(
                splashOverlay,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
            splashScreen.setOnExitAnimationListener { provider ->
                pendingProvider = provider
                provider.remove()
            }
        }
        showThemeSnapshotIfAny()
        setContent {
            val dark = resolveDark()
            SideEffect {
                darkNow = dark
                applyBarAppearance(dark)
                // App 内切换深浅色（或系统深浅变化被 configChanges 拦截）时，
                // 主题里的系统栏图标颜色不会自动更新，需按新明暗重建一次 Activity。
                if (dark != createdDark && !recreating) {
                    recreating = true
                    skipSplashOnce = true
                    recreate()
                }
            }
            OctoProbeTheme(darkTheme = dark) {
              ProvideBounceOverscroll {
                // 导航状态由 NavState 持有：重建后回到同一页，而不是被踢回首页
                val showSettings = NavState.showSettings
                val page = NavState.pageName?.let { n -> SettingsPage.entries.firstOrNull { it.name == n } }

                val screen: NavScreen = when {
                    page != null -> NavScreen.Sub(page!!)
                    showSettings -> NavScreen.Settings
                    else -> NavScreen.Home
                }
                val depth = when (screen) {
                    is NavScreen.Sub -> 2
                    NavScreen.Settings -> 1
                    NavScreen.Home -> 0
                }
                BackHandler(enabled = depth > 0) {
                    if (page != null) NavState.pageName = null else NavState.showSettings = false
                }

                AnimatedContent(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .onGloballyPositioned { coords ->
                            if (coords.size.width > 0 && coords.size.height > 0 && !contentReady) {
                                window.decorView.post {
                                    contentReady = true
                                    splashOverlay.postDelayed({
                                        if (!overlayStarted) startSplashOverlay()
                                    }, 800L)
                                }
                            }
                        },
                    targetState = screen,
                    transitionSpec = {
                        val forward = targetState.depth() > initialState.depth()
                        if (forward) {
                            (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 4 } +
                                fadeIn(tween(220))) togetherWith
                                (slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 12 } +
                                    fadeOut(tween(180)))
                        } else {
                            (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 10 } +
                                fadeIn(tween(220))) togetherWith
                                (slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 4 } +
                                    fadeOut(tween(180)))
                        }
                    },
                    label = "nav",
                ) { target ->
                    when (target) {
                        is NavScreen.Sub -> SettingsSubPage(target.page, onBack = { NavState.pageName = null })
                        NavScreen.Settings -> SettingsScreen(
                            onBack = { NavState.showSettings = false },
                            onOpenPage = { NavState.pageName = it.name },
                        )
                        NavScreen.Home -> HomeScreen(onOpenSettings = { NavState.showSettings = true })
                    }
                }
              }
            }
        }
    }

    /**
     * 若有待用的旧界面快照，整屏盖上并在首帧就绪后淡出，用来抹平主题重建的跳变。
     */
    private fun showThemeSnapshotIfAny() {
        val snap = ThemeTransition.take() ?: return
        val decor = window.decorView as ViewGroup
        val cover = android.widget.ImageView(this).apply {
            setImageBitmap(snap)
            scaleType = android.widget.ImageView.ScaleType.FIT_XY
        }
        decor.addView(
            cover,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        var faded = false
        val fadeOut: () -> Unit = {
            if (!faded) {
                faded = true
                cover.animate()
                    .alpha(0f)
                    .setDuration(320)
                    .setInterpolator(android.view.animation.DecelerateInterpolator())
                    .withEndAction {
                        decor.removeView(cover)
                    }
                    .start()
            }
        }
        cover.viewTreeObserver.addOnPreDrawListener(
            object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    cover.viewTreeObserver.removeOnPreDrawListener(this)
                    // 等新界面的首帧真正贴上再开始淡出，避免中途露出窗口背景
                    cover.postDelayed({ fadeOut() }, 60)
                    return true
                }
            },
        )
        // 兜底：首帧回调异常缺失时也要淡出，不能让快照永久盖住界面
        cover.postDelayed({ fadeOut() }, 700)
    }

    /**
     * 系统栏图标明暗只由「App 当前实际明暗」决定（不是系统 uiMode），
     * 因为 App 允许锁定深/浅色而与系统不同。
     *
     * 之所以在 onResume 里再调一次：部分 ROM 会在窗口重新布局 / 回到前台时
     * 用主题里的 android:windowLightStatusBar 覆盖运行时的 appearance，
     * 因此主题里不再写死该项，这里做一次幂等重设。
     */
    private fun applyBarAppearance(dark: Boolean) {
        val w = window ?: return
        val controller = WindowCompat.getInsetsController(w, w.decorView)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }

    override fun onResume() {
        super.onResume()
        applyBarAppearance(darkNow)
    }

    private fun startSplashOverlay() {
        if (overlayStarted) return
        overlayStarted = true
        pendingProvider?.remove()
        overlay?.start()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && contentReady && !overlayStarted) {
            overlay?.postDelayed({ if (!overlayStarted) startSplashOverlay() }, 16L)
        }
    }

    @Composable
    private fun resolveDark(): Boolean {
        val systemDark = isSystemInDarkTheme()
        return when (AppSettings.themeMode) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
    }

    /** 非 Composable 版本：onCreate 里选主题时用（此时还没有 Compose 环境）。 */
    private fun resolveDarkNow(): Boolean = darkForMode(AppSettings.themeMode)

    /** 指定模式对应的明暗。设置页用它判断“这次切换会不会改动系统栏/窗口主题”。 */
    fun darkForMode(mode: ThemeMode): Boolean = when (mode) {
        ThemeMode.SYSTEM ->
            (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    /** 当前窗口是按哪个明暗建的。 */
    fun currentDarkNow(): Boolean = createdDark

    companion object {
        /** 主题切换引发的重建：跳过一次自绘启动覆盖层。 */
        @Volatile
        private var skipSplashOnce = false
    }
}
