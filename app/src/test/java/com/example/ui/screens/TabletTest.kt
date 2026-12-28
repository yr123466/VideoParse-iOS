package com.example.ui.screens

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.ui.viewmodel.ParseUiState
import com.example.ui.viewmodel.VideoParseViewModel
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.model.ParseData
import com.example.data.model.VideoBackupItem
import com.example.data.model.AuthorInfo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk=[35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TabletTest {
    @get:Rule val screen = createComposeRule()
    private fun checkLayout(wide:Boolean) {
        val context=ApplicationProvider.getApplicationContext<Application>()
        val model=VideoParseViewModel(context)
        screen.setContent {
            MaterialTheme {
                ParseScreen(model,"https://x.com/example/status/123",ParseUiState.Idle,null)
            }
        }
        val start=screen.onNodeWithText("立即解析").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val result=screen.onNodeWithText("最近解析").fetchSemanticsNode().boundsInRoot
        if (wide) assertTrue("expected parallel panes: $start $result",result.left>=start.right)
        else assertTrue("expected a single column: $start $result",result.top>=start.bottom)
        screen.onNodeWithTag("local-panel").performScrollTo().performClick()
        screen.onNodeWithText("自动").assertIsDisplayed()
        screen.onNodeWithText("开始自动解析").assertIsNotEnabled()
        screen.onNodeWithText("辅助").performClick()
        screen.onNodeWithText("线路一").assertExists()
        screen.onNodeWithText("使用综合解析").assertExists()
        screen.onNodeWithText("手动").performClick()
        screen.onNodeWithText("识别链接").assertExists()
        screen.onNodeWithText("关闭").performClick()
        screen.onNodeWithText("识别链接").assertDoesNotExist()
        screen.onNodeWithTag("local-panel").assertExists()
    }
    @Test @Config(qualifiers="w1280dp-h800dp-land-mdpi")
    fun landscape()=checkLayout(true)
    @Test @Config(qualifiers="w820dp-h1180dp-port-mdpi")
    fun portrait()=checkLayout(true)
    @Test @Config(qualifiers="w420dp-h840dp-port-mdpi")
    fun narrow()=checkLayout(false)

    @Test @Config(qualifiers="w360dp-h760dp-port-mdpi")
    fun pasteFitsAtLargeScale() {
        val model = VideoParseViewModel(ApplicationProvider.getApplicationContext<Application>())
        screen.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1.3f)) {
                MaterialTheme { ParseScreen(model, "", ParseUiState.Idle, null) }
            }
        }
        val action = screen.onNodeWithTag("parse_button").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val text = screen.onNodeWithText("粘贴并解析", useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("text $text must fit $action", text.left >= action.left && text.right <= action.right &&
            text.top >= action.top && text.bottom <= action.bottom)
        assertTrue(action.width >= 260f && action.height >= 48f)
        assertTrue(!twoPanes(820.dp, 1.5f))
        screen.onNodeWithText("解析方式").assertIsDisplayed()
    }

    @Test @Config(qualifiers="w390dp-h840dp-port-mdpi")
    fun videoSelectionAndAvatar() {
        val model = VideoParseViewModel(ApplicationProvider.getApplicationContext<Application>())
        var chosen = ""
        val data = ParseData(title = "测试作品", url = "https://example.org/main.mp4",
            author = AuthorInfo(name = "作者"), authorSecUid = "demo", quality = "1080p",
            videoBackup = listOf(VideoBackupItem(label="720p", url="https://example.org/low.mp4")))
        screen.setContent {
            MaterialTheme {
                ParseResultCard(data, "douyin", data.url!!, "1080p", { url, _ -> chosen = url }, model)
            }
        }
        screen.onNodeWithText("720p").performClick()
        assertEquals("https://example.org/low.mp4", chosen)
        screen.onNodeWithText("保存视频").assertIsDisplayed()
        screen.onNodeWithTag("open_author_posts_button").performClick()
        assertEquals("demo", model.authorPostsSecId.value)
    }

    @Test @Config(qualifiers="w390dp-h840dp-port-mdpi")
    fun navigationAndConsent() {
        val model = VideoParseViewModel(ApplicationProvider.getApplicationContext<Application>())
        if (!model.isDisclaimerAccepted.value) {
            model.parse("https://example.org/test")
            assertEquals(ParseUiState.Idle, model.parseState.value)
            model.acceptDisclaimer()
        }
        screen.setContent { MaterialTheme { MainScreen(model) } }
        screen.onNodeWithTag("nav_parse_tab").assertIsSelected()
        screen.onNodeWithTag("nav_materials_tab").performClick()
        screen.onNodeWithText("素材库").assertIsDisplayed()
        screen.onNodeWithText("实况").performScrollTo().performClick()
        assertEquals(5, model.historyTab.value)
        screen.onNodeWithTag("nav_downloads_tab").performClick()
        screen.onNodeWithText("暂无下载记录").assertExists()
        screen.onNodeWithTag("nav_parse_tab").performClick()
        screen.onNodeWithTag("nav_settings_tab").performClick()
        screen.onNodeWithTag("save_directory_settings_card").assertExists()
    }
}
