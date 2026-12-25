package dev.jimmnext.sharedui

import androidx.compose.runtime.Immutable
import dev.jimmnext.designsystem.JimmDensityMode
import dev.jimmnext.designsystem.JimmMetrics
import dev.jimmnext.designsystem.JimmVisualStyle
import dev.jimmnext.domain.AdapterConnectionState
import dev.jimmnext.domain.ClientMessageId
import dev.jimmnext.domain.OutboundMessage
import dev.jimmnext.domain.PeerId
import dev.jimmnext.domain.ProtocolAdapter
import dev.jimmnext.domain.ProtocolCapabilities
import dev.jimmnext.domain.ProtocolId
import dev.jimmnext.domain.TransportEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Конфигурация подключения с экрана входа (передаётся фабрике адаптера из apps:desktopApp / apps:androidApp).
 */
@Immutable
data class LoginConnectionRequest(
    val uin: String,
    val password: String,
    val host: String = "icq.jimm.online",
    val port: Int = 5193,
    val useTls: Boolean = true,
    val useRoastedAuth: Boolean = false,
)

@Immutable
data class MessageUi(
    /** Гарантированно уникальный ключ для LazyColumn (боты icq.jimm.online шлют cookie = 0000000000000000). */
    val uid: String,
    /** Протокольный cookie/ID для матчинга SERVER_ACK. */
    val protocolMsgId: String,
    val outgoing: Boolean,
    val text: String,
    val protocolId: ProtocolId,
    val timeLabel: String,
    val ackLevel: Int = 0, // 0 = pending, 1 = server ack, 2 = delivered
    val tags: List<String> = emptyList(),
    val revisionNote: String? = null,
)

@Immutable
data class ContactUi(
    val id: String,
    val peerId: PeerId,
    val displayName: String,
    val groupId: String,
    val statusCode: String = "OFFLINE",
    val xStatus: String = "",
    val clientLabel: String = "OSCAR",
    val capabilitiesSummary: String? = null,
    val routes: List<PeerId> = listOf(peerId),
    val activeRouteIndex: Int = 0,
    val unreadCount: Int = 0,
    val isTyping: Boolean = false,
)

@Immutable
data class FolderUi(
    val id: String,
    val title: String,
)

@Immutable
data class SavedAccountUi(
    val id: String,
    val uin: String,
    val host: String,
    val port: Int,
    val useTls: Boolean,
    val active: Boolean,
)

@Immutable
data class MessengerUiState(
    val isLoggedIn: Boolean = false,
    val isDemoMode: Boolean = false,
    val isConnecting: Boolean = false,
    val selfUin: String = "900900",
    val selfServerLabel: String = "TLS · icq.jimm.online:5193",
    val selfXStatus: String = "☕ Кофе",
    val savedAccounts: List<SavedAccountUi> = emptyList(),
    val connectionError: String? = null,
    val capabilities: ProtocolCapabilities = ProtocolCapabilities.OSCAR_BASE,
    val folders: List<FolderUi> = listOf(FolderUi("all", "Все")),
    val selectedFolderIndex: Int = 0,
    val searchQuery: String = "",
    val contacts: List<ContactUi> = emptyList(),
    val activeContactId: String? = null,
    val messagesByContact: Map<String, List<MessageUi>> = emptyMap(),
    val showContactDrawer: Boolean = false,
    val showSettingsModal: Boolean = false,
    val showPresenceSheet: Boolean = false,
    val labLines: List<String> = emptyList(),
    val visualStyle: JimmVisualStyle = JimmVisualStyle.NEO_JIMM_PRO,
    val darkTheme: Boolean = true,
    val metrics: JimmMetrics = JimmMetrics(),
)

/**
 * Единый KMP UDF-контроллер экранов входа, списка чатов, переписки, карточки контакта и Lab.
 * Не знает о конкретных реализациях oscar-core — работает только через ProtocolAdapter (ADR-005).
 */
class MessengerStore(
    private val scope: CoroutineScope,
    private val adapterFactory: (LoginConnectionRequest, onLabLine: (String) -> Unit) -> ProtocolAdapter,
    private val timeLabelProvider: () -> String = { "сейчас" },
) {
    private val _state = MutableStateFlow(MessengerUiState())
    val state: StateFlow<MessengerUiState> = _state.asStateFlow()

    private var adapter: ProtocolAdapter? = null
    private var collectorJobs: List<Job> = emptyList()
    private var localMsgCounter: Long = 1L
    private val sessionAccounts = linkedMapOf<String, LoginConnectionRequest>()

    fun connectLive(request: LoginConnectionRequest) {
        disconnect()
        val accKey = "${request.uin.trim()}@${request.host}:${request.port}"
        sessionAccounts[accKey] = request
        val accountList = sessionAccounts.map { (k, r) ->
            SavedAccountUi(k, r.uin.trim(), r.host, r.port, r.useTls, active = k == accKey)
        }
        _state.update {
            it.copy(
                isConnecting = true,
                isDemoMode = false,
                connectionError = null,
                showSettingsModal = false,
                selfUin = request.uin.trim(),
                selfServerLabel = "${if (request.useTls) "TLS" else "TCP (open)"} · ${request.host}:${request.port}",
                savedAccounts = accountList,
                contacts = emptyList(),
                activeContactId = null,
                messagesByContact = emptyMap(),
                labLines = listOf("→ CONNECT ${request.host}:${request.port} tls=${request.useTls} uin=${request.uin.trim()}"),
            )
        }
        val created = adapterFactory(request) { line -> appendLabLine(line) }
        adapter = created

        val stateJob = scope.launch {
            created.connectionState.collect { st ->
                when (st) {
                    AdapterConnectionState.Connecting -> _state.update { it.copy(isConnecting = true, connectionError = null) }
                    is AdapterConnectionState.Online -> _state.update {
                        it.copy(
                            isConnecting = false,
                            isLoggedIn = true,
                            selfUin = st.selfAddress,
                            capabilities = st.capabilities,
                            connectionError = null,
                        )
                    }
                    is AdapterConnectionState.Error -> _state.update {
                        it.copy(isConnecting = false, connectionError = st.reason)
                    }
                    AdapterConnectionState.Disconnected -> _state.update {
                        it.copy(isConnecting = false)
                    }
                }
            }
        }
        val eventsJob = scope.launch {
            created.events.collect { handleTransportEvent(it) }
        }
        val connectJob = scope.launch { created.connect() }
        collectorJobs = listOf(stateJob, eventsJob, connectJob)
    }

    fun enterDemoMode(uin: String = "900900") {
        disconnect()
        val alexPeer = PeerId(ProtocolId.OSCAR, "900901")
        val katePeer = PeerId(ProtocolId.MESH, "mesh:0x4B12")
        val qipPeer = PeerId(ProtocolId.OSCAR, "31337")
        val demoContacts = listOf(
            ContactUi(
                id = alexPeer.rawAddress,
                peerId = alexPeer,
                displayName = "Алексей (Мета-контакт)",
                groupId = "work",
                statusCode = "ONLINE",
                xStatus = "💻 Кодю KMP",
                clientLabel = "JimmNext · JOP/1 E2E",
                capabilitiesSummary = "JimmNext v1.0 · JOP/1 · UTF-16BE · BART",
                routes = listOf(alexPeer, PeerId(ProtocolId.XMPP, "alex@jabber.org"), PeerId(ProtocolId.MESH, "LAN Direct")),
            ),
            ContactUi(
                id = katePeer.rawAddress,
                peerId = katePeer,
                displayName = "Катя · Семья",
                groupId = "family",
                statusCode = "ONLINE",
                xStatus = "🎧 Музыка",
                clientLabel = "JimmNext · Mesh Direct",
                capabilitiesSummary = "LAN/BLE Mesh · JOP/1 E2E",
                routes = listOf(katePeer, PeerId(ProtocolId.OSCAR, "900902")),
                unreadCount = 1,
            ),
            ContactUi(
                id = qipPeer.rawAddress,
                peerId = qipPeer,
                displayName = "XaTTaB (31337)",
                groupId = "work",
                statusCode = "AWAY",
                xStatus = "🛠 Паяю",
                clientLabel = "QIP 2005 (CP1251)",
                capabilitiesSummary = "563fc8090b6f41bd · Legacy CP1251",
            ),
        )
        _state.update {
            it.copy(
                isLoggedIn = true,
                isDemoMode = true,
                isConnecting = false,
                selfUin = uin.ifBlank { "900900" },
                selfServerLabel = "DEMO · Neo-Jimm Pro",
                connectionError = null,
                folders = listOf(FolderUi("all", "Все"), FolderUi("work", "Работа"), FolderUi("family", "Семья")),
                selectedFolderIndex = 0,
                contacts = demoContacts,
                activeContactId = alexPeer.rawAddress,
                messagesByContact = mapOf(
                    alexPeer.rawAddress to listOf(
                        MessageUi("demo-1", "demo-1", false, "Привет! Это живой Compose Multiplatform клиент JimmNext на Neo-Jimm Pro Dark.", ProtocolId.OSCAR, "14:01"),
                        MessageUi("demo-2", "demo-2", true, "Отлично! Кликни по аватарке сверху — откроется карточка контакта, а слева есть ⚙ Настройки и Lab.", ProtocolId.OSCAR, "14:02", ackLevel = 2, tags = listOf("🤝 Договорённость")),
                    ),
                    katePeer.rawAddress to listOf(
                        MessageUi("demo-3", "demo-3", false, "LAN/BLE Mesh готов к работе без интернета ✨", ProtocolId.MESH, "13:50"),
                    ),
                    qipPeer.rawAddress to listOf(
                        MessageUi("demo-4", "demo-4", false, "О-оу! Проверка совместимости со старым QIP 2005 (CP1251).", ProtocolId.OSCAR, "12:15"),
                    ),
                ),
                labLines = listOf(
                    "← FLAP ch=01 seq=100 HELLO (demo)",
                    "→ SNAC 0x0017/0x0002 BUCP_LOGIN tlv[0x0025]=[REDACTED]",
                    "← SNAC 0x0017/0x0003 BOS_REDIRECT tlv[0x0006]=[REDACTED]",
                    "← SNAC 0x0013/0x0006 SSI_ROSTER (items=3)",
                ),
            )
        }
    }

    fun sendMessage(text: String) {
        val clean = text.trim()
        val cur = _state.value
        val active = cur.contacts.firstOrNull { it.id == cur.activeContactId } ?: return
        if (clean.isEmpty()) return

        val route = active.routes.getOrElse(active.activeRouteIndex) { active.peerId }
        val localUid = "msg-${localMsgCounter++}"
        val msg = MessageUi(
            uid = localUid,
            protocolMsgId = localUid,
            outgoing = true,
            text = clean,
            protocolId = route.protocolId,
            timeLabel = timeLabelProvider(),
            ackLevel = if (cur.isDemoMode) 2 else 0,
        )
        appendMessage(active.id, msg)

        val liveAdapter = adapter
        if (liveAdapter != null && !cur.isDemoMode) {
            scope.launch {
                val res = liveAdapter.send(
                    OutboundMessage(
                        accountId = liveAdapter.accountId,
                        peerId = route,
                        clientMessageId = ClientMessageId(localUid),
                        text = clean,
                    )
                )
                res.onSuccess { cookieId ->
                    updateMessageCookieAndAck(active.id, localUid, cookieId.value, ackLevel = 1)
                }.onFailure { err ->
                    appendLabLine("! SEND FAILED: ${err.message}")
                }
            }
        }
    }

    fun addOrOpenContactByUin(uin: String) {
        val clean = uin.trim()
        if (clean.isEmpty()) return
        val existing = _state.value.contacts.firstOrNull { it.id == clean }
        if (existing != null) {
            selectContact(existing.id)
            return
        }
        val peer = PeerId(ProtocolId.OSCAR, clean)
        val created = ContactUi(id = clean, peerId = peer, displayName = "UIN $clean", groupId = "all")
        _state.update { it.copy(contacts = listOf(created) + it.contacts, activeContactId = clean, showContactDrawer = false) }
    }

    fun selectFolder(index: Int) = _state.update { it.copy(selectedFolderIndex = index) }
    fun updateSearch(query: String) = _state.update { it.copy(searchQuery = query) }
    fun selectContact(contactId: String?) = _state.update { st ->
        st.copy(
            activeContactId = contactId,
            showContactDrawer = false,
            contacts = st.contacts.map { if (it.id == contactId) it.copy(unreadCount = 0) else it },
        )
    }
    fun toggleContactDrawer(show: Boolean) = _state.update { it.copy(showContactDrawer = show) }
    fun toggleSettingsModal(show: Boolean) = _state.update { it.copy(showSettingsModal = show) }
    fun togglePresenceSheet(show: Boolean) = _state.update { it.copy(showPresenceSheet = show) }
    fun setSelfXStatus(label: String) = _state.update { it.copy(selfXStatus = label, showPresenceSheet = false) }
    fun switchActiveContactRoute(routeIndex: Int) = _state.update { st ->
        val id = st.activeContactId ?: return@update st
        st.copy(contacts = st.contacts.map { c ->
            if (c.id == id && routeIndex in c.routes.indices) c.copy(activeRouteIndex = routeIndex) else c
        })
    }
    fun toggleMessageTag(contactId: String, messageUid: String, tag: String) = _state.update { st ->
        val list = st.messagesByContact[contactId].orEmpty().map { m ->
            if (m.uid != messageUid) m
            else m.copy(tags = if (tag in m.tags) m.tags - tag else m.tags + tag)
        }
        st.copy(messagesByContact = st.messagesByContact + (contactId to list))
    }

    fun deleteMessagesLocal(contactId: String, uids: Set<String>) = _state.update { st ->
        if (uids.isEmpty()) return@update st
        val remaining = st.messagesByContact[contactId].orEmpty().filterNot { it.uid in uids }
        st.copy(messagesByContact = st.messagesByContact + (contactId to remaining))
    }
    fun switchSavedAccount(accountId: String) {
        val req = sessionAccounts[accountId] ?: return
        connectLive(req)
    }

    fun setThemeStyle(style: JimmVisualStyle, dark: Boolean) = _state.update { it.copy(visualStyle = style, darkTheme = dark) }
    fun setDensityMode(mode: JimmDensityMode) = _state.update { it.copy(metrics = it.metrics.copy(density = mode)) }
    fun toggleProtocolBadges() = _state.update { it.copy(metrics = it.metrics.copy(showProtocolBadges = !it.metrics.showProtocolBadges)) }
    fun toggleReducedMotion() = _state.update { it.copy(metrics = it.metrics.copy(reducedMotion = !it.metrics.reducedMotion)) }

    fun logout() {
        disconnect()
        _state.update { it.copy(isLoggedIn = false, isDemoMode = false, showSettingsModal = false, showContactDrawer = false) }
    }

    fun disconnect() {
        val current = adapter
        adapter = null
        collectorJobs.forEach { it.cancel() }
        collectorJobs = emptyList()
        if (current != null) {
            scope.launch { runCatching { current.disconnect() } }
        }
    }

    private fun handleTransportEvent(event: TransportEvent) {
        when (event) {
            is TransportEvent.RosterSynced -> {
                val folders = listOf(FolderUi("all", "Все")) + event.groups.map { FolderUi(it.id, it.name) }
                val contacts = event.contacts.map { rc ->
                    ContactUi(
                        id = rc.peerId.rawAddress,
                        peerId = rc.peerId,
                        displayName = rc.displayName.ifBlank { rc.peerId.rawAddress },
                        groupId = rc.groupId ?: "all",
                    )
                }.distinctBy { it.id }
                _state.update { st ->
                    st.copy(
                        folders = folders,
                        contacts = contacts,
                        activeContactId = st.activeContactId ?: contacts.firstOrNull()?.id,
                    )
                }
                appendLabLine("← SSI_ROSTER groups=${event.groups.size} contacts=${event.contacts.size}")
            }
            is TransportEvent.PresenceUpdated -> {
                _state.update { st ->
                    st.copy(contacts = st.contacts.map { c ->
                        if (c.id == event.peer.rawAddress) c.copy(
                            statusCode = event.statusCode,
                            clientLabel = event.clientLabel ?: c.clientLabel,
                            capabilitiesSummary = event.capabilitiesSummary ?: c.capabilitiesSummary,
                        ) else c
                    })
                }
            }
            is TransportEvent.MessageArrived -> {
                val senderId = event.sender.rawAddress
                if (_state.value.contacts.none { it.id == senderId }) {
                    addOrOpenContactByUin(senderId)
                }
                appendMessage(
                    senderId,
                    MessageUi(
                        uid = "msg-${localMsgCounter++}",
                        protocolMsgId = event.clientMessageId.value,
                        outgoing = false,
                        text = event.text,
                        protocolId = event.sender.protocolId,
                        timeLabel = if (event.isOffline) "offline" else timeLabelProvider(),
                    ),
                )
            }
            is TransportEvent.MessageAcked -> {
                updateMessageCookieAndAck(
                    contactId = event.peer.rawAddress,
                    uidOrCookie = event.clientMessageId.value,
                    newCookie = event.clientMessageId.value,
                    ackLevel = if (event.deliveredToClient) 2 else 1,
                )
            }
            is TransportEvent.TypingUpdated -> {
                _state.update { st ->
                    st.copy(contacts = st.contacts.map { c ->
                        if (c.id == event.peer.rawAddress) c.copy(isTyping = event.isTyping) else c
                    })
                }
            }
            is TransportEvent.DiagnosticNotice -> appendLabLine("! ${event.message}")
        }
    }

    private fun appendMessage(contactId: String, message: MessageUi) {
        _state.update { st ->
            val updated = st.messagesByContact[contactId].orEmpty() + message
            val bumpUnread = !message.outgoing && st.activeContactId != contactId
            st.copy(
                messagesByContact = st.messagesByContact + (contactId to updated),
                contacts = st.contacts.map { c ->
                    if (c.id == contactId && bumpUnread) c.copy(unreadCount = c.unreadCount + 1) else c
                },
            )
        }
    }

    private fun updateMessageCookieAndAck(contactId: String, uidOrCookie: String, newCookie: String, ackLevel: Int) {
        _state.update { st ->
            val list = st.messagesByContact[contactId].orEmpty().map { m ->
                if (m.uid == uidOrCookie || (m.outgoing && m.protocolMsgId == uidOrCookie)) {
                    m.copy(protocolMsgId = newCookie, ackLevel = maxOf(m.ackLevel, ackLevel))
                } else m
            }
            st.copy(messagesByContact = st.messagesByContact + (contactId to list))
        }
    }

    private fun appendLabLine(line: String) {
        _state.update { st -> st.copy(labLines = (st.labLines + line).takeLast(120)) }
    }
}
