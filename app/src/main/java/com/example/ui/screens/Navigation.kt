package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val sections = listOf(
    Triple("解析", Icons.Outlined.Bolt, "nav_parse_tab"),
    Triple("素材", Icons.Outlined.PhotoLibrary, "nav_materials_tab"),
    Triple("下载", Icons.Outlined.FileDownload, "nav_downloads_tab")
)

@Composable
internal fun Destinations(active: Int, rail: Boolean, change: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val item: @Composable (Int, Modifier) -> Unit = { index, modifier ->
        val (title, icon, tag) = sections[index]
        val selected = active == index
        val fill by animateColorAsState(if (selected) colors.primaryContainer else Color.Transparent, label = "selection")
        val tint by animateColorAsState(if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant, label = "tint")
        Column(modifier.clip(RoundedCornerShape(22.dp)).background(fill)
            .testTag(tag).selectable(selected, role = Role.Tab) { change(index) }
            .heightIn(min = 56.dp).padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
            Text(title, color = tint, fontSize = 12.sp, lineHeight = 17.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        }
    }
    Surface(color = colors.surface.copy(alpha = .96f)) {
        if (rail) {
            Column(Modifier.selectableGroup().fillMaxHeight().width(84.dp).padding(horizontal = 7.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
                sections.indices.forEach { item(it, Modifier.fillMaxWidth()) }
            }
        } else {
            Row(Modifier.selectableGroup().navigationBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                sections.indices.forEach { item(it, Modifier.weight(1f)) }
            }
        }
    }
}
