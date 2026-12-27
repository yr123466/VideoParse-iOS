package com.example.ui.components

import android.app.Activity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DisclaimerDialog(
    isFirstLaunch: Boolean,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = {
            if (!isFirstLaunch) {
                onDismiss()
            }
        },
        shape = RoundedCornerShape(18.dp),
        title = {
            Text(
                text = "用户使用须知与免责声明",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp)
            ) {
                Text(
                    text = "欢迎使用 VideoParse 快析。在使用本应用前，请您务必仔细阅读并理解以下条款：",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(10.dp))

                DisclaimerItem(
                    index = "1",
                    title = "软件定位与接口来源",
                    body = "本软件为基于网络公开 API 接口制作的第三方轻量打包客户端工具。开发者本人非接口服务作者或版权方，仅负责移动端 UI 界面打包、链接格式化提取与便捷操作，不对第三方接口的可用性或存续性作任何保证。"
                )

                DisclaimerItem(
                    index = "2",
                    title = "内容版权声明",
                    body = "所有通过公开接口解析提取的视频、音频与图文内容，其完整知识产权和版权均归属原视频发布者及其对应平台所有。本应用仅提供格式化辅助，不存储任何媒体文件，亦不代表对任何内容的授权。"
                )

                DisclaimerItem(
                    index = "3",
                    title = "合理学习使用",
                    body = "本工具仅供个人学术研究、网络协议分析与离线学习使用。严禁将解析下载的内容用于任何形式的商业盈利、二次分发、盗版侵权或任何违反法律法规的活动。"
                )

                DisclaimerItem(
                    index = "4",
                    title = "责任限制",
                    body = "用户须自觉遵守相关法律法规及各平台用户守则。若因不当或违法使用所产生的任何法律纠纷、版权争议或侵权责任，均由使用者本人独立承担，与本软件打包者无关。"
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "点击“同意并继续”即代表您已充分阅读并完全同意上述声明与规范。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.testTag("accept_disclaimer_button")
            ) {
                Text(if (isFirstLaunch) "同意并继续" else "我已阅读并知晓")
            }
        },
        dismissButton = {
            if (isFirstLaunch) {
                OutlinedButton(
                    onClick = {
                        (context as? Activity)?.finishAffinity()
                    },
                    modifier = Modifier.testTag("decline_disclaimer_button")
                ) {
                    Text("不同意并退出")
                }
            } else {
                OutlinedButton(onClick = onDismiss) {
                    Text("关闭")
                }
            }
        }
    )
}

@Composable
private fun DisclaimerItem(index: String, title: String, body: String) {
    Column(modifier = Modifier.padding(bottom = 8.dp)) {
        Text(
            text = "$index. $title",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = body,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
