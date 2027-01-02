package com.yangyuanlife.tvsrv.tv

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class Category(
    val id: String,
    val name: String,
    val seriesCount: Int,
    val episodeCount: Int
)

data class Episode(
    val label: String,
    val fileName: String,
    val url: String,
    val isRange: Boolean,
    /** 服务端已生成的 TV 兼容版地址；非空时电视端自动播此地址，Web/PC 仍播原始 url */
    val tvUrl: String = ""
) {
    // 服务端旧版本可能返回 "tvUrl": null（安卓端 optString 会把它读成 "null" 字符串，
    // 曾导致 v1.4.4 全部视频播不了）；兜底校验 tvUrl 必须是 http 地址才采用
    val playUrl: String
        get() = if (tvUrl.startsWith("http")) tvUrl else url
}

data class Series(
    val id: String,
    val name: String,
    val folderName: String,
    val plot: String,
    val year: String,
    val genre: String,
    val categoryId: String,
    val categoryName: String,
    val picUrl: String,
    val remarks: String,
    val updatedAt: Long = 0L,
    val episodeCount: Int,
    val kind: String = "series",
    val metaPath: String = "",
    val episodes: List<Episode>
)

data class DeletePreview(
    val name: String,
    val fileCount: Int,
    val totalBytes: Long,
    val files: List<String> = emptyList()
)

data class Progress(
    val categoryId: String,
    val seriesId: String,
    val seriesName: String,
    val episodeLabel: String,
    val position: Double = 0.0,
    val duration: Double = 0.0,
    val updatedAt: String = ""
)

data class LoginResult(
    val token: String,
    val username: String,
    val isAdmin: Boolean
)

class ApiException(message: String) : Exception(message)

class TvApi(private val baseUrl: String, private val token: String = "") {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun endpoint(path: String): String = baseUrl.trimEnd('/') + path

    fun ping(): Boolean {
        val req = Request.Builder().url(endpoint("/api/ping")).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw ApiException("服务不可达：${resp.code}")
            val obj = JSONObject(resp.body?.string().orEmpty())
            return obj.optBoolean("ok") && obj.optString("name") == "TVSrv"
        }
    }

    fun login(username: String, password: String): LoginResult {
        val body = JSONObject()
            .put("username", username)
            .put("password", password)
        val obj = request("/api/auth/login", "POST", body)
        return LoginResult(
            token = obj.getString("token"),
            username = obj.optString("username", username),
            isAdmin = obj.optBoolean("isAdmin")
        )
    }

    fun me(): Boolean {
        val obj = request("/api/auth/me")
        return obj.optString("username").isNotBlank()
    }

    fun categories(): List<Category> {
        val arr = requestArray("/api/categories")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Category(
                id = o.optString("id"),
                name = o.optString("name"),
                seriesCount = o.optInt("seriesCount"),
                episodeCount = o.optInt("episodeCount")
            )
        }
    }

    fun library(categoryId: String? = null): List<Series> {
        val path = if (categoryId.isNullOrBlank()) "/api/library" else "/api/library?category=$categoryId"
        val arr = requestArray(path)
        return (0 until arr.length()).map { i -> parseSeries(arr.getJSONObject(i)) }
    }

    fun history(): List<Progress> {
        val arr = requestArray("/api/history")
        return (0 until arr.length()).map { i ->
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
        }
    }

    fun saveProgress(rec: Progress) {
        val body = JSONObject()
            .put("categoryId", rec.categoryId)
            .put("seriesId", rec.seriesId)
            .put("seriesName", rec.seriesName)
            .put("episodeLabel", rec.episodeLabel)
            .put("position", rec.position)
            .put("duration", rec.duration)
        request("/api/history", "POST", body)
    }

    /** 评分按服务端账号持久化，与 Web 端共享；返回 seriesId -> 1..5 星。 */
    fun ratings(): Map<String, Int> = parseRatings(request("/api/ratings"))

    fun setRating(seriesId: String, stars: Int): Map<String, Int> {
        val body = JSONObject()
            .put("seriesId", seriesId)
            .put("stars", stars)
        val obj = request("/api/ratings", "POST", body)
        return if (obj.has("ratings")) parseRatings(obj.getJSONObject("ratings"))
        else (if (stars in 1..5) mapOf(seriesId to stars) else emptyMap())
    }

    private fun parseRatings(obj: JSONObject): Map<String, Int> =
        (0 until obj.length()).mapNotNull { i ->
            val key = obj.names()?.getString(i) ?: return@mapNotNull null
            val stars = obj.optInt(key, 0)
            if (stars in 1..5) key to stars else null
        }.toMap()

    private fun deleteBase(series: Series): JSONObject = JSONObject()
        .put("categoryId", series.categoryId)
        .put("metaPath", series.metaPath.ifBlank { series.folderName })
        .put("folderName", series.folderName)

    fun deleteSeriesPreview(series: Series): DeletePreview {
        val o = request("/api/series/delete/preview", "POST", deleteBase(series))
        return DeletePreview(
            name = o.optString("name"),
            fileCount = o.optInt("fileCount"),
            totalBytes = o.optLong("totalBytes")
        )
    }

    fun deleteEpisodePreview(series: Series, ep: Episode): DeletePreview {
        val body = deleteBase(series)
            .put("episodeFile", ep.fileName)
            .put("episodeLabel", ep.label)
        val o = request("/api/episode/delete/preview", "POST", body)
        return DeletePreview(
            name = o.optString("name"),
            fileCount = o.optInt("fileCount"),
            totalBytes = o.optLong("totalBytes")
        )
    }

    fun deleteSeries(series: Series): String =
        request("/api/series", "DELETE", deleteBase(series)).optString("message", "已删除")

    fun deleteEpisode(series: Series, ep: Episode): String {
        val body = deleteBase(series)
            .put("episodeFile", ep.fileName)
            .put("episodeLabel", ep.label)
        return request("/api/episode", "DELETE", body).optString("message", "已删除选集")
    }

    private fun request(path: String, method: String = "GET", body: JSONObject? = null): JSONObject {
        val text = rawRequest(path, method, body)
        return JSONObject(text)
    }

    private fun requestArray(path: String, method: String = "GET", body: JSONObject? = null): JSONArray {
        val text = rawRequest(path, method, body)
        return JSONArray(text)
    }

    private fun rawRequest(path: String, method: String, body: JSONObject?): String {
        val builder = Request.Builder().url(endpoint(path))
        if (token.isNotBlank()) builder.header("Authorization", "Bearer $token")
        val payload = body?.toString()?.toRequestBody(jsonType)
        builder.method(method, payload)
        client.newCall(builder.build()).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = try {
                    JSONObject(text).optString("error")
                } catch (_: Exception) {
                    ""
                }
                throw ApiException(msg.ifBlank { "请求失败（${resp.code}）" })
            }
            return text
        }
    }

    private fun parseSeries(o: JSONObject): Series {
        val eps = o.optJSONArray("episodes") ?: JSONArray()
        val list = (0 until eps.length()).map { i ->
            val e = eps.getJSONObject(i)
            Episode(
                label = e.optString("label"),
                fileName = e.optString("fileName"),
                url = e.optString("url"),
                isRange = e.optBoolean("isRange"),
                tvUrl = if (e.isNull("tvUrl")) "" else e.optString("tvUrl")
            )
        }
        return Series(
            id = o.optString("id"),
            name = o.optString("name"),
            folderName = o.optString("folderName"),
            plot = o.optString("plot"),
            year = o.optString("year"),
            genre = o.optString("genre"),
            categoryId = o.optString("categoryId"),
            categoryName = o.optString("categoryName"),
            picUrl = o.optString("picUrl"),
            remarks = o.optString("remarks"),
            updatedAt = o.optLong("updatedAt", 0L),
            episodeCount = o.optInt("episodeCount"),
            kind = o.optString("kind", "series"),
            metaPath = o.optString("metaPath"),
            episodes = list
        )
    }
}
