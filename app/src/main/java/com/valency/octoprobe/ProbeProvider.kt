package com.valency.octoprobe

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import com.valency.octoprobe.state.AppSettings
import com.valency.octoprobe.state.ProbeSnapshot
import org.json.JSONArray
import org.json.JSONObject

/**
 * 只读 ContentProvider：把最新一轮检测结果暴露给本机其他应用 / adb shell。
 *
 * 端点（Authority = com.valency.octoprobe.probes）：
 *  - /probes        每个站点一行
 *  - /probes/<host> 单个站点
 *  - /meta          轮次、汇总、时间
 *  - /json          整份 JSON（单列 json）
 *
 * 是否启用由设置页的「数据接口」开关决定，关闭时查询抛 SecurityException。
 */
class ProbeProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? = when (uri.pathSegments.firstOrNull()) {
        "json" -> "application/json"
        "probes" -> if (uri.pathSegments.size >= 2) PROBE_ITEM_TYPE else PROBE_DIR_TYPE
        "meta" -> META_TYPE
        else -> null
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        if (!AppSettings.apiEnabled) {
            throw SecurityException("OctoProbe data API is turned off in app settings")
        }
        val ctx = context ?: throw IllegalStateException("Provider has no context")
        val root = runCatching { JSONObject(ProbeSnapshot.readJson(ctx)) }.getOrDefault(JSONObject())

        return when (uri.pathSegments.firstOrNull()) {
            "meta" -> metaCursor(root, projection)
            "json" -> jsonCursor(root.toString(), projection)
            "probes" -> {
                val host = uri.pathSegments.getOrNull(1)
                if (host == null) probesCursor(root.optJSONArray("sites"), null, projection)
                else probesCursor(root.optJSONArray("sites"), host, projection)
            }
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }

    private fun metaCursor(root: JSONObject, projection: Array<out String>?): Cursor {
        val summary = root.optJSONObject("summary") ?: JSONObject()
        val values = mapOf<String, Any?>(
            "app" to root.optString("app"),
            "version" to root.optString("version"),
            "schema" to root.optInt("schema"),
            "round" to root.optInt("round"),
            "running" to if (root.optBoolean("running")) 1 else 0,
            "last_run_at" to root.optLong("lastRunAt"),
            "last_round_ms" to root.optLong("lastRoundMs"),
            "ok" to summary.optInt("ok"),
            "slow" to summary.optInt("slow"),
            "error" to summary.optInt("error"),
            "down" to summary.optInt("down"),
        )
        val cols = projection?.toList() ?: META_COLUMNS
        val cursor = MatrixCursor(cols.toTypedArray(), 1)
        cursor.addRow(cols.map { values[it] }.toTypedArray())
        return cursor
    }

    private fun jsonCursor(json: String, projection: Array<out String>?): Cursor {
        val cols = projection?.toList() ?: listOf("json")
        val cursor = MatrixCursor(cols.toTypedArray(), 1)
        cursor.addRow(cols.map { if (it == "json") json else null }.toTypedArray())
        return cursor
    }

    private fun probesCursor(sites: JSONArray?, host: String?, projection: Array<out String>?): Cursor {
        val cols = projection?.toList() ?: PROBE_COLUMNS
        val cursor = MatrixCursor(cols.toTypedArray(), sites?.length() ?: 0)
        if (sites == null) return cursor
        for (i in 0 until sites.length()) {
            val site = sites.optJSONObject(i) ?: continue
            if (host != null && site.optString("host") != host) continue
            val values = mapOf<String, Any?>(
                "host" to site.optString("host"),
                "name" to site.optString("name"),
                "category" to site.optString("category"),
                "url" to site.optString("url"),
                "status" to site.optString("status"),
                "dns_ms" to site.optLongOrNull("dnsMs"),
                "tcp_ms" to site.optLongOrNull("tcpMs"),
                "tls_ms" to site.optLongOrNull("tlsMs"),
                "http_ms" to site.optLongOrNull("httpMs"),
                "total_ms" to site.optLongOrNull("totalMs"),
                "code" to site.optIntOrNull("code"),
                "ip" to site.optStringOrNull("ip"),
                "error" to site.optStringOrNull("error"),
                "at" to site.optLong("at"),
                "history" to (site.optJSONArray("history")?.toString() ?: "[]"),
            )
            cursor.addRow(cols.map { values[it] }.toTypedArray())
        }
        return cursor
    }

    private fun JSONObject.optLongOrNull(name: String): Long? =
        if (isNull(name)) null else runCatching { getLong(name) }.getOrNull()

    private fun JSONObject.optIntOrNull(name: String): Int? =
        if (isNull(name)) null else runCatching { getInt(name) }.getOrNull()

    private fun JSONObject.optStringOrNull(name: String): String? =
        if (isNull(name) || !has(name)) null else optString(name)

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("OctoProbe data API is read-only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("OctoProbe data API is read-only")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException("OctoProbe data API is read-only")

    companion object {
        private const val PROBE_DIR_TYPE = "vnd.android.cursor.dir/vnd.com.valency.octoprobe.probe"
        private const val PROBE_ITEM_TYPE = "vnd.android.cursor.item/vnd.com.valency.octoprobe.probe"
        private const val META_TYPE = "vnd.android.cursor.item/vnd.com.valency.octoprobe.meta"

        private val PROBE_COLUMNS = listOf(
            "host", "name", "category", "url", "status",
            "dns_ms", "tcp_ms", "tls_ms", "http_ms", "total_ms",
            "code", "ip", "error", "at", "history",
        )
        private val META_COLUMNS = listOf(
            "app", "version", "schema", "round", "running",
            "last_run_at", "last_round_ms", "ok", "slow", "error", "down",
        )
    }
}