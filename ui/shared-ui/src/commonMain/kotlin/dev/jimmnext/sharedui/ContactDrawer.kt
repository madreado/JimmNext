package dev.jimmnext.sharedui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.JimmAvatar
import dev.jimmnext.designsystem.JimmMotion
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.LocalJimmMetrics

@Composable
fun ContactInfoDrawer(
    contact: ContactUi,
    folders: List<FolderUi>,
    messages: List<MessageUi>,
    isCompact: Boolean,
    onSelectRoute: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onTogglePin: () -> Unit,
    onMoveToFolder: (String) -> Unit,
    onBan: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalJimmColors.current
    val metrics = LocalJimmMetrics.current
    val tagged = remember(messages) { messages.filter { it.tags.isNotEmpty() || it.revisionNote != null } }
    var dragOffsetPx by remember(contact.id) { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = JimmMotion.snappySpring(metrics.reducedMotion),
        label = "drawerSwipeOffset",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (isCompact) 0.56f else 0.30f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Column(
            modifier = Modifier
                .then(if (isCompact) Modifier.fillMaxWidth(0.92f) else Modifier.width(340.dp))
                .fillMaxHeight()
                .graphicsLayer { translationX = animatedOffset.coerceAtLeast(0f) }
                .pointerInput(contact.id) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, dragAmount -> dragOffsetPx = (dragOffsetPx + dragAmount).coerceAtLeast(0f) },
                        onDragEnd = { if (dragOffsetPx > 95f) onClose() else dragOffsetPx = 0f },
                        onDragCancel = { dragOffsetPx = 0f },
                    )
                }
                .background(palette.background)
                .border(1.dp, palette.border)
                .clickable(enabled = false) {}
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Карточка контакта", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Box(modifier = Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(palette.surface).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    Text("✕", color = palette.textPrimary, fontSize = 12.sp)
                }
            }

            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                JimmAvatar(contact.displayName.take(2), avatarGradientFor(contact.id), statusColorFor(contact.statusCode, palette), size = 52.dp)
                Text(contact.displayName, color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("${contact.xStatus.ifBlank { statusLabelFor(contact.statusCode) }} · ${contact.peerId.rawAddress}", color = palette.textSecondary, fontSize = 11.5.sp)
            }

            // Быстрые действия над контактом прямо из карточки
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DrawerActionChip(if (contact.isMuted) "🔔 Звук" else "🔇 Мьют", contact.isMuted, palette.accent, Modifier.weight(1f), onToggleMute)
                DrawerActionChip(if (contact.isPinned) "📌 Откр." else "📌 Закр.", contact.isPinned, palette.accent, Modifier.weight(1f), onTogglePin)
                DrawerActionChip("🚫 Бан", false, palette.statusAway, Modifier.weight(1f), onBan)
                DrawerActionChip("🗑 Удал.", false, palette.statusDnd, Modifier.weight(1f), onDelete)
            }

            // Папка контакта
            val assignableFolders = folders.filter { it.id != "all" }
            if (assignableFolders.isNotEmpty()) {
                Text("Папка (группа)", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    assignableFolders.take(4).forEach { folder ->
                        val on = contact.groupId == folder.id
                        Text(
                            folder.title,
                            color = if (on) palette.accent else palette.textPrimary,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) palette.accentSoft else palette.surface)
                                .clickable { onMoveToFolder(folder.id) }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            Text("Маршруты Мета-контакта", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            contact.routes.forEachIndexed { index, route ->
                val selected = index == contact.activeRouteIndex
                val pColor = protocolColor(route.protocolId, palette)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) palette.accentSoft else palette.surface)
                        .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(12.dp))
                        .clickable { onSelectRoute(index) }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("#${index + 1} ${protocolLabel(route.protocolId)}${if (selected) " · Активен" else ""}", color = pColor, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(route.rawAddress, color = palette.textSecondary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                    }
                    Text(if (selected) "●" else "○", color = pColor, fontSize = 11.sp)
                }
            }

            Text("Capabilities / Клиент", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(
                contact.capabilitiesSummary ?: contact.clientLabel,
                color = palette.textPrimary,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(palette.surface).padding(8.dp),
            )

            Text("🔖 Суверенная память (${tagged.size})", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            if (tagged.isEmpty()) {
                Text("ПКМ по сообщению → закрепить тег.", color = palette.textSecondary, fontSize = 11.sp)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                    items(tagged, key = { it.uid }) { m ->
                        Text(m.text, color = palette.textPrimary, fontSize = 11.sp, maxLines = 2, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(palette.surface).padding(7.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerActionChip(
    label: String,
    active: Boolean,
    tint: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalJimmColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) palette.accentSoft else palette.surface)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (active) palette.accent else tint, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
