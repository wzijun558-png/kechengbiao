package com.coursetable.app.util

import java.io.File
import java.security.MessageDigest

/** 支持老清单的 MD5，同时新正式发布优先验证 SHA-256 和文件字节数。 */
object ArtifactIntegrity {
    fun verify(file: File, size: Long, sha256: String, md5: String): String? {
        return try {
            if (!file.isFile) return "下载文件不存在"
            if (size > 0 && file.length() != size) return "文件大小不一致"
            if (sha256.isNotBlank() && !digest(file,"SHA-256").equals(sha256.trim(),true))
                return "SHA-256 不一致"
            if (md5.isNotBlank() && !digest(file,"MD5").equals(md5.trim(),true))
                return "MD5 不一致"
            null
        } catch (e: Exception) { "文件无法校验" }
    }

    private fun digest(file: File, type: String): String {
        val md=MessageDigest.getInstance(type)
        file.inputStream().use { input ->
            val buf=ByteArray(8192)
            while (true) {
                val n=input.read(buf)
                if(n<0) break
                md.update(buf,0,n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
}
