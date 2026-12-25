package dev.jimmnext.sharedui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.AvatarColors
import dev.jimmnext.designsystem.ElasticFolderTabs
import dev.jimmnext.designsystem.JimmAvatar
import dev.jimmnext.designsystem.JimmTheme
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.LocalJimmMetrics
import dev.jimmnext.designsystem.ProtocolBadge
import dev.jimmnext.designsystem.jimmBubbleShape
import dev.jimmnext.domain.ProtocolId

@Composable
fun JimmNextApp(store: MessengerStore) {
    val state by store.state.collectAsState()
    JimmTheme(
        style = state.visualStyle,
        darkTheme = state.darkTheme,
        metrics = state.metrics,
    ) {
        if (!state.isLoggedIn) {
            LoginScreen(
                state = state,
                onLogin = store::connectLive,
                onDemoLogin = store::enterDemoMode,
            )
        } else {
            MessengerShell(state = state, store = store)
        }
    }
}

@Composable
private fun MessengerShell(state: MessengerUiState, store: MessengerStore) {
    val palette = LocalJimmColors.current
    val activeContact = remember(state.contacts, state.activeContactId) {
        state.contacts.firstOrNull { it.id == state.activeContactId }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(palette.background),
    ) {
        val isCompact = maxWidth < 680.dp
        if (isCompact) {
            if (activeContact == null) {
                SidebarPane(state = state, store = store, modifier = Modifier.fillMaxSize())
            } else {
                ChatPane(
                    contact = activeContact,
                    messages = state.messagesByContact[activeContact.id].orEmpty(),
                    showBackButton = true,
                    onBack = { store.selectContact(null) },
                    store = store,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                SidebarPane(
                    state = state,
                    store = store,
                    modifier = Modifier.width(316.dp).fillMaxHeight(),
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.border))
                if (activeContact != null) {
                    ChatPane(
                        contact = activeContact,
                        messages = state.messagesByContact[activeContact.id].orEmpty(),
                        showBackButton = false,
                        onBack = {},
                        store = store,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                } else {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight().background(palette.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Выберите контакт или откройте чат по UIN", color = palette.textSecondary, fontSize = 13.sp)
                    }
                }
            }
        }

        if (state.showContactDrawer && activeContact != null) {
            ContactInfoDrawer(
                contact = activeContact,
                messages = state.messagesByContact[activeContact.id].orEmpty(),
                isCompact = isCompact,
                onSelectRoute = store::switchActiveContactRoute,
                onClose = { store.toggleContactDrawer(false) },
            )
        }
        if (state.showSettingsModal) {
            SettingsAndLabModal(state = state, store = store)
        }
        if (state.showPresenceSheet) {
            PresenceQuickModal(
                current = state.selfXStatus,
                onPick = store::setSelfXStatus,
                onClose = { store.togglePresenceSheet(false) },
            )
        }
    }
}

@Composable
private fun SidebarPane(
    state: MessengerUiState,
    store: MessengerStore,
    modifier: Modifier = Modifier,
) {
    val palette = LocalJimmColors.current
    val metrics = LocalJimmMetrics.current
    val activeFolderId = state.folders.getOrNull(state.selectedFolderIndex)?.id ?: "all"
    val filteredContacts = remember(state.contacts, activeFolderId, state.searchQuery) {
        val q = state.searchQuery.trim().lowercase()
        state.contacts.filter { c ->
            (activeFolderId == "all" || c.groupId == activeFolderId) &&
                (q.isEmpty() || c.displayName.lowercase().contains(q) || c.id.lowercase().contains(q))
        }
    }

    Column(modifier = modifier.background(palette.background)) {
        // Self Header + Settings button
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { store.togglePresenceSheet(true) }
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                JimmAvatar(
                    initials = state.selfUin.take(2),
                    avatarColors = AvatarColors(palette.accent, Color(0xFF0EA5E9)),
                    statusColor = palette.statusOnline,
                    size = 36.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(state.selfUin, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            state.selfXStatus,
                            color = palette.accent,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                    Text(state.selfServerLabel, color = palette.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface)
                    .clickable { store.toggleSettingsModal(true) },
                contentAlignment = Alignment.Center,
            ) {
                Text("⚙", color = palette.textPrimary, fontSize = 15.sp)
            }
        }

        // Instant search / open UIN bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surface)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("⌕", color = palette.textSecondary, fontSize = 13.sp)
            BasicTextField(
                value = state.searchQuery,
                onValueChange = store::updateSearch,
                singleLine = true,
                textStyle = TextStyle(color = palette.textPrimary, fontSize = 12.sp),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (state.searchQuery.isEmpty()) Text("Поиск или UIN (Enter — открыть)...", color = palette.textSecondary, fontSize = 12.sp)
                    inner()
                },
            )
            if (state.searchQuery.isNotBlank() && state.searchQuery.all(Char::isDigit)) {
                Text(
                    "+ Чат",
                    color = palette.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        store.addOrOpenContactByUin(state.searchQuery)
                        store.updateSearch("")
                    },
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (state.folders.size > 1) {
            ElasticFolderTabs(
                tabs = state.folders.map { it.title },
                selectedIndex = state.selectedFolderIndex,
                onSelect = store::selectFolder,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Spacer(Modifier.height(8.dp))
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(filteredContacts, key = { it.id }, contentType = { "contact" }) { contact ->
                val isSelected = contact.id == state.activeContactId
                val route = contact.routes.getOrElse(contact.activeRouteIndex) { contact.peerId }
                val lastMsg = state.messagesByContact[contact.id]?.lastOrNull()?.text ?: contact.clientLabel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) palette.accentSoft else Color.Transparent)
                        .clickable { store.selectContact(contact.id) }
                        .padding(horizontal = 10.dp, vertical = metrics.listRowVerticalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    JimmAvatar(
                        initials = contact.displayName.take(2),
                        avatarColors = avatarGradientFor(contact.id),
                        statusColor = statusColorFor(contact.statusCode, palette),
                        size = 38.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(contact.displayName, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (contact.unreadCount > 0) {
                                Box(
                                    modifier = Modifier.clip(CircleShape).background(palette.accent).padding(horizontal = 6.dp, vertical = 1.dp),
                                ) {
                                    Text("${contact.unreadCount}", color = Color(0xFF04210F), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Text(lastMsg, color = palette.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (metrics.showProtocolBadges) {
                            Spacer(Modifier.height(2.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                ProtocolBadge(protocolLabel(route.protocolId), protocolColor(route.protocolId, palette))
                                if (contact.xStatus.isNotBlank()) {
                                    Text(contact.xStatus, color = palette.textSecondary, fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatPane(
    contact: ContactUi,
    messages: List<MessageUi>,
    showBackButton: Boolean,
    onBack: () -> Unit,
    store: MessengerStore,
    modifier: Modifier = Modifier,
) {
    val palette = LocalJimmColors.current
    val metrics = LocalJimmMetrics.current
    val listState = rememberLazyListState()
    var draft by remember(contact.id) { mutableStateOf("") }
    var selectedMsgId by remember(contact.id) { mutableStateOf<String?>(null) }
    val activeRoute = contact.routes.getOrElse(contact.activeRouteIndex) { contact.peerId }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(modifier = modifier.background(palette.surface)) {
        // Chat Header — clicking avatar/name opens Contact Info Drawer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                if (showBackButton) {
                    Box(
                        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(palette.surface).clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) { Text("←", color = palette.textPrimary, fontSize = 14.sp) }
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { store.toggleContactDrawer(true) }
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    JimmAvatar(
                        initials = contact.displayName.take(2),
                        avatarColors = avatarGradientFor(contact.id),
                        statusColor = statusColorFor(contact.statusCode, palette),
                        size = 36.dp,
                    )
                    Column {
                        Text(contact.displayName, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (contact.isTyping) "печатает…" else "${contact.xStatus.ifBlank { statusLabelFor(contact.statusCode) }} · ${contact.clientLabel}",
                            color = if (contact.isTyping) palette.accent else palette.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            ProtocolBadge(protocolLabel(activeRoute.protocolId), protocolColor(activeRoute.protocolId, palette))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

        // Message Feed
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(messages, key = { it.uid }, contentType = { if (it.outgoing) "out" else "in" }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.outgoing) Arrangement.End else Arrangement.Start,
                ) {
                    val shape = jimmBubbleShape(msg.outgoing, metrics)
                    Column(
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .clip(shape)
                            .background(if (msg.outgoing) palette.bubbleOutgoing else palette.bubbleIncoming)
                            .clickable { selectedMsgId = if (selectedMsgId == msg.uid) null else msg.uid }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = msg.text,
                            color = if (msg.outgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                        if (msg.tags.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                msg.tags.forEach { tag ->
                                    Text(
                                        tag,
                                        color = palette.accent,
                                        fontSize = 10.sp,
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(palette.accentSoft).padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        if (selectedMsgId == msg.uid) {
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("🤝 Договорённость", "🔖 Закладка").forEach { tag ->
                                    Text(
                                        tag,
                                        color = palette.textPrimary,
                                        fontSize = 10.sp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(palette.background)
                                            .clickable { store.toggleMessageTag(contact.id, msg.uid, tag) }
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (metrics.showProtocolBadges) {
                                ProtocolBadge(protocolLabel(msg.protocolId), protocolColor(msg.protocolId, palette))
                            }
                            Text(msg.timeLabel, color = palette.textSecondary, fontSize = 10.sp)
                            if (msg.outgoing) {
                                val tick = when (msg.ackLevel) { 2 -> "✓✓"; 1 -> "✓"; else -> "·" }
                                Text(tick, color = if (msg.ackLevel == 2) palette.accent else palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Composer
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
        Row(
            modifier = Modifier.fillMaxWidth().background(palette.background).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.surface)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth().onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter && !ev.isShiftPressed) {
                            if (draft.isNotBlank()) { store.sendMessage(draft); draft = "" }
                            true
                        } else false
                    },
                    decorationBox = { inner ->
                        if (draft.isEmpty()) Text("Сообщение (Enter — отправить)...", color = palette.textSecondary, fontSize = 13.sp)
                        inner()
                    },
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
                    .clickable {
                        if (draft.isNotBlank()) { store.sendMessage(draft); draft = "" }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("↑", color = Color(0xFF04210F), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

internal fun protocolLabel(id: ProtocolId): String = when (id) {
    ProtocolId.OSCAR -> "ICQ"
    ProtocolId.XMPP -> "XMPP"
    ProtocolId.MATRIX -> "Matrix"
    ProtocolId.MESH -> "Mesh"
    ProtocolId.TELEGRAM -> "TG"
    else -> id.value.uppercase()
}

internal fun protocolColor(id: ProtocolId, palette: dev.jimmnext.designsystem.JimmColors): Color = when (id) {
    ProtocolId.OSCAR -> palette.protoOscar
    ProtocolId.XMPP -> palette.protoXmpp
    ProtocolId.MATRIX -> palette.protoMatrix
    ProtocolId.MESH -> palette.protoMesh
    else -> palette.accent
}

internal fun statusLabelFor(code: String): String = when (code.uppercase()) {
    "ONLINE" -> "Онлайн"
    "FREE_FOR_CHAT" -> "Готов поболтать"
    "AWAY" -> "Отошёл"
    "NA" -> "Недоступен"
    "DND" -> "Не беспокоить"
    "OCCUPIED" -> "Занят"
    "INVISIBLE" -> "Невидимый"
    else -> "Не в сети"
}

internal fun statusColorFor(code: String, palette: dev.jimmnext.designsystem.JimmColors): Color = when (code.uppercase()) {
    "ONLINE", "FREE_FOR_CHAT" -> palette.statusOnline
    "AWAY", "NA" -> palette.statusAway
    "DND", "OCCUPIED" -> palette.statusDnd
    "INVISIBLE" -> palette.statusInvisible
    else -> palette.statusOffline
}

internal fun avatarGradientFor(key: String): AvatarColors = when ((key.hashCode() and 0x7FFFFFFF) % 4) {
    0 -> AvatarColors(Color(0xFF21B858), Color(0xFF14B8A6))
    1 -> AvatarColors(Color(0xFFEC4899), Color(0xFFF59E0B))
    2 -> AvatarColors(Color(0xFF6366F1), Color(0xFF0EA5E9))
    else -> AvatarColors(Color(0xFF10B981), Color(0xFF3B82F6))
}
