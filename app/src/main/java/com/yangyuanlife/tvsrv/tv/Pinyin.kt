package com.yangyuanlife.tvsrv.tv

import android.icu.text.Transliterator
import java.text.Normalizer

/**
 * 本地拼音首字母索引：基于 Android 自带 ICU 的 Han-Latin 转写，无需额外依赖或联网。
 * 例如「GTA罪城-EP01」→ 原义 gta罪城-ep01，首字母 gtazcep01，纯汉字首字母 zc，全拼 zuicheng。
 * 逐字缓存，剧集库较大时也只计算一次。
 */
object Pinyin {
    data class Keys(
        val raw: String,
        val initials: String,
        val hanInitials: String,
        val pinyin: String
    )

    private val charPinyin = HashMap<Char, String>()
    private var transliterator: Transliterator? = null
    private var initialized = false

    @Synchronized
    private fun translit(): Transliterator? {
        if (!initialized) {
            initialized = true
            try {
                transliterator = Transliterator.getInstance("Han-Latin")
            } catch (_: Exception) {
                transliterator = null
            }
        }
        return transliterator
    }

    private fun stripMarks(input: String): String {
        val nfd = Normalizer.normalize(input, Normalizer.Form.NFD)
        val sb = StringBuilder()
        for (ch in nfd) {
            val type = Character.getType(ch).toByte()
            if (type != Character.NON_SPACING_MARK &&
                type != Character.ENCLOSING_MARK &&
                type != Character.COMBINING_SPACING_MARK
            ) {
                sb.append(ch)
            }
        }
        return sb.toString().lowercase()
    }

    private fun isHan(ch: Char): Boolean =
        ch in '\u3400'..'\u4DBF' || ch in '\u4E00'..'\u9FFF' || ch in '\uF900'..'\uFAFF'

    @Synchronized
    private fun pinyinOf(ch: Char): String {
        charPinyin[ch]?.let { return it }
        val t = translit()
        val result = if (t != null && isHan(ch)) {
            try {
                stripMarks(t.transliterate(ch.toString())).filter { it in 'a'..'z' }
            } catch (_: Exception) {
                ""
            }
        } else ""
        charPinyin[ch] = result
        return result
    }

    fun keys(text: String): Keys {
        val raw = StringBuilder()
        val initials = StringBuilder()
        val hanInitials = StringBuilder()
        val pinyin = StringBuilder()
        for (ch in text) {
            val lower = ch.lowercaseChar()
            raw.append(lower)
            if (lower in 'a'..'z' || lower in '0'..'9') initials.append(lower)
            if (isHan(ch)) {
                val py = pinyinOf(ch)
                if (py.isNotEmpty()) {
                    initials.append(py[0])
                    hanInitials.append(py[0])
                    pinyin.append(py)
                }
            }
        }
        return Keys(raw.toString(), initials.toString(), hanInitials.toString(), pinyin.toString())
    }

    fun matches(query: String, keys: Keys, extra: String = ""): Boolean {
        if (query.isBlank()) return true
        val q = query.lowercase().filter { !it.isWhitespace() }
        if (q.isEmpty()) return true
        return keys.raw.contains(q) ||
            keys.initials.contains(q) ||
            keys.hanInitials.contains(q) ||
            keys.pinyin.contains(q) ||
            extra.lowercase().contains(q)
    }
}
