package dev.jimmnext.sharedui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.AnimatedKolobok
import dev.jimmnext.designsystem.AvatarColors
import dev.jimmnext.designsystem.ElasticFolderTabs
import dev.jimmnext.designsystem.JimmAvatar
import dev.jimmnext.designsystem.JimmMotion
import dev.jimmnext.designsystem.JimmTheme
import dev.jimmnext.designsystem.KolobokCatalog
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.LocalJimmMetrics
import dev.jimmnext.designsystem.ProtocolBadge
import dev.jimmnext.designsystem.ProtocolBadgeStyle
import dev.jimmnext.designsystem.jimmBubbleShape
import dev.jimmnext.domain.ProtocolId

@Composable
fun JimmNextApp(
    store: MessengerStore,
    avatarLoader: (String) -> ImageBitmap? = { null },
    onPickAvatarFile: ((String) -> Unit) -> Unit = {},
    onPickWavFile: ((String) -> Unit) -> Unit = {},
    onPickKolobokFolder: ((String) -> Unit) -> Unit = {},
) {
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
            MessengerShell(
                state = state,
                store = store,
                avatarLoader = avatarLoader,
                onPickAvatarFile = onPickAvatarFile,
                onPickWavFile = onPickWavFile,
                onPickKolobokFolder = onPickKolobokFolder,
            )
        }
    }
}

@Composable
private fun MessengerShell(
    state: MessengerUiState,
    store: MessengerStore,
    avatarLoader: (String) -> ImageBitmap?,
    onPickAvatarFile: ((String) -> Unit) -> Unit,
    onPickWavFile: ((String) -> Unit) -> Unit,
    onPickKolobokFolder: ((String) -> Unit) -> Unit,
) {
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
                SidebarPane(state = state, store = store, avatarLoader = avatarLoader, modifier = Modifier.fillMaxSize())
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
                    avatarLoader = avatarLoader,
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

        val animDuration = if (state.metrics.reducedMotion) 1 else 210
        AnimatedVisibility(
            visible = state.showContactDrawer && activeContact != null,
            enter = slideInHorizontally(tween(animDuration)) { it / 2 } + fadeIn(tween(animDuration)),
            exit = slideOutHorizontally(tween(animDuration)) { it / 2 } + fadeOut(tween(animDuration)),
        ) {
            activeContact?.let { c ->
                ContactInfoDrawer(
                    contact = c,
                    folders = state.folders,
                    messages = state.messagesByContact[c.id].orEmpty(),
                    isCompact = isCompact,
                    onSelectRoute = store::switchActiveContactRoute,
                    onToggleMute = { store.toggleMuteContact(c.id) },
                    onTogglePin = { store.togglePinContact(c.id) },
                    onMoveToFolder = { fid -> store.moveContactToFolder(c.id, fid) },
                    onBan = { store.banContact(c.id) },
                    onDelete = { store.deleteContact(c.id) },
                    onClose = { store.toggleContactDrawer(false) },
                )
            }
        }
        AnimatedVisibility(
            visible = state.showSettingsModal,
            enter = scaleIn(tween(animDuration), initialScale = 0.94f) + fadeIn(tween(animDuration)),
            exit = scaleOut(tween(animDuration), targetScale = 0.96f) + fadeOut(tween(animDuration)),
        ) {
            SettingsAndLabModal(
                state = state,
                store = store,
                avatarLoader = avatarLoader,
                onPickAvatarFile = onPickAvatarFile,
                onPickWavFile = onPickWavFile,
                onPickKolobokFolder = onPickKolobokFolder,
            )
        }
        AnimatedVisibility(
            visible = state.showPresenceSheet,
            enter = scaleIn(tween(animDuration), initialScale = 0.94f) + fadeIn(tween(animDuration)),
            exit = scaleOut(tween(animDuration), targetScale = 0.96f) + fadeOut(tween(animDuration)),
        ) {
            PresenceQuickModal(
                currentMainStatus = state.selfMainStatus,
                currentXStatus = state.selfXStatus,
                onPickMainStatus = store::setSelfMainStatus,
                onPickXStatus = store::setSelfXStatus,
                onClose = { store.togglePresenceSheet(false) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SidebarPane(
    state: MessengerUiState,
    store: MessengerStore,
    avatarLoader: (String) -> ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalJimmColors.current
    val metrics = LocalJimmMetrics.current
    val activeFolderId = state.folders.getOrNull(state.selectedFolderIndex)?.id ?: "all"
    val bannedSet = remember(state.privacySettings.banned) { state.privacySettings.banned.map { it.address }.toSet() }
    var contactMenuId by remember { mutableStateOf<String?>(null) }
    var showNewFolderRow by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    val selfAvatarBitmap = remember(state.selfProfile.avatarImagePath) {
        state.selfProfile.avatarImagePath?.let(avatarLoader)
    }

    val filteredContacts = remember(state.contacts, activeFolderId, state.searchQuery, bannedSet, state.privacySettings.hideBannedCompletely) {
        val q = state.searchQuery.trim().lowercase()
        state.contacts
            .filter { c ->
                val notHiddenBan = !(state.privacySettings.hideBannedCompletely && c.id in bannedSet)
                notHiddenBan &&
                    (activeFolderId == "all" || c.groupId == activeFolderId) &&
                    (q.isEmpty() || c.displayName.lowercase().contains(q) || c.id.lowercase().contains(q))
            }
            .sortedByDescending { it.isPinned }
    }

    Column(modifier = modifier.background(palette.background)) {
        // Self Header + Settings button
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { store.togglePresenceSheet(true) }
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (selfAvatarBitmap != null) {
                    Box(modifier = Modifier.size(38.dp)) {
                        Image(
                            bitmap = selfAvatarBitmap,
                            contentDescription = "Мой аватар",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize().clip(CircleShape),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(palette.background)
                                .padding(1.5.dp)
                                .clip(CircleShape)
                                .background(statusColorFor(state.selfMainStatus, palette)),
                        )
                    }
                } else {
                    JimmAvatar(
                        initials = (state.selfProfile.nickname.ifBlank { state.selfUin }).take(2),
                        avatarColors = AvatarColors(palette.accent, Color(0xFF0EA5E9)),
                        statusColor = statusColorFor(state.selfMainStatus, palette),
                        size = 38.dp,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            state.selfProfile.nickname.ifBlank { state.selfUin },
                            color = palette.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            state.selfXStatus,
                            color = palette.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    Text("${statusLabelFor(state.selfMainStatus)} · ${state.selfServerLabel}", color = palette.textSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(11.dp))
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
                .padding(horizontal = 10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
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
                    if (state.searchQuery.isEmpty()) Text("Поиск контакта или UIN...", color = palette.textSecondary, fontSize = 12.sp)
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

        Spacer(Modifier.height(6.dp))

        // Папки SSI + кнопка "+" создания своей папки
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ElasticFolderTabs(
                tabs = state.folders.map { it.title },
                selectedIndex = state.selectedFolderIndex,
                onSelect = store::selectFolder,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (showNewFolderRow) palette.accentSoft else palette.surface)
                    .clickable { showNewFolderRow = !showNewFolderRow },
                contentAlignment = Alignment.Center,
            ) {
                Text("+", color = if (showNewFolderRow) palette.accent else palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (showNewFolderRow) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surface)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    singleLine = true,
                    textStyle = TextStyle(color = palette.textPrimary, fontSize = 12.sp),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.weight(1f).onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                            if (newFolderName.isNotBlank()) { store.createFolder(newFolderName); newFolderName = ""; showNewFolderRow = false }
                            true
                        } else false
                    },
                    decorationBox = { inner ->
                        if (newFolderName.isEmpty()) Text("Новая папка (Enter)...", color = palette.textSecondary, fontSize = 11.5.sp)
                        inner()
                    },
                )
                Text(
                    "Создать",
                    color = palette.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        if (newFolderName.isNotBlank()) { store.createFolder(newFolderName); newFolderName = ""; showNewFolderRow = false }
                    },
                )
            }
        }

        Spacer(Modifier.height(6.dp))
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
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) palette.accentSoft else Color.Transparent)
                            .pointerInput(contact.id) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                            contactMenuId = contact.id
                                        }
                                    }
                                }
                            }
                            .combinedClickable(
                                onClick = { store.selectContact(contact.id) },
                                onLongClick = { contactMenuId = contact.id },
                            )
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
                                if (contact.isPinned) Text("📌", fontSize = 9.sp)
                                if (contact.isMuted) Text("🔇", fontSize = 9.sp)
                                if (metrics.protocolBadgeStyle != ProtocolBadgeStyle.HIDDEN) {
                                    ProtocolBadge(
                                        label = protocolLabel(route.protocolId),
                                        color = protocolColor(route.protocolId, palette),
                                        compactDot = metrics.protocolBadgeStyle == ProtocolBadgeStyle.DOT,
                                    )
                                }
                                if (contact.unreadCount > 0) {
                                    Box(
                                        modifier = Modifier.clip(CircleShape).background(if (contact.isMuted) palette.textSecondary else palette.accent).padding(horizontal = 5.dp, vertical = 0.5.dp),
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

                    // Контекстное меню контакта (ПКМ / долгое нажатие)
                    DropdownMenu(
                        expanded = contactMenuId == contact.id,
                        onDismissRequest = { contactMenuId = null },
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (contact.isPinned) "📌 Открепить" else "📌 Закрепить сверху", fontSize = 12.sp) },
                            onClick = { store.togglePinContact(contact.id); contactMenuId = null },
                        )
                        DropdownMenuItem(
                            text = { Text(if (contact.isMuted) "🔔 Включить звук" else "🔇 Замьютить (без звука)", fontSize = 12.sp) },
                            onClick = { store.toggleMuteContact(contact.id); contactMenuId = null },
                        )
                        state.folders.filter { it.id != "all" }.forEach { folder ->
                            val inFolder = contact.groupId == folder.id
                            DropdownMenuItem(
                                text = { Text("📁 В папку «${folder.title}»${if (inFolder) " ✓" else ""}", fontSize = 12.sp) },
                                onClick = { store.moveContactToFolder(contact.id, folder.id); contactMenuId = null },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("🚫 Забанить (в Чёрный список)", color = palette.statusAway, fontSize = 12.sp) },
                            onClick = { store.banContact(contact.id); contactMenuId = null },
                        )
                        DropdownMenuItem(
                            text = { Text("🗑 Удалить контакт", color = palette.statusDnd, fontSize = 12.sp) },
                            onClick = { store.deleteContact(contact.id); contactMenuId = null },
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
    var showChatSearch by remember(contact.id) { mutableStateOf(false) }
    var chatSearchQuery by remember(contact.id) { mutableStateOf("") }
    var searchHitPos by remember(contact.id) { mutableStateOf(0) }
    val activeRoute = contact.routes.getOrElse(contact.activeRouteIndex) { contact.peerId }
    val d = metrics.density

    val matchingIndices = remember(messages, chatSearchQuery) {
        val q = chatSearchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else messages.mapIndexedNotNull { i, m -> if (m.text.lowercase().contains(q)) i else null }
    }
    LaunchedEffect(searchHitPos, matchingIndices) {
        if (matchingIndices.isNotEmpty()) {
            val targetIdx = matchingIndices[searchHitPos.coerceIn(0, matchingIndices.lastIndex)]
            listState.animateScrollToItem(targetIdx)
        }
    }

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
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (contact.isMuted) Text("🔇", fontSize = 12.sp)
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (showChatSearch) palette.accentSoft else palette.surface)
                        .clickable {
                            showChatSearch = !showChatSearch
                            if (!showChatSearch) chatSearchQuery = ""
                        },
                    contentAlignment = Alignment.Center,
                ) { Text("🔍", fontSize = 12.sp) }
                ProtocolBadge(protocolLabel(activeRoute.protocolId), protocolColor(activeRoute.protocolId, palette), compactDot = false)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

        // Поиск внутри открытого диалога (с плавной GPU-анимацией)
        AnimatedVisibility(
            visible = showChatSearch,
            enter = expandVertically(tween(180)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.background)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("🔍", fontSize = 12.sp)
                    BasicTextField(
                        value = chatSearchQuery,
                        onValueChange = { chatSearchQuery = it; searchHitPos = 0 },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.textPrimary, fontSize = 12.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (chatSearchQuery.isEmpty()) Text("Поиск по сообщениям в чате...", color = palette.textSecondary, fontSize = 12.sp)
                            inner()
                        },
                    )
                    if (chatSearchQuery.isNotBlank()) {
                        Text(
                            if (matchingIndices.isEmpty()) "0" else "${searchHitPos.coerceIn(0, matchingIndices.lastIndex) + 1}/${matchingIndices.size}",
                            color = palette.accent,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                        if (matchingIndices.size > 1) {
                            Text("▲", color = palette.textPrimary, fontSize = 11.sp, modifier = Modifier.clickable { searchHitPos = (searchHitPos - 1 + matchingIndices.size) % matchingIndices.size }.padding(3.dp))
                            Text("▼", color = palette.textPrimary, fontSize = 11.sp, modifier = Modifier.clickable { searchHitPos = (searchHitPos + 1) % matchingIndices.size }.padding(3.dp))
                        }
                    }
                    Text("✕", color = palette.textSecondary, fontSize = 12.sp, modifier = Modifier.clickable { showChatSearch = false; chatSearchQuery = "" }.padding(3.dp))
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
            }
        }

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

        // Message Feed (date headers + live animated Koloboks + text selection + right-click menu)
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(d.bubbleGap),
        ) {
            items(messages.size, key = { messages[it].uid }, contentType = { if (messages[it].outgoing) "out" else "in" }) { index ->
                val msg = messages[index]
                val showDateHeader = index == 0 || messages[index - 1].dateLabel != msg.dateLabel
                val isSearchMatch = chatSearchQuery.isNotBlank() && msg.text.lowercase().contains(chatSearchQuery.trim().lowercase())
                val isSelected = msg.uid in selectedUids
                val kolobok = remember(msg.text) { KolobokCatalog.findByExactText(msg.text) }
                val isSingleEmoji = remember(msg.text) { kolobok == null && msg.text.trim().length in 1..4 && msg.text.trim().none { it.isLetterOrDigit() } }

                val enterProgress = remember(msg.uid) { Animatable(if (metrics.reducedMotion) 1f else 0f) }
                LaunchedEffect(msg.uid) {
                    if (enterProgress.value < 1f) {
                        enterProgress.animateTo(1f, animationSpec = JimmMotion.snappySpring(metrics.reducedMotion))
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val p = enterProgress.value
                            alpha = p.coerceIn(0f, 1f)
                            translationY = (1f - p) * 22f
                            val sc = 0.93f + 0.07f * p
                            scaleX = sc
                            scaleY = sc
                        },
                ) {
                    if (showDateHeader) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = msg.dateLabel,
                                color = palette.textSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.background.copy(alpha = 0.85f))
                                    .border(0.5.dp, palette.border, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 2.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    isSelected -> palette.accentSoft
                                    isSearchMatch -> palette.accent.copy(alpha = 0.12f)
                                    else -> Color.Transparent
                                }
                            )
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
                            val inlineMeta = kolobok == null && !isSingleEmoji && msg.text.length <= 34 && '\n' !in msg.text && msg.tags.isEmpty()
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 480.dp)
                                    .clip(shape)
                                    .background(if (msg.outgoing) palette.bubbleOutgoing else palette.bubbleIncoming)
                                    .then(if (isSelected || isSearchMatch) Modifier.border(1.dp, palette.accent, shape) else Modifier)
                                    .padding(horizontal = d.bubblePadH, vertical = d.bubblePadV),
                            ) {
                                when {
                                    kolobok != null -> {
                                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            AnimatedKolobok(kind = kolobok.kind, size = metrics.kolobokSizeDp.dp)
                                            MessageMetaRow(msg, metrics.protocolBadgeStyle, palette)
                                        }
                                    }
                                    isSingleEmoji -> {
                                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(msg.text.trim(), fontSize = (metrics.kolobokSizeDp * 0.85f).sp)
                                            MessageMetaRow(msg, metrics.protocolBadgeStyle, palette)
                                        }
                                    }
                                    inlineMeta -> {
                                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                            SelectionContainer {
                                                Text(
                                                    text = msg.text,
                                                    color = if (msg.outgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText,
                                                    fontSize = 13.sp,
                                                    lineHeight = 16.sp,
                                                )
                                            }
                                            MessageMetaRow(msg, metrics.protocolBadgeStyle, palette)
                                        }
                                    }
                                    else -> {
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
                                            MessageMetaRow(msg, metrics.protocolBadgeStyle, palette)
                                        }
                                    }
                                }
                            }

                            DropdownMenu(
                                expanded = contextMenuMsgUid == msg.uid,
                                onDismissRequest = { contextMenuMsgUid = null },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("📋 Копировать текст", fontSize = 12.sp) },
                                    onClick = { clipboard.setText(AnnotatedString(msg.text)); contextMenuMsgUid = null },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isSelected) "☐ Снять выделение" else "☑ Выделить сообщение", fontSize = 12.sp) },
                                    onClick = { toggleSelect(msg.uid); contextMenuMsgUid = null },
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
                                    onClick = { store.toggleMessageTag(contact.id, msg.uid, "🤝 Договорённость"); contextMenuMsgUid = null },
                                )
                                DropdownMenuItem(
                                    text = { Text("🔖 Тег «Закладка»", fontSize = 12.sp) },
                                    onClick = { store.toggleMessageTag(contact.id, msg.uid, "🔖 Закладка"); contextMenuMsgUid = null },
                                )
                                DropdownMenuItem(
                                    text = { Text("🗑 Удалить из ленты", color = palette.statusDnd, fontSize = 12.sp) },
                                    onClick = { store.deleteMessagesLocal(contact.id, setOf(msg.uid)); contextMenuMsgUid = null },
                                )
                            }
                        }
                        if (selectedUids.isNotEmpty() && msg.outgoing) {
                            Text(if (isSelected) "☑" else "☐", color = palette.accent, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }
        }

        // Выдвижная панель 36 анимированных Колобков и Эмодзи (плавное GPU-раскрытие)
        AnimatedVisibility(
            visible = showSmileyPicker,
            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(170)) + fadeOut(tween(150)),
        ) {
            Column {
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                SmileyPickerPanel(
                    selectedTab = smileyTab,
                    onSelectTab = { smileyTab = it },
                    instantSend = metrics.instantSendSmileys,
                    onPick = { token ->
                        if (metrics.instantSendSmileys) {
                            store.sendMessage(token)
                        } else {
                            draft = if (draft.isEmpty() || draft.endsWith(" ")) "$draft$token " else "$draft $token "
                        }
                    },
                    onClose = { showSmileyPicker = false },
                )
            }
        }

        // Composer + пружинный морфинг кнопки отправки
        val sendScale by animateFloatAsState(
            targetValue = if (draft.isNotBlank()) 1.06f else 0.92f,
            animationSpec = JimmMotion.snappySpring(metrics.reducedMotion),
            label = "sendBtnScale",
        )
        val sendRot by animateFloatAsState(
            targetValue = if (draft.isNotBlank()) 0f else -28f,
            animationSpec = JimmMotion.snappySpring(metrics.reducedMotion),
            label = "sendBtnRot",
        )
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
                    .graphicsLayer {
                        scaleX = sendScale
                        scaleY = sendScale
                        rotationZ = sendRot
                    }
                    .clip(CircleShape)
                    .background(if (draft.isNotBlank()) palette.accent else palette.surfaceVariant)
                    .clickable {
                        if (draft.isNotBlank()) { store.sendMessage(draft); draft = ""; showSmileyPicker = false }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("↑", color = if (draft.isNotBlank()) Color(0xFF04210F) else palette.textSecondary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MessageMetaRow(
    msg: MessageUi,
    badgeStyle: ProtocolBadgeStyle,
    palette: dev.jimmnext.designsystem.JimmColors,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (badgeStyle != ProtocolBadgeStyle.HIDDEN) {
            ProtocolBadge(
                label = protocolLabel(msg.protocolId),
                color = protocolColor(msg.protocolId, palette),
                compactDot = badgeStyle == ProtocolBadgeStyle.DOT,
            )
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

private val QUICK_EMOJIS = listOf(
    "😀", "😂", "🥰", "😎", "🤩", "🤔", "😴", "🤯", "🥳", "😭",
    "😡", "👍", "👎", "👏", "🙏", "🔥", "❤️", "💯", "✨", "🎉",
    "🚀", "☕", "🍕", "🍺", "💻", "📱", "🎮", "🎧", "🚗", "⚡",
)

@Composable
private fun SmileyPickerPanel(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    instantSend: Boolean,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalJimmColors.current
    val metrics = LocalJimmMetrics.current
    val pickerIconSize = metrics.kolobokSizeDp.coerceIn(28, 42).dp

    Column(
        modifier = Modifier.fillMaxWidth().background(palette.background).padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("Колобки (${KolobokCatalog.all.size})", "Эмодзи").forEachIndexed { idx, title ->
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
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    if (instantSend) "⚡ клик = сразу отправить" else "клик = вставить в текст",
                    color = palette.textSecondary,
                    fontSize = 10.sp,
                )
            }
            Text("✕", color = palette.textSecondary, fontSize = 12.sp, modifier = Modifier.clickable(onClick = onClose).padding(3.dp))
        }

        if (selectedTab == 0) {
            LazyColumn(modifier = Modifier.fillMaxWidth().height(168.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(KolobokCatalog.all.chunked(9)) { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { spec ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onPick(spec.code) }
                                    .padding(vertical = 3.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                AnimatedKolobok(kind = spec.kind, size = pickerIconSize)
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().height(140.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(QUICK_EMOJIS.chunked(10)) { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { emoji ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onPick(emoji) }
                                    .padding(vertical = 3.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(emoji, fontSize = (metrics.kolobokSizeDp * 0.65f).coerceIn(18f, 28f).sp)
                            }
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
