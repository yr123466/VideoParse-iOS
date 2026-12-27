package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PlatformBadge(
    platform: String,
    modifier: Modifier = Modifier
) {
    val (label, emoji, color) = when (platform.lowercase()) {
        "douyin" -> Triple("抖音", "🎵", Color(0xFF1E293B))
        "kuaishou" -> Triple("快手", "⚡", Color(0xFFFF5722))
        "bilibili" -> Triple("哔哩哔哩", "📺", Color(0xFF00AEEC))
        "xiaohongshu" -> Triple("小红书", "📕", Color(0xFFFF2442))
        "tiktok" -> Triple("TikTok", "🌐", Color(0xFF00796B))
        "youtube" -> Triple("YouTube", "▶️", Color(0xFFCC0000))
        "weibo" -> Triple("微博", "👁️", Color(0xFFE6162D))
        "xigua" -> Triple("西瓜视频", "🍉", Color(0xFFE65100))
        "wx_channels" -> Triple("视频号", "💬", Color(0xFF07C160))
        "doubao" -> Triple("豆包", "🤖", Color(0xFF2563EB))
        "jimeng" -> Triple("即梦", "✨", Color(0xFF7C3AED))
        "pipixia" -> Triple("皮皮虾", "🦐", Color(0xFFD97706))
        "instagram" -> Triple("Instagram", "📸", Color(0xFFC13584))
        "twitter" -> Triple("X/Twitter", "🐦", Color(0xFF0284C7))
        "zhihu" -> Triple("知乎", "💡", Color(0xFF0066FF))
        "acfun" -> Triple("AcFun", "🍌", Color(0xFFEA580C))
        else -> Triple(platform.ifBlank { "全网" }, "🔗", MaterialTheme.colorScheme.primary)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = emoji, fontSize = 11.sp)
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}
