package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.AuthorInfo
import com.example.data.model.StatisticsInfo
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaHeaderInfo(
    title: String,
    author: AuthorInfo?,
    platform: String,
    publishTime: String?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!author?.avatar.isNullOrBlank()) {
            AsyncImage(
                model = author.avatar,
                contentDescription = "作者头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
            )
            Spacer(modifier = Modifier.width(10.dp))
        }

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlatformBadge(platform = platform)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = author?.name ?: "网络博主",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (!publishTime.isNullOrBlank()) {
            Text(
                text = publishTime.take(10),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsRow(
    statistics: StatisticsInfo?,
    duration: Double?,
    sizeLabel: String?,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (duration != null && duration > 0) {
            val min = (duration / 60).toInt()
            val sec = (duration % 60).toInt()
            StatChip(
                icon = Icons.Default.Schedule,
                text = String.format(Locale.getDefault(), "%02d:%02d", min, sec)
            )
        }

        if (!sizeLabel.isNullOrBlank()) {
            StatChip(icon = Icons.Default.SdCard, text = sizeLabel)
        }

        statistics?.let { stats ->
            stats.likeCount?.takeIf { it > 0 }?.let {
                StatChip(icon = Icons.Default.FavoriteBorder, text = formatNumber(it))
            }
            stats.commentCount?.takeIf { it > 0 }?.let {
                StatChip(icon = Icons.Default.ChatBubbleOutline, text = formatNumber(it))
            }
            stats.shareCount?.takeIf { it > 0 }?.let {
                StatChip(icon = Icons.Default.Share, text = formatNumber(it))
            }
            stats.playCount?.takeIf { it > 0 }?.let {
                StatChip(icon = Icons.Default.Visibility, text = formatNumber(it))
            }
        }
    }
}

@Composable
fun StatChip(
    icon: ImageVector,
    text: String
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = text,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatNumber(count: Long): String {
    return when {
        count >= 10000 -> String.format(Locale.getDefault(), "%.1fw", count / 10000.0)
        count >= 1000 -> String.format(Locale.getDefault(), "%.1fk", count / 1000.0)
        else -> count.toString()
    }
}
