package com.valency.octoprobe.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.valency.octoprobe.data.GitHubSites
import com.valency.octoprobe.net.Probe
import com.valency.octoprobe.net.Prober
import com.valency.octoprobe.net.Status
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

enum class Filter { ALL, PROBLEM, STABLE }

class CheckerViewModel : ViewModel() {

    var probes by mutableStateOf<Map<String, Probe>>(emptyMap())
        private set

    var running by mutableStateOf(false)
        private set

    var autoRefresh by mutableStateOf(AppSettings.autoRefresh)
        private set

    var filter by mutableStateOf(Filter.ALL)
        private set

    var roundDone by mutableStateOf(0)
        private set
    /** 本轮已完成且正常的数量（环的紫段） */
    var roundOk by mutableStateOf(0)
        private set
    var roundSlow by mutableStateOf(0)
        private set
    var roundWarn by mutableStateOf(0)
        private set
    var roundDown by mutableStateOf(0)
        private set
    var round by mutableStateOf(0)
        private set

    var lastRoundMs by mutableStateOf(0L)
        private set

    var lastRunAt by mutableStateOf(0L)
        private set

    private var autoJob: Job? = null
    /** 最近一次检测（手动或自动）结束的时间：自动计时以它为基准 */
    @Volatile private var lastFinishedAt = 0L

    init {
        startAutoLoop()
        publishSnapshot()
    }

    /** 把当前状态发布到快照（导出 JSON 与 ContentProvider 共用）。 */
    private fun publishSnapshot() {
        ProbeSnapshot.publish(
            context = AppSettings.appContext,
            probes = probes,
            running = running,
            round = round,
            lastRunAt = lastRunAt,
            lastRoundMs = lastRoundMs,
            ok = roundOk,
            slow = roundSlow,
            error = roundWarn,
            down = roundDown,
        )
    }

    private fun startAutoLoop() {
        autoJob?.cancel()
        autoJob = viewModelScope.launch {
            while (isActive) {
                // 直接读设置：设置页关掉后，下一帧就停，不再按旧的 VM 字段继续跑
                if (!AppSettings.autoRefresh || running) {
                    delay(300)
                    continue
                }
                // 计时基准 = 最近一次检测（含手动）结束时间：手动插入会重置倒计时
                val due = lastFinishedAt + AppSettings.intervalSec * 1000L
                val remain = due - System.currentTimeMillis()
                if (remain > 0L) {
                    delay(remain.coerceAtMost(500L))
                    continue
                }
                runAll()
            }
        }
    }

    fun selectFilter(value: Filter) {
        filter = value
    }

    fun toggleAuto() {
        AppSettings.updateAutoRefresh(!AppSettings.autoRefresh)
        autoRefresh = AppSettings.autoRefresh
    }

    /**
     * 供 UI 触发：检测跑在 viewModelScope 上，不随页面（Compose 组合）销毁而取消。
     * 旧实现由首页的 rememberCoroutineScope 启动，离开首页时协程被取消，
     * awaitAll() 抛取消异常并跳过 running=false，界面就永远停在「正在检测」。
     */
    fun launchRun() {
        viewModelScope.launch { runAll() }
    }

    suspend fun runAll() {
        if (running) return
        running = true
        val started = System.currentTimeMillis()
        roundDone = 0
        roundOk = 0
        roundSlow = 0
        roundWarn = 0
        roundDown = 0
        publishSnapshot()
        try {
            val gate = Semaphore(AppSettings.concurrency)
            if (!AppSettings.autoRefresh) {
                // 手动重测：清成“检测中”，卡片条会过渡回灰色等宽
                probes = GitHubSites.all.associate { site ->
                    val prev = probes[site.host]
                    site.host to Probe(site.host, Status.CHECKING).copy(history = prev?.history ?: emptyList())
                }
            }
            val jobs = GitHubSites.all.map { site ->
                viewModelScope.async {
                    gate.withPermit {
                        val prev = probes[site.host]
                        val result = Prober.check(site.host, site.path, AppSettings.timeoutSec * 1000)
                        val history = ((prev?.history ?: emptyList()) + (result.totalMs ?: -1L))
                            .filter { it >= 0 }
                            .takeLast(12)
                        probes = probes + (site.host to result.copy(history = history))
                        publishSnapshot()
                        when (result.status) {
                            Status.OK -> roundOk += 1
                            Status.SLOW -> roundSlow += 1
                            Status.ERROR -> roundWarn += 1
                            Status.DOWN -> roundDown += 1
                            else -> Unit
                        }
                        roundDone += 1
                    }
                }
            }
            jobs.awaitAll()
            round += 1
            lastRoundMs = System.currentTimeMillis() - started
            lastRunAt = System.currentTimeMillis()
            lastFinishedAt = lastRunAt
            publishSnapshot()
        } finally {
            running = false
            publishSnapshot()
        }
    }

    companion object {
        /** 每轮结束后的冷却，避免 30 个域名被连续重测导致结果互相干扰。 */
        private const val COOLDOWN_MS = 12_000L
    }
}