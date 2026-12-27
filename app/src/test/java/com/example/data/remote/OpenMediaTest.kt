package com.example.data.remote
import com.example.data.model.ParseData
import com.example.data.model.ParseResponse
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class OpenMediaTest {
    @Test fun fallbacks() {
        val x=OpenMedia.route("https://x.com/example/status/123?s=46")!!
        assertEquals("/2/status/123",x.endpoint.encodedPath)
        assertNull(OpenMedia.route("https://evilx.com/example/status/123"))
        val root=JSONObject("""{"code":200,"status":{"id":"123","media":{"videos":[{"formats":[{"container":"mp4","bitrate":64000,"url":"https://video.twimg.com/low.mp4"},{"container":"mp4","bitrate":128000,"url":"https://video.twimg.com/high.mp4"},{"container":"m3u8","url":"https://video.twimg.com/wrong.m3u8"}]}]}}}""")
        val backup=x.normalize(root)!!
        assertEquals("https://video.twimg.com/high.mp4",backup.data?.url)
        assertEquals(2,backup.data?.videoBackup?.size)
        assertSame(backup,OpenMedia.resolve({throw java.io.IOException()},{backup}))
        assertSame(backup,OpenMedia.resolve({ParseResponse(200,data=ParseData(cover="https://example.org/cover"))},{backup}))
        assertSame(backup,OpenMedia.resolve({backup},{error("must not run")}))
        val red=OpenMedia.route("https://xhslink.com/o/abc")!!
        val result=red.normalize(JSONObject("""{"code":200,"data":{"images":["https://image.xhscdn.com/1","https://evil.example/img"],"live_photo":[{"image":"https://image.xhscdn.com/1","video":"http://video.xhscdn.com/movie"}]}}"""))
        assertEquals(1,result?.data?.images?.size)
        assertEquals("https://video.xhscdn.com/movie",result?.data?.livePhoto?.first()?.video)
    }
    @Test fun multipleLiveClipsAndFailures() {
        val red=OpenMedia.route("https://xhslink.com/o/demo")!!
        val a="https://i.xhscdn.com/a"
        val b="https://i.xhscdn.com/b"
        val c="https://i.xhscdn.com/c"
        val result=red.normalize(JSONObject("""{"code":200,"data":{"images":["$a","$b","$c"],"live_photo":[{"image":"$a","video":"https://v.xhscdn.com/one"},{"image":"$c","video":"https://v.xhscdn.com/two"}]}}"""))!!
        assertEquals("live",result.data?.type)
        assertEquals(3,result.data?.extractAllImages()?.size)
        assertEquals(listOf("实况 · 第 1 张","实况 · 第 3 张"),result.data?.videoBackup?.map { it.label })
        assertNull(result.data?.url)
        assertSame(result,OpenMedia.resolve({ParseResponse(code=404)},{result}))
        assertSame(result,OpenMedia.resolve({throw java.net.SocketTimeoutException()},{result}))
        assertEquals("解析失败",OpenMedia.safeMessage("Could not resolve api-new.ifphp.com","解析失败"))
        assertEquals("稍后再试",OpenMedia.safeMessage("稍后再试","解析失败"))
    }
    @Test fun completeVideoRange() {
        fun req(link:String)=okhttp3.Request.Builder().url(link).build()
        val mp4=req("https://v.xhscdn.com/clip.mp4?q=1")
        assertEquals("bytes=0-",NetHeaders.mediaRequest(mp4).header("Range"))
        val pending=mp4.newBuilder().header("Range","bytes=100-").build()
        assertSame(pending,NetHeaders.mediaRequest(pending))
        assertNull(NetHeaders.mediaRequest(req("https://img.xhscdn.com/image.jpg")).header("Range"))
        assertNull(NetHeaders.mediaRequest(req("https://v.xhscdn.com.example.org/clip.mp4")).header("Range"))
        assertTrue(NetHeaders.completeRange("bytes 0-31/32",32L))
        assertFalse(NetHeaders.completeRange("bytes 0-31/40",32L))
        assertFalse(NetHeaders.completeRange("bytes 0-31/32",0L))
    }
}
