package com.example.data.remote

import com.example.data.model.ParseData
import com.example.data.model.ParseResponse
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import kotlinx.coroutines.CancellationException

class ShareLinkTest {
    @Test fun fourFormsAcrossFourPlatforms() {
        val links = listOf("x.com/user/status/123", "x.com/i/status/456?s=46",
            "twitter.com/test/status/789", "x.com/xyz/status/987/video/1",
            "xhslink.com/o/abc", "xhslink.com/o/XyZ", "xiaohongshu.com/explore/a?xsec_token=a%2Fb%3D&source=b",
            "v.kuaishou.com/abc", "v.kuaishou.com/Qrs", "www.kuaishou.com/short-video/012", "v.douyin.com/aBc/")
        for (path in links) {
            val url = "https://$path"
            for (suffix in listOf("", " 快来看看", "，快来看看", "。")) {
                val got = ShareLink.first("分享 $url$suffix")
                assertEquals(url, got)
                if (path.contains("/status/") || path.contains("xhslink") || path.contains("xiaohongshu"))
                    assertNotNull(OpenMedia.route(got!!))
            }
        }
    }

    @Test fun unsafeOrMissingLink() {
        for (input in listOf("纯文字", "https://exam", "https://user:pass@example.org/a", "http:/example.org", "   "))
            assertNull(ShareLink.first(input))
        assertEquals("https://x.com/i/status/123", ShareLink.first("（https://x.com/i/status/123） https://example.org"))
        assertEquals("https://a.com/x?a=b%2C%20c&sig=abc==", ShareLink.first("https://a.com/x?a=b%2C%20c&sig=abc==！"))
    }

    @Test fun badTransportAndRestrictedResponses() {
        val ok = ParseResponse(200, data=ParseData(url="https://example.org/live.mp4"))
        for (bad in listOf("http://example.org/a", "https://user:pass@example.org/a", "not-a-url"))
            assertSame(ok, OpenMedia.resolve({ ParseResponse(200,data=ParseData(url=bad)) }, { ok }))
        for (code in listOf(401,402,403,429,451))
            assertThrows(OpenMedia.Restricted::class.java) { OpenMedia.resolve({ ParseResponse(code) }, { fail(); ok }) }
        assertThrows(OpenMedia.Restricted::class.java) { OpenMedia.resolve({ throw IOException("需要验证码") }, { fail(); ok }) }
        assertThrows(CancellationException::class.java) { OpenMedia.resolve({ throw CancellationException() }, { fail(); ok }) }
    }
}
