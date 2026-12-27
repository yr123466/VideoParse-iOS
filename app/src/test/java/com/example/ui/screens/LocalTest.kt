package com.example.ui.screens
import org.junit.Assert.*
import org.junit.Test
class LocalTest {
    @Test fun routesAndBoundaries() {
        assertEquals("xiaohongshu", Route.platform("https://xhslink.com/o/sample"))
        assertEquals("douyin", Route.platform("https://v.douyin.com/a"))
        assertEquals("twitter", Route.platform("https://x.com/demo/status/1"))
        assertEquals("kuaishou", Route.platform("https://v.kuaishou.com/demo"))
        assertEquals(Route.SECOND, Route.order("xiaohongshu").first())
        assertNull(Route.platform("https://evilx.com/post"))
        assertNull(safeUri("http://example.org/movie.mp4"))
        assertNull(safeUri("https://abc:123@example.org/movie.mp4"))
        assertNull(safeUri("https://127.0.0.1/test"))
        assertTrue(Route.values().none { it.label.contains(".") })
    }
}
