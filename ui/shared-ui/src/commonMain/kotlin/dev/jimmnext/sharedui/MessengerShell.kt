package dev.jimmnext.sharedui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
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

        val d = metrics.density
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(d.rowGap),
        ) {
            items(filteredContacts, key = { it.id }, contentType = { "contact" }) { contact ->
                val isSelected = contact.id == state.activeContactId
                val route = contact.routes.getOrElse(contact.activeRouteIndex) { contact.peerId }
                val subtitle = state.messagesByContact[contact.id]?.lastOrNull()?.text
                    ?: listOfNotNull(contact.xStatus.takeIf { it.isNotBlank() }, contact.clientLabel.takeIf { it.isNotBlank() }).joinToString(" · ")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) palette.accentSoft else Color.Transparent)
                        .clickable { store.selectContact(contact.id) }
                        .padding(horizontal = 8.dp, vertical = d.rowPadV),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    JimmAvatar(
                        initials = contact.displayName.take(2),
                        avatarColors = avatarGradientFor(contact.id),
                        statusColor = statusColorFor(contact.statusCode, palette),
                        size = d.avatarSize,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = contact.displayName,
                                color = palette.textPrimary,
                                fontSize = 12.5.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (metrics.showProtocolBadges) {
                                ProtocolBadge(protocolLabel(route.protocolId), protocolColor(route.protocolId, palette))
                            }
                            if (contact.unreadCount > 0) {
                                Box(
                                    modifier = Modifier.clip(CircleShape).background(palette.accent).padding(horizontal = 5.dp, vertical = 0.5.dp),
                                ) {
                                    Text("${contact.unreadCount}", color = Color(0xFF04210F), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Text(
                            text = subtitle,
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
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
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    var draft by remember(contact.id) { mutableStateOf("") }
    var contextMenuMsgUid by remember(contact.id) { mutableStateOf<String?>(null) }
    var selectedUids by remember(contact.id) { mutableStateOf(emptySet<String>()) }
    var showSmileyPicker by remember(contact.id) { mutableStateOf(false) }
    var smileyTab by remember { mutableStateOf(0) }
    val activeRoute = contact.routes.getOrElse(contact.activeRouteIndex) { contact.peerId }
    val d = metrics.density

    fun toggleSelect(uid: String) {
        selectedUids = if (uid in selectedUids) selectedUids - uid else selectedUids + uid
    }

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

        // Панель мульти-выбора сообщений (появляется при выделении)
        if (selectedUids.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Выбрано: ${selectedUids.size}",
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "📋 Копировать",
                        color = palette.accent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.background)
                            .clickable {
                                val combined = messages.filter { it.uid in selectedUids }.joinToString("\n") { it.text }
                                clipboard.setText(AnnotatedString(combined))
                                selectedUids = emptySet()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    Text(
                        "🗑 Удалить",
                        color = palette.statusDnd,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.background)
                            .clickable {
                                store.deleteMessagesLocal(contact.id, selectedUids)
                                selectedUids = emptySet()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    Text(
                        "✕",
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { selectedUids = emptySet() }.padding(horizontal = 4.dp),
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
        }

        // Message Feed (high information density + text selection + right-click / long-press menu)
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(d.bubbleGap),
        ) {
            items(messages, key = { it.uid }, contentType = { if (it.outgoing) "out" else "in" }) { msg ->
                val isSelected = msg.uid in selectedUids
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) palette.accentSoft else Color.Transparent)
                        .pointerInput(msg.uid) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                        contextMenuMsgUid = msg.uid
                                    }
                                }
                            }
                        }
                        .combinedClickable(
                            onClick = { if (selectedUids.isNotEmpty()) toggleSelect(msg.uid) },
                            onLongClick = { contextMenuMsgUid = msg.uid },
                        )
                        .padding(vertical = 1.dp),
                    horizontalArrangement = if (msg.outgoing) Arrangement.End else Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selectedUids.isNotEmpty() && !msg.outgoing) {
                        Text(if (isSelected) "☑" else "☐", color = palette.accent, fontSize = 14.sp, modifier = Modifier.padding(end = 6.dp))
                    }
                    Box {
                        val shape = jimmBubbleShape(msg.outgoing, metrics)
                        val inlineMeta = msg.text.length <= 32 && '\n' !in msg.text && msg.tags.isEmpty()
                        Column(
                            modifier = Modifier
                                .widthIn(max = 480.dp)
                                .clip(shape)
                                .background(if (msg.outgoing) palette.bubbleOutgoing else palette.bubbleIncoming)
                                .then(if (isSelected) Modifier.border(1.dp, palette.accent, shape) else Modifier)
                                .padding(horizontal = d.bubblePadH, vertical = d.bubblePadV),
                        ) {
                            if (inlineMeta) {
                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SelectionContainer {
                                        Text(
                                            text = msg.text,
                                            color = if (msg.outgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText,
                                            fontSize = 13.sp,
                                            lineHeight = 16.sp,
                                        )
                                    }
                                    MessageMetaRow(msg, metrics.showProtocolBadges, palette)
                                }
                            } else {
                                SelectionContainer {
                                    Text(
                                        text = msg.text,
                                        color = if (msg.outgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText,
                                        fontSize = 13.sp,
                                        lineHeight = 16.5.sp,
                                    )
                                }
                                if (msg.tags.isNotEmpty()) {
                                    Spacer(Modifier.height(3.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        msg.tags.forEach { tag ->
                                            Text(
                                                tag,
                                                color = palette.accent,
                                                fontSize = 9.5.sp,
                                                modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(palette.accentSoft).padding(horizontal = 5.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Box(modifier = Modifier.align(Alignment.End)) {
                                    MessageMetaRow(msg, metrics.showProtocolBadges, palette)
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = contextMenuMsgUid == msg.uid,
                            onDismissRequest = { contextMenuMsgUid = null },
                        ) {
                            DropdownMenuItem(
                                text = { Text("📋 Копировать текст", fontSize = 12.sp) },
                                onClick = {
                                    clipboard.setText(AnnotatedString(msg.text))
                                    contextMenuMsgUid = null
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(if (isSelected) "☐ Снять выделение" else "☑ Выделить сообщение", fontSize = 12.sp) },
                                onClick = {
                                    toggleSelect(msg.uid)
                                    contextMenuMsgUid = null
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("↩ Цитировать", fontSize = 12.sp) },
                                onClick = {
                                    val quote = msg.text.lines().firstOrNull().orEmpty().take(70)
                                    draft = "> $quote\n$draft"
                                    contextMenuMsgUid = null
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("🤝 Тег «Договорённость»", fontSize = 12.sp) },
                                onClick = {
                                    store.toggleMessageTag(contact.id, msg.uid, "🤝 Договорённость")
                                    contextMenuMsgUid = null
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("🔖 Тег «Закладка»", fontSize = 12.sp) },
                                onClick = {
                                    store.toggleMessageTag(contact.id, msg.uid, "🔖 Закладка")
                                    contextMenuMsgUid = null
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("🗑 Удалить из ленты", color = palette.statusDnd, fontSize = 12.sp) },
                                onClick = {
                                    store.deleteMessagesLocal(contact.id, setOf(msg.uid))
                                    contextMenuMsgUid = null
                                },
                            )
                        }
                    }
                    if (selectedUids.isNotEmpty() && msg.outgoing) {
                        Text(if (isSelected) "☑" else "☐", color = palette.accent, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }

        // Выдвижная панель смайлов и классических Колобков ICQ
        if (showSmileyPicker) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
            SmileyPickerPanel(
                selectedTab = smileyTab,
                onSelectTab = { smileyTab = it },
                onPick = { token -> draft = if (draft.isEmpty() || draft.endsWith(" ")) "$draft$token " else "$draft $token " },
                onClose = { showSmileyPicker = false },
            )
        }

        // Composer
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
        Row(
            modifier = Modifier.fillMaxWidth().background(palette.background).padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (showSmileyPicker) palette.accentSoft else palette.surface)
                    .clickable { showSmileyPicker = !showSmileyPicker },
                contentAlignment = Alignment.Center,
            ) {
                Text("☺", color = if (showSmileyPicker) palette.accent else palette.textPrimary, fontSize = 17.sp)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth().onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter) && !ev.isShiftPressed) {
                            if (draft.isNotBlank()) { store.sendMessage(draft); draft = ""; showSmileyPicker = false }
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
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
                    .clickable {
                        if (draft.isNotBlank()) { store.sendMessage(draft); draft = ""; showSmileyPicker = false }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("↑", color = Color(0xFF04210F), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MessageMetaRow(
    msg: MessageUi,
    showBadges: Boolean,
    palette: dev.jimmnext.designsystem.JimmColors,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBadges) {
            ProtocolBadge(protocolLabel(msg.protocolId), protocolColor(msg.protocolId, palette))
        }
        Text(msg.timeLabel, color = palette.textSecondary, fontSize = 9.5.sp, lineHeight = 11.sp)
        if (msg.outgoing) {
            val tick = when (msg.ackLevel) { 2 -> "✓✓"; 1 -> "✓"; else -> "·" }
            Text(
                tick,
                color = if (msg.ackLevel == 2) palette.accent else palette.textSecondary,
                fontSize = 10.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private val CLASSIC_ICQ_SMILEYS = listOf(
    "😊" to ":-)", "😉" to ";-)", "😄" to ":-D", "😎" to "B-)",
    "😮" to "O_o", "👍" to "*THUMBS UP*", "☕" to "*DRINK*", "😍" to "*IN LOVE*",
    "😢" to ":'(", "😡" to ">:-(", "😜" to ":-P", "😇" to "O:-)",
    "🤔" to "*THINK*", "🎉" to "*YAHOO*", "🔥" to "*FIRE*", "❤️" to "<3",
    "😂" to "*ROFL*", "😴" to "*SLEEP*", "🙌" to "*BRAVO*", "🤝" to "*OK*",
    "🍺" to "*BEER*", "🎵" to "*MUSIC*", "💻" to "*WORK*", "👋" to "*HI*",
)

private val QUICK_EMOJIS = listOf(
    "😀", "😂", "🥰", "😎", "🤩", "🤔", "😴", "🤯",
    "🥳", "😭", "😡", "👍", "👎", "👏", "🙏", "🔥",
    "❤️", "💯", "✨", "🎉", "🚀", "☕", "🍕", "🍺",
    "💻", "📱", "🎮", "🎧", "🚗", "🏠", "🌙", "⚡",
)

@Composable
private fun SmileyPickerPanel(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalJimmColors.current
    Column(
        modifier = Modifier.fillMaxWidth().background(palette.background).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Классика ICQ (Колобки)", "Эмодзи").forEachIndexed { idx, title ->
                    val on = idx == selectedTab
                    Text(
                        title,
                        color = if (on) palette.accent else palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (on) palette.accentSoft else palette.surface)
                            .clickable { onSelectTab(idx) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Text("✕", color = palette.textSecondary, fontSize = 12.sp, modifier = Modifier.clickable(onClick = onClose).padding(4.dp))
        }

        if (selectedTab == 0) {
            CLASSIC_ICQ_SMILEYS.chunked(6).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { (icon, code) ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surface)
                                .clickable { onPick(icon) }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(icon, fontSize = 15.sp)
                            Text(code, color = palette.textSecondary, fontSize = 8.sp, maxLines = 1, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        } else {
            QUICK_EMOJIS.chunked(8).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surface)
                                .clickable { onPick(emoji) }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(emoji, fontSize = 16.sp)
                        }
                    }
                }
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
