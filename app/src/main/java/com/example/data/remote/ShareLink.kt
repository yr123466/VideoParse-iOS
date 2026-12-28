package com.example.data.remote

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Keep the original query encoding. Never pass the caption to a resolver. */
internal object ShareLink {
    private val token = Regex("""https?://[^\s\p{Z}\p{Cc}\p{Cf}，。！？；、：”“‘’《》【】（）<>"\u3400-\u9fff]+""", RegexOption.IGNORE_CASE)

    fun first(text: String): String? = token.findAll(text).mapNotNull { match ->
        val raw = match.value.trimEnd('.', ',', '!', ';', '\'', ']', '}').let {
            if (it.endsWith(')') && '(' !in it) it.trimEnd(')') else it
        }
        val uri = raw.toHttpUrlOrNull() ?: return@mapNotNull null
        if (uri.username.isNotEmpty() || uri.password.isNotEmpty() || !uri.host.contains('.')
            || uri.host.endsWith('.') || '\\' in raw) return@mapNotNull null
        uri.scheme + raw.substring(raw.indexOf(':'))
    }.firstOrNull()
}
