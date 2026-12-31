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
}
