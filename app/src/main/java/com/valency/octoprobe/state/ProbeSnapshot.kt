package com.valency.octoprobe.state

import android.content.Context
import android.net.Uri
import com.valency.octoprobe.data.GitHubSites
import com.valency.octoprobe.net.Probe
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 检测结果快照：导出 JSON 与 ContentProvider 共用同一份数据。
 *
 * 进程内缓存最新 JSON，同时落盘到 filesDir/last_probe.json，
 * 这样进程被系统回收后（Provider 查询按需拉起进程）仍能读到上一轮结果。
 */
object ProbeSnapshot {
    const val AUTHORITY = "com.valency.octoprobe.probes"
    const val SCHEMA = 1
    private const val FILE_NAME = "last_probe.json"

    private val notifyUri: Uri = Uri.parse("content://$AUTHORITY/probes")

    @Volatile
    private var cached: String? = null

    fun publish(
        context: Context?,
        probes: Map<String, Probe>,
        running: Boolean,
        round: Int,
        lastRunAt: Long,
        lastRoundMs: Long,
        ok: Int,
        slow: Int,
        error: Int,
        down: Int,
    ) {
        val json = build(context, probes, running, round, lastRunAt, lastRoundMs, ok, slow, error, down)
        cached = json
        if (context != null) {
            runCatching { File(context.filesDir, FILE_NAME).writeText(json) }
            runCatching { context.contentResolver.notifyChange(notifyUri, null) }
        }
    }

    /** 当前快照：有内存缓存用缓存，否则读上次落盘；都没有就返回空结构。 */
    fun readJson(context: Context): String {
        cached?.let { return it }
        val fromFile = runCatching { File(context.filesDir, FILE_NAME).readText() }.getOrNull()
        if (!fromFile.isNullOrBlank()) {
            cached = fromFile
            return fromFile
        }
        return build(context, emptyMap(), false, 0, 0L, 0L, 0, 0, 0, 0)
    }

    private fun build(
        context: Context?,
        probes: Map<String, Probe>,
        running: Boolean,
        round: Int,
        lastRunAt: Long,
        lastRoundMs: Long,
        ok: Int,
        slow: Int,
        error: Int,
        down: Int,
    ): String {
        val root = JSONObject()
        root.put("app", "OctoProbe")
        root.put("version", versionName(context))
        root.put("schema", SCHEMA)
        root.put("round", round)
        root.put("running", running)
        root.put("lastRunAt", lastRunAt)
        root.put("lastRoundMs", lastRoundMs)
        root.put("summary", JSONObject().apply {
            put("ok", ok)
            put("slow", slow)
            put("error", error)
            put("down", down)
        })
        val sites = JSONArray()
        for (site in GitHubSites.all) {
            val row = JSONObject()
            row.put("host", site.host)
            row.put("name", context?.let { runCatching { it.getString(site.titleRes) }.getOrNull() } ?: site.host)
            row.put("category", site.category.name)
            row.put("url", "https://${site.host}${site.path}")
            val p = probes[site.host]
            row.put("status", p?.status?.name ?: "UNKNOWN")
            row.put("dnsMs", p?.dnsMs ?: JSONObject.NULL)
            row.put("tcpMs", p?.tcpMs ?: JSONObject.NULL)
            row.put("tlsMs", p?.tlsMs ?: JSONObject.NULL)
            row.put("httpMs", p?.httpMs ?: JSONObject.NULL)
            row.put("totalMs", p?.totalMs ?: JSONObject.NULL)
            row.put("code", p?.code ?: JSONObject.NULL)
            row.put("ip", p?.ip ?: JSONObject.NULL)
            row.put("error", p?.error ?: JSONObject.NULL)
            row.put("at", p?.at ?: 0L)
            row.put("history", JSONArray().apply { (p?.history ?: emptyList()).forEach { put(it) } })
            sites.put(row)
        }
        root.put("sites", sites)
        return root.toString()
    }

    private fun versionName(context: Context?): String {
        if (context == null) return ""
        return runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        }.getOrDefault("")
    }
}