package com.valency.octoprobe.util

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * 线性马达（LRA）上的“弹簧触感”。
 *
 * 本机马达实测能力（dumpsys vibrator_manager）：
 *   X 轴 LRA，谐振 150 Hz，q-factor 11，支持 AMPLITUDE_CONTROL / FREQUENCY_CONTROL /
 *   COMPOSE_EFFECTS / COMPOSE_PWLE_EFFECTS，9 种 primitive 全支持（每个 20 ms）。
 *
 * 触感分三层，全部与视觉同源（同一套 k / ζ / kick / x0）：
 *   1. 落指 —— 一记轻 CLICK
 *   2. 蓄力 —— 脉冲间隔 95→40 ms 收缩、幅度 0.18→0.62 递增（越压越紧、越急）
 *   3. 弹射 —— 松手瞬间 QUICK_RISE，随后每个**位移极值点**一记 CLICK/TICK，
 *              强度按位移包络衰减。所以轻点只“叮叮”两下，长按能“叮叮叮叮”四下。
 *
 * 通道仍用 USAGE_MEDIA：本机把 TOUCH 通道的强度设成了 OFF，走 TOUCH 会被静音。
 */
class SpringHaptic private constructor(
    private val vibrator: Vibrator?,
    private val logFile: java.io.File?,
) {

    internal fun trace(msg: String) {
        if (!TRACE) return
        val f = logFile ?: return
        runCatching { f.appendText("${System.currentTimeMillis()} $msg\n") }
    }

    private val attrs: VibrationAttributes? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_MEDIA).build()
    } else {
        null
    }

    private var chargeStage = 0

    /** 落指：一记轻敲，表示“接触到了”。 */
    fun begin() {
        trace("begin vibrator=${vibrator != null}")
        chargeStage = 0
        single(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.42f)
    }

    /**
     * 蓄力：只在**跨档**时给一记，档与档之间留白（120–250 ms）。
     *
     * 触觉对渐变几乎无感、对跳变很敏感 —— 上一版每 100 ms 一记、scale 只差 0.04，
     * 结果被融合成一块持续嗇鸣，只听得见最后“变轻消失”。
     * 所以这里改成“跳档”：音色、力度、间隔同时在变。
     *   LOW_TICK(0.55) → TICK(0.72) → CLICK(0.88) → THUD(1.00)
     */
    fun chargePulse(charge: Float) {
        val stage = when {
            charge >= 0.92f -> 4
            charge >= 0.80f -> 3
            charge >= 0.68f -> 2
            charge >= 0.55f -> 1
            else -> 0
        }
        if (stage <= chargeStage) return
        chargeStage = stage
        when (stage) {
            1 -> single(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.58f)
            2 -> single(VibrationEffect.Composition.PRIMITIVE_TICK, 0.72f)
            3 -> single(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.88f)
            else -> single(VibrationEffect.Composition.PRIMITIVE_THUD, 1.00f)
        }
    }

    /**
     * 弹射：用弹簧本身的参数仿真出位移极值点，把它们串成一个 composition。
     * 时值由物理决定，所以震动节拍和画面上的弹跳是一一对应的。
     */
    fun release(stiffness: Float, dampingRatio: Float, kick: Float, x0: Float) {
        val v = vibrator
        trace("release vibrator=${v != null} kick=$kick x0=$x0")
        if (v == null) return
        val head = (0.50f + 0.50f * (kick / KICK_REF)).coerceIn(0.30f, 1f)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            oneShot(18L, head)
            return
        }
        val effect = runCatching { buildSequence(stiffness, dampingRatio, kick, x0, head) }
            .onFailure { trace("build ERR ${it.javaClass.simpleName}: ${it.message}") }
            .getOrNull()
        if (effect == null) {
            trace("build null -> fallback oneShot")
            oneShot(30L, head)
            return
        }
        val ok = runCatching { apply(v, effect) }
            .onFailure { trace("apply ERR ${it.javaClass.simpleName}: ${it.message}") }
            .isSuccess
        if (!ok) oneShot(30L, head)
    }

    fun cancel() {
        runCatching { vibrator?.cancel() }
    }

    private fun buildSequence(
        k: Float,
        zeta: Float,
        kick: Float,
        x0: Float,
        head: Float,
    ): VibrationEffect? {
        val composition = VibrationEffect.startComposition()
        composition.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, head, 0)
        // 压得很深时，弹射开头垫一记闷响，增加低频厚度
        if (head > 0.85f) {
            composition.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.85f, THUD_DELAY_MS)
        }

        // 半隐式欧拉，步长 1 ms：找速度过零点（=位移极值点）以及该点的位移幅度
        val dt = 0.001f
        val damping = zeta * 2f * sqrt(k)
        var x = x0
        var vel = kick
        var t = 0f
        var prevSign = sign(vel)
        var firstDev = 0f
        var prevMs = 0
        var emitted = 0
        var lastTier = 3

        while (t < MAX_TAIL_S && emitted < MAX_PULSES) {
            val accel = -k * (x - 1f) - damping * vel
            vel += accel * dt
            x += vel * dt
            t += dt
            val s = sign(vel)
            if (s != prevSign) {
                prevSign = s
                val dev = abs(x - 1f)
                if (firstDev <= 0f) firstDev = dev
                val env = if (firstDev <= 0f) 0f else dev / firstDev
                if (env < ENV_CUT) break
                // 只在降档时敲：同一档内重复的极值跳过，
                // 保证每一下都与上一下差一大截（1.00 → 0.62 → 0.30）
                val tier = when {
                    env >= 0.60f -> 2
                    env >= 0.25f -> 1
                    else -> 0
                }
                if (tier >= lastTier) continue
                lastTier = tier
                val ms = (t * 1000f).toInt()
                val primitive = when (tier) {
                    2 -> VibrationEffect.Composition.PRIMITIVE_CLICK
                    1 -> VibrationEffect.Composition.PRIMITIVE_TICK
                    else -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                }
                val scale = when (tier) {
                    2 -> 1.00f
                    1 -> 0.62f
                    else -> 0.30f
                }
                val delay = (ms - prevMs - PRIMITIVE_MS).coerceAtLeast(0)
                composition.addPrimitive(primitive, scale, delay)
                prevMs = ms
                emitted++
            }
        }
        if (emitted == 0) return null
        // 收尾：半周期后一记最轻的 LOW_TICK，让衰减听起来“落到地上”
        composition.addPrimitive(
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
            0.18f,
            (TAIL_GAP_MS - PRIMITIVE_MS).coerceAtLeast(0),
        )
        return composition.compose()
    }

    /** 单个 primitive 走 composition 通道（唯一能让 scale 真正下发到马达的路径）。 */
    private fun single(primitive: Int, scale: Float) {
        val v = vibrator ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            oneShot(14L, scale)
            return
        }
        runCatching {
            val composition = VibrationEffect.startComposition()
            composition.addPrimitive(primitive, scale, 0)
            apply(v, composition.compose())
        }.onFailure { trace("single ERR ${it.javaClass.simpleName}: ${it.message} primitive=$primitive scale=$scale") }
    }

    private fun oneShot(durationMs: Long, amplitude: Float) {
        val v = vibrator ?: return
        val amp = (255f * amplitude.coerceIn(0.02f, 1f)).toInt().coerceIn(1, 255)
        runCatching {
            val effect = VibrationEffect.createOneShot(durationMs, amp)
            apply(v, effect)
        }
    }

    private fun apply(vibrator: Vibrator, effect: VibrationEffect) {
        val a = attrs
        if (a != null) {
            vibrator.vibrate(effect, a)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect)
        }
    }

    companion object {
        /** kick 的参考上限，用来把“弹射力度”归一化到 0..1 的振幅。 */
        private const val KICK_REF = 14.4f
        private const val PRIMITIVE_MS = 20
        private const val MAX_TAIL_S = 1.2f
        private const val MAX_PULSES = 5
        /** 排查用：写 files/octohaptic.log。正式版关闭。 */
        private const val TRACE = false
        private const val ENV_CUT = 0.08f
        private const val THUD_DELAY_MS = 10
        private const val TAIL_GAP_MS = 138

        const val TAG = "OctoHaptic"

        fun obtain(context: Context): SpringHaptic {
            val v = resolveVibrator(context)
            val f = java.io.File(context.filesDir, "octohaptic.log")
            val h = SpringHaptic(v, f)
            h.trace("obtain vibrator=${v != null}")
            return h
        }

        private fun resolveVibrator(context: Context): Vibrator? {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val dv = manager?.defaultVibrator

                return dv?.takeIf { runCatching { it.hasVibrator() }.getOrDefault(false) }
            }
            @Suppress("DEPRECATION")
            val legacy = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            return legacy?.takeIf { it.hasVibrator() }
        }
    }
}