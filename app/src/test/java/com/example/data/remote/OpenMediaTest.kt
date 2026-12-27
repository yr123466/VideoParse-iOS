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
}
