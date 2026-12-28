package com.coursetable.app.engine

import java.security.MessageDigest

/** 仅为彩蛋而非账号认证。公开源码的客户端主题不能真正阻止有意修改 App。 */
enum class ThemeChoice(val label: String) {
    DEFAULT("晴空蓝 · 默认"),
    LILAC("月雾紫"),
    MINT("翡翠绿"),
    ROSE("花庭粉"),
    AMBER("暖阳金"),
    JILONG("霁珑 · 星辰图书馆");

    companion object {
        fun available(unlocked: Boolean) = values().filter { unlocked || it != JILONG }

        fun restore(saved: String?, legacyPurple: Boolean, unlocked: Boolean): ThemeChoice {
            val chosen = values().firstOrNull { it.name == saved } ?: if (legacyPurple) LILAC else DEFAULT
            return if (chosen == JILONG && !unlocked) LILAC else chosen
        }

        private const val EGG_HASH = "569eb161504b925bf3b940cfbc856fddcda54fe29dccddab1d5acffab5edcc0b"
        fun acceptsKey(input: String): Boolean {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.trim().toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }
            return hex == EGG_HASH
        }
    }
}
