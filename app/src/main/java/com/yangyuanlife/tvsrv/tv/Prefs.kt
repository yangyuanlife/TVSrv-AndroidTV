package com.yangyuanlife.tvsrv.tv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SavedAccount(
    val server: String,
    val username: String,
    val token: String,
    val isAdmin: Boolean,
    val password: String = ""
)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("tvsrv_tv", Context.MODE_PRIVATE)

    fun accounts(): List<SavedAccount> {
        val raw = sp.getString("accounts", "[]").orEmpty()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SavedAccount(
                    server = o.optString("server"),
                    username = o.optString("username"),
                    token = o.optString("token"),
                    isAdmin = o.optBoolean("isAdmin"),
                    password = o.optString("password")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveAccount(account: SavedAccount) {
        val list = accounts().filter {
            !(it.server.equals(account.server, true) && it.username.equals(account.username, true))
        }.toMutableList()
        list.add(0, account)
        writeAccounts(list)
    }

    fun removeAccount(server: String, username: String) {
        writeAccounts(accounts().filter {
            !(it.server.equals(server, true) && it.username.equals(username, true))
        })
    }

    fun savedPassword(server: String, username: String): String =
        accounts().firstOrNull {
            it.server.equals(server, true) && it.username.equals(username, true)
        }?.password.orEmpty()

    fun clearAllPasswords() {
        writeAccounts(accounts().map { it.copy(password = "") })
    }

    private fun writeAccounts(list: List<SavedAccount>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("server", it.server)
                    .put("username", it.username)
                    .put("token", it.token)
                    .put("isAdmin", it.isAdmin)
                    .put("password", it.password)
            )
        }
        sp.edit().putString("accounts", arr.toString()).apply()
    }

    fun activeAccount(): SavedAccount? {
        val server = sp.getString("activeServer", "") ?: ""
        val username = sp.getString("activeUser", "") ?: ""
        if (server.isBlank() || username.isBlank()) return null
        return accounts().firstOrNull {
            it.server.equals(server, true) && it.username.equals(username, true)
        }
    }

    fun setActive(account: SavedAccount?) {
        if (account == null) {
            sp.edit().remove("activeServer").remove("activeUser").apply()
        } else {
            sp.edit().putString("activeServer", account.server)
                .putString("activeUser", account.username).apply()
        }
    }

    fun lastServer(): String = sp.getString("lastServer", "").orEmpty()

    fun rememberServer(server: String) {
        sp.edit().putString("lastServer", server.trimEnd('/')).apply()
    }

    // ---- 本地播放历史（按服务端+账号隔离，只存本机，不上传服务端） ----
    private fun historyKey(server: String, username: String) = "history|$server|$username"

    fun history(server: String, username: String): List<Progress> {
        val raw = sp.getString(historyKey(server, username), "[]").orEmpty()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Progress(
                    categoryId = o.optString("categoryId"),
                    seriesId = o.optString("seriesId"),
                    seriesName = o.optString("seriesName"),
                    episodeLabel = o.optString("episodeLabel"),
                    position = o.optDouble("position", 0.0),
                    duration = o.optDouble("duration", 0.0),
                    updatedAt = o.optString("updatedAt")
                )
            }.sortedByDescending { it.updatedAt.toLongOrNull() ?: 0L }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveProgress(server: String, username: String, rec: Progress) {
        if (rec.seriesId.isBlank() || rec.episodeLabel.isBlank()) return
        val key = rec.seriesId + "|" + rec.episodeLabel
        val list = history(server, username)
            .filter { (it.seriesId + "|" + it.episodeLabel) != key }
            .toMutableList()
        list.add(0, rec.copy(updatedAt = System.currentTimeMillis().toString()))
        writeHistory(server, username, list.take(200))
    }

    fun deleteProgress(server: String, username: String, rec: Progress) {
        val key = rec.seriesId + "|" + rec.episodeLabel
        writeHistory(server, username, history(server, username).filter {
            (it.seriesId + "|" + it.episodeLabel) != key
        })
    }

    /** 删除剧集或选集后清理本机播放历史；episodeLabel 为空则清理该剧集全部记录。 */
    fun deleteProgressForSeries(
        server: String,
        username: String,
        seriesId: String,
        episodeLabel: String? = null
    ) {
        writeHistory(server, username, history(server, username).filter {
            !(it.seriesId == seriesId && (episodeLabel == null || it.episodeLabel == episodeLabel))
        })
    }

    fun clearHistory(server: String, username: String) {
        sp.edit().remove(historyKey(server, username)).apply()
    }

    private fun writeHistory(server: String, username: String, list: List<Progress>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("categoryId", it.categoryId)
                    .put("seriesId", it.seriesId)
                    .put("seriesName", it.seriesName)
                    .put("episodeLabel", it.episodeLabel)
                    .put("position", it.position)
                    .put("duration", it.duration)
                    .put("updatedAt", it.updatedAt)
            )
        }
        sp.edit().putString(historyKey(server, username), arr.toString()).apply()
    }

    // ---- 排序（本机偏好）与服务端评分的本机缓存（仅离线兜底，写入以服务端为准） ----
    private fun ratingsKey(server: String, username: String) = "ratings|$server|$username"

    fun ratings(server: String, username: String): Map<String, Int> {
        val raw = sp.getString(ratingsKey(server, username), "{}").orEmpty()
        return try {
            val obj = JSONObject(raw)
            (0 until obj.length()).associate { i ->
                val key = obj.names()?.getString(i).orEmpty()
                key to obj.optInt(key, 0)
            }.filterValues { it in 1..5 }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /** 全量覆盖本机评分缓存；服务端返回的最新评分是唯一数据源。 */
    fun cacheRatings(server: String, username: String, map: Map<String, Int>) {
        val obj = JSONObject()
        map.filter { it.key.isNotBlank() && it.value in 1..5 }.forEach { (k, v) -> obj.put(k, v) }
        sp.edit().putString(ratingsKey(server, username), obj.toString()).apply()
    }

    fun sortMode(server: String, username: String): String =
        sp.getString("sort|$server|$username", "default").orEmpty().ifBlank { "default" }

    fun saveSortMode(server: String, username: String, mode: String) {
        sp.edit().putString("sort|$server|$username", mode).apply()
    }

    /** 分类封面版面：portrait（竖版）| wide（横版，一行 3 个）| square（方块，一行 4 个） */
    fun coverLayout(server: String, username: String): String =
        sp.getString("layout|$server|$username", "portrait").orEmpty()
            .takeIf { it in setOf("portrait", "wide", "square") } ?: "portrait"

    fun saveCoverLayout(server: String, username: String, layout: String) {
        sp.edit().putString("layout|$server|$username", layout).apply()
    }

    // ---- 播放器画质增强与解码模式（全局，仅存本机） ----
    // 默认关闭：老电视叠加实时 GL 特效容易掉帧或干扰首帧回调；用户可在控制条手动开启
    fun enhanceLevel(): Int {
        if (!sp.getBoolean("enhanceDefaultOffMigrated", false)) {
            sp.edit()
                .putInt("enhanceLevel", 0)
                .putBoolean("enhanceDefaultOffMigrated", true)
                .apply()
            return 0
        }
        return sp.getInt("enhanceLevel", 0).coerceIn(0, 3)
    }

    fun saveEnhanceLevel(level: Int) {
        sp.edit().putInt("enhanceLevel", level.coerceIn(0, 3)).apply()
    }

    fun decoderMode(): String =
        sp.getString("decoderMode", "AUTO").orEmpty().ifBlank { "AUTO" }

    fun saveDecoderMode(mode: String) {
        sp.edit().putString("decoderMode", mode).apply()
    }
}
