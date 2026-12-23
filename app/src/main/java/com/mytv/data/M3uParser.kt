package com.mytv.data

data class Channel(
    val name: String,
    val url: String,
    val logo: String?,
    val group: String,
    val userAgent: String? = null,
    val tvgId: String? = null,
    val number: Int? = null,
)

object M3uParser {
    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")

    fun parse(text: String, defaultGroup: String = "Altri"): List<Channel> {
        val result = mutableListOf<Channel>()
        var pending: Channel? = null
        for (raw in text.lineSequence()) {
            val line = raw.trim().removePrefix("﻿")
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = attrRegex.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    val name = line.replace(attrRegex, "").substringAfter(',', "").trim()
                        .ifEmpty { attrs["tvg-name"].orEmpty() }
                        .ifEmpty { "Canale" }
                    pending = Channel(
                        name = name,
                        url = "",
                        logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() },
                        group = attrs["group-title"]?.takeIf { it.isNotBlank() } ?: defaultGroup,
                        userAgent = attrs["http-user-agent"]?.takeIf { it.isNotBlank() },
                        tvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() },
                        number = attrs["tvg-chno"]?.trim()?.toIntOrNull()?.takeIf { it > 0 },
                    )
                }
                line.startsWith("#EXTVLCOPT:http-user-agent=", ignoreCase = true) -> {
                    val ua = line.substringAfter('=').trim()
                    pending = pending?.copy(userAgent = ua.ifEmpty { null })
                }
                line.startsWith("#") -> Unit
                else -> {
                    val p = pending
                    if (p != null && (line.startsWith("http://") || line.startsWith("https://"))) {
                        result += p.copy(url = line)
                    }
                    pending = null
                }
            }
        }
        return result
    }
}
