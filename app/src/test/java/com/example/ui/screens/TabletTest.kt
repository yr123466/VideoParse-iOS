package com.example.ui.screens

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.ui.viewmodel.ParseUiState
import com.example.ui.viewmodel.VideoParseViewModel
import org.junit.Assert.assertTrue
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
        val result=screen.onNodeWithText("准备就绪").fetchSemanticsNode().boundsInRoot
        if (wide) assertTrue("expected parallel panes: $start $result",result.left>=start.right)
        else assertTrue("expected a single column: $start $result",result.top>=start.bottom)
        screen.onNodeWithTag("local-panel").performScrollTo().performClick()
        screen.onNodeWithText("自动").assertIsDisplayed()
        screen.onNodeWithText("开始自动解析").assertIsNotEnabled()
        screen.onNodeWithText("辅助").performClick()
        screen.onNodeWithText("线路一").assertExists()
        screen.onNodeWithText("使用综合解析").assertExists()
        screen.onNodeWithText("手动").performClick()
        screen.onNodeWithText("检查媒体").assertExists()
        screen.onNodeWithText("关闭").performClick()
        screen.onNodeWithText("检查媒体").assertDoesNotExist()
        screen.onNodeWithTag("local-panel").assertExists()
    }
    @Test @Config(qualifiers="w1280dp-h800dp-land-mdpi")
    fun landscape()=checkLayout(true)
    @Test @Config(qualifiers="w820dp-h1180dp-port-mdpi")
    fun portrait()=checkLayout(true)
    @Test @Config(qualifiers="w420dp-h840dp-port-mdpi")
    fun narrow()=checkLayout(false)
}
