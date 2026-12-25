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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.JimmAvatar
import dev.jimmnext.designsystem.JimmDensityMode
import dev.jimmnext.designsystem.JimmMotion
import dev.jimmnext.designsystem.JimmVisualStyle
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.LocalJimmMetrics

/**
 * Выезжающая карточка контакта (клик по аватарке/имени в чате).
 * Закрывается: 1) кликом по затемнённому фону в стороне, 2) физическим свайпом вправо (GPU graphicsLayer), 3) кнопкой ✕.
 */
@Composable
fun ContactInfoDrawer(
    contact: ContactUi,
    messages: List<MessageUi>,
    isCompact: Boolean,
    onSelectRoute: (Int) -> Unit,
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
                .then(if (isCompact) Modifier.fillMaxWidth(0.92f) else Modifier.width(330.dp))
                .fillMaxHeight()
                .graphicsLayer { translationX = animatedOffset.coerceAtLeast(0f) }
                .pointerInput(contact.id) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, dragAmount ->
                            dragOffsetPx = (dragOffsetPx + dragAmount).coerceAtLeast(0f)
                        },
                        onDragEnd = {
                            if (dragOffsetPx > 95f) onClose() else dragOffsetPx = 0f
                        },
                        onDragCancel = { dragOffsetPx = 0f },
                    )
                }
                .background(palette.background)
                .border(1.dp, palette.border)
                .clickable(enabled = false) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Карточка контакта", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Box(
                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(palette.surface).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Text("✕", color = palette.textPrimary, fontSize = 12.sp) }
            }

            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                JimmAvatar(
                    initials = contact.displayName.take(2),
                    avatarColors = avatarGradientFor(contact.id),
                    statusColor = statusColorFor(contact.statusCode, palette),
                    size = 56.dp,
                )
                Text(contact.displayName, color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("${contact.xStatus.ifBlank { statusLabelFor(contact.statusCode) }} · ${contact.peerId.rawAddress}", color = palette.textSecondary, fontSize = 12.sp)
            }

            Text("Маршруты Мета-контакта", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            contact.routes.forEachIndexed { index, route ->
                val selected = index == contact.activeRouteIndex
                val pColor = protocolColor(route.protocolId, palette)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) palette.accentSoft else palette.surface)
                        .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(14.dp))
                        .clickable { onSelectRoute(index) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("#${index + 1} ${protocolLabel(route.protocolId)}${if (selected) " · Активен" else ""}", color = pColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(route.rawAddress, color = palette.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                    Text(if (selected) "●" else "○", color = pColor, fontSize = 12.sp)
                }
            }

            Text("Capabilities / Клиент", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(
                contact.capabilitiesSummary ?: contact.clientLabel,
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.surface).padding(10.dp),
            )

            Text("🔖 Суверенная память (${tagged.size})", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            if (tagged.isEmpty()) {
                Text("Кликните по пузырю в чате, чтобы закрепить тег.", color = palette.textSecondary, fontSize = 11.sp)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    items(tagged, key = { it.uid }) { m ->
                        Text(
                            m.text,
                            color = palette.textPrimary,
                            fontSize = 11.sp,
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.surface).padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsAndLabModal(state: MessengerUiState, store: MessengerStore) {
    val palette = LocalJimmColors.current
    var tab by remember { mutableStateOf("account") }
    var showAddForm by remember { mutableStateOf(false) }
    var newUin by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var newHost by remember { mutableStateOf("icq.jimm.online") }
    var newPort by remember { mutableStateOf("5193") }
    var newTls by remember { mutableStateOf(true) }

    fun submitNewAccount() {
        if (newUin.isBlank() || newPassword.isBlank()) return
        val port = newPort.toIntOrNull() ?: if (newTls) 5193 else 5190
        store.connectLive(LoginConnectionRequest(newUin.trim(), newPassword, newHost.trim(), port, newTls))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.50f))
            .clickable { store.toggleSettingsModal(false) },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(24.dp))
                .background(palette.background)
                .border(1.dp, palette.border, RoundedCornerShape(24.dp))
                .clickable(enabled = false) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("⚙ Настройки", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("✕", color = palette.textSecondary, fontSize = 14.sp, modifier = Modifier.clickable { store.toggleSettingsModal(false) }.padding(4.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.surface).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("account" to "Аккаунты", "theme" to "Дизайн", "lab" to "🧪 Lab").forEach { (id, label) ->
                    val on = tab == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (on) palette.background else Color.Transparent)
                            .clickable { tab = id }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = if (on) palette.textPrimary else palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            when (tab) {
                "account" -> {
                    val accounts = state.savedAccounts.ifEmpty {
                        listOf(SavedAccountUi("cur", state.selfUin, "icq.jimm.online", 5193, true, active = true))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        accounts.forEach { acc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (acc.active) palette.accentSoft else palette.surface)
                                    .border(1.dp, if (acc.active) palette.accent else palette.border, RoundedCornerShape(14.dp))
                                    .clickable { if (!acc.active) store.switchSavedAccount(acc.id) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text("✿ OSCAR · UIN ${acc.uin}", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${if (acc.useTls) "TLS" else "TCP"} · ${acc.host}:${acc.port}",
                                        color = if (acc.active) palette.accent else palette.textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                                Text(
                                    if (acc.active) "Активен" else "Переключить",
                                    color = if (acc.active) palette.accent else palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    if (showAddForm) {
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(palette.surface).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Новый OSCAR-аккаунт (XMPP / Matrix появятся в v2.0)", color = palette.textSecondary, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newUin,
                                    onValueChange = { newUin = it },
                                    label = { Text("UIN") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = newPassword,
                                    onValueChange = { newPassword = it },
                                    label = { Text("Пароль") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).onPreviewKeyEvent { ev ->
                                        if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                            submitNewAccount(); true
                                        } else false
                                    },
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = newHost, onValueChange = { newHost = it }, label = { Text("Сервер") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1.5f))
                                OutlinedTextField(value = newPort, onValueChange = { newPort = it.filter(Char::isDigit) }, label = { Text("Порт") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(0.8f))
                                Switch(checked = newTls, onCheckedChange = { newTls = it; newPort = if (it) "5193" else "5190" })
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = ::submitNewAccount,
                                    enabled = newUin.isNotBlank() && newPassword.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                                    modifier = Modifier.weight(1f),
                                ) { Text("Подключить", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                                OutlinedButton(onClick = { showAddForm = false }, shape = RoundedCornerShape(12.dp)) {
                                    Text("Отмена", color = palette.textSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    } else {
                        Button(
                            onClick = { showAddForm = true },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("+ Добавить аккаунт", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                    }

                    OutlinedButton(onClick = store::logout, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Отключиться и вернуться к экрану входа", color = palette.statusDnd, fontSize = 12.sp)
                    }
                }
                "theme" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(
                            JimmVisualStyle.NEO_JIMM_PRO to "Neo-Jimm Pro",
                            JimmVisualStyle.EMERALD_AIR to "Emerald Air",
                            JimmVisualStyle.OBSIDIAN_SILK to "Obsidian Silk",
                        ).forEach { (style, name) ->
                            val on = state.visualStyle == style
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (on) palette.accentSoft else palette.surface)
                                    .clickable { store.setThemeStyle(style, state.darkTheme) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text(name, color = if (on) palette.accent else palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
                        }
                    }
                    Text("Плотность интерфейса", color = palette.textSecondary, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        JimmDensityMode.entries.forEach { mode ->
                            val on = state.metrics.density == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (on) palette.accentSoft else palette.surface)
                                    .clickable { store.setDensityMode(mode) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text(mode.label, color = if (on) palette.accent else palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Тёмная тема", color = palette.textPrimary, fontSize = 13.sp)
                        Switch(checked = state.darkTheme, onCheckedChange = { store.setThemeStyle(state.visualStyle, it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Бейджи протоколов (ICQ / XMPP)", color = palette.textPrimary, fontSize = 13.sp)
                        Switch(checked = state.metrics.showProtocolBadges, onCheckedChange = { store.toggleProtocolBadges() })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Уменьшить анимацию (Reduced Motion)", color = palette.textPrimary, fontSize = 13.sp)
                        Switch(checked = state.metrics.reducedMotion, onCheckedChange = { store.toggleReducedMotion() })
                    }
                }
                else -> {
                    Text("Лаборатория протокола (отладчик FLAP/SNAC, пароли и cookies скрываются)", color = palette.textSecondary, fontSize = 11.sp)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.surface)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(state.labLines) { line ->
                            Text(line, color = palette.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}

private val CLASSIC_X_STATUSES = listOf(
    "☕ Кофе", "💻 Кодю", "🎧 Музыка", "🎮 Играю",
    "🎬 Кино", "🍕 Ем", "🍺 Пиво", "🚗 В пути",
    "✈️ Полёт", "🏠 Дома", "💼 Работа", "📚 Учусь",
    "😴 Сплю", "🤒 Болею", "💪 Спорт", "🛒 Покупки",
    "🎉 Тусовка", "❤️ Влюблён", "😡 Злой", "😔 Грущу",
    "🤔 Думаю", "📞 Звоню", "🌐 В сети", "🛠 Чиню",
    "📷 Фото", "🎨 Рисую", "🐾 Питомец", "🌙 Фокус",
    "👻 Невидимка", "🔥 Проект", "⚡ Доступен", "🚫 Нет",
)

@Composable
fun PresenceQuickModal(
    current: String,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalJimmColors.current
    var customNote by remember { mutableStateOf("") }
    var selectedBase by remember { mutableStateOf(current) }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.48f)).clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(22.dp))
                .background(palette.background)
                .border(1.dp, palette.border, RoundedCornerShape(22.dp))
                .clickable(enabled = false) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("X-статус (32 классических Jimm/ICQ)", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("✕", color = palette.textSecondary, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onClose).padding(4.dp))
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(240.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                items(CLASSIC_X_STATUSES.chunked(3)) { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { status ->
                            val on = status == selectedBase
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (on) palette.accentSoft else palette.surface)
                                    .border(1.dp, if (on) palette.accent else palette.border, RoundedCornerShape(11.dp))
                                    .clickable {
                                        selectedBase = status
                                        if (customNote.isBlank()) onPick(status)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                            ) {
                                Text(status, color = if (on) palette.accent else palette.textPrimary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customNote,
                    onValueChange = { customNote = it },
                    label = { Text("Свой текст статуса (необязательно)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val icon = selectedBase.substringBefore(" ")
                        val result = if (customNote.isNotBlank()) "$icon ${customNote.trim()}" else selectedBase
                        onPick(result)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                ) { Text("ОК", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
            }
        }
    }
}
