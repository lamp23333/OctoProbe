package com.valency.octoprobe

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.Interpolator
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import kotlin.math.sqrt

/**
 * v89 的交接骨架 + AOSP SplashScreenExitAnimationUtils 的径向参数。
 * 只使用普通 View/Canvas，不依赖 Compose 首帧。
 */
class SplashRadialExitView(
    context: Context,
    private val contentView: View,
    private val onFinished: (View) -> Unit,
) : View(context) {

    private val density = resources.displayMetrics.density
    private val background = ContextCompat.getColor(context, R.color.ic_launcher_background)
    private val logo: Bitmap? = BitmapFactory.decodeResource(resources, R.drawable.ic_splash_logo)
    private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }
    private val maskColors = intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT)
    private val maskStops = floatArrayOf(0f, 0.8f, 1f)

    private val iconInterpolator: Interpolator = PathInterpolator(0.15f, 0f, 1f, 1f)
    private val maskRadiusInterpolator: Interpolator = PathInterpolator(0f, 0f, 0.4f, 1f)
    private val alphaOutInterpolator: Interpolator = PathInterpolator(0f, 0f, 0.8f, 1f)
    private val shiftUpInterpolator: Interpolator = PathInterpolator(0f, 0f, 0f, 1f)

    private var progress = 0f
    private var logoWidth = 288f * resources.displayMetrics.density
    private var logoHeight = 288f * resources.displayMetrics.density

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 349L
        interpolator = LinearInterpolator()
        addUpdateListener { animation ->
            progress = animation.animatedValue as Float
            applyContentShift()
            invalidate()
        }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                contentView.translationY = 0f
                onFinished(this@SplashRadialExitView)
            }
        })
    }

    fun setLogoSize(widthPx: Int, heightPx: Int) {
        if (widthPx > 0 && heightPx > 0) {
            logoWidth = widthPx.toFloat()
            logoHeight = heightPx.toFloat()
            invalidate()
        }
    }

    fun start() {
        if (!animator.isStarted) animator.start()
    }

    private fun applyContentShift() {
        val reveal = revealProgress(progress)
        val shift = 28f * density
        contentView.translationY = (1f - shiftUpInterpolator.getInterpolation(reveal)) * shift
    }

    private fun progress(linear: Float, delayMs: Int, durationMs: Int): Float {
        return ((linear * 349f - delayMs) / durationMs).coerceIn(0f, 1f)
    }

    private fun revealProgress(linear: Float): Float = progress(linear, 83, 266)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // 整个覆盖层先画到独立 layer，DST_OUT 只擦除这一层，不会伤到下面的主界面。
        val layer = canvas.saveLayer(0f, 0f, w, h, null)
        canvas.drawColor(background)

        val reveal = revealProgress(progress)
        val iconProgress = iconInterpolator.getInterpolation(progress(progress, 0, 133))
        logo?.let {
            val left = (w - logoWidth) / 2f
            val top = (h - logoHeight) / 2f
            logoPaint.alpha = ((1f - iconProgress) * 255f).toInt().coerceIn(0, 255)
            canvas.drawBitmap(it, null, RectF(left, top, left + logoWidth, top + logoHeight), logoPaint)
        }

        val radiusProgress = maskRadiusInterpolator.getInterpolation(reveal)
        val endRadius = (0.5f + (1f / 0.8f) * sqrt(h * h + (w / 2f) * (w / 2f))).toFloat()
        val radius = (endRadius * radiusProgress).coerceAtLeast(0.01f)
        maskPaint.shader = RadialGradient(
            w / 2f,
            0f,
            radius,
            maskColors,
            maskStops,
            Shader.TileMode.CLAMP,
        )
        maskPaint.alpha = (alphaOutInterpolator.getInterpolation(reveal) * 255f).toInt().coerceIn(0, 255)
        canvas.drawRect(0f, 0f, w, h, maskPaint)
        canvas.restoreToCount(layer)
    }
}
