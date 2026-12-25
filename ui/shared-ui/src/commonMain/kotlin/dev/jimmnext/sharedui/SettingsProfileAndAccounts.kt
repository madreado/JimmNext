package dev.jimmnext.sharedui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.AvatarColors
import dev.jimmnext.designsystem.JimmAvatar
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.domain.ProtocolId

@Composable
internal fun SettingsProfileTab(
    state: MessengerUiState,
    store: MessengerStore,
    avatarLoader: (String) -> ImageBitmap?,
    onPickAvatarFile: ((String) -> Unit) -> Unit,
) {
    val palette = LocalJimmColors.current
    val profile = state.selfProfile
    val bitmap = remember(profile.avatarImagePath) { profile.avatarImagePath?.let(avatarLoader) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (bitmap != null) {
                Image(bitmap, contentDescription = "Аватар", contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp).clip(CircleShape))
            } else {
                JimmAvatar((profile.nickname.ifBlank { state.selfUin }).take(2), AvatarColors(palette.accent, Color(0xFF0EA5E9)), palette.statusOnline, size = 56.dp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("UIN ${state.selfUin}", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { onPickAvatarFile { path -> store.updateSelfProfile { it.copy(avatarImagePath = path) } } },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                    ) { Text("📷 Выбрать фото", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
                    if (profile.avatarImagePath != null) {
                        OutlinedButton(onClick = { store.updateSelfProfile { it.copy(avatarImagePath = null) } }, shape = RoundedCornerShape(10.dp)) {
                            Text("Убрать", color = palette.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        OutlinedTextField(value = profile.nickname, onValueChange = { v -> store.updateSelfProfile { it.copy(nickname = v) } }, label = { Text("Никнейм") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = profile.firstName, onValueChange = { v -> store.updateSelfProfile { it.copy(firstName = v) } }, label = { Text("Имя") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
            OutlinedTextField(value = profile.city, onValueChange = { v -> store.updateSelfProfile { it.copy(city = v) } }, label = { Text("Город") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = profile.about, onValueChange = { v -> store.updateSelfProfile { it.copy(about = v) } }, label = { Text("О себе / Био (ICQ Meta 0x0015)") }, maxLines = 3, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
        Text(
            "Анкета и аватар применяются локально сразу. Выгрузка на сервер icq.jimm.online (ICQ Meta 0x0015 + BART 0x0010) подключается следующим этапом.",
            color = palette.textSecondary,
            fontSize = 10.5.sp,
        )
    }
}

@Composable
internal fun SettingsAccountsTab(state: MessengerUiState, store: MessengerStore) {
    val palette = LocalJimmColors.current
    var showAddForm by remember { mutableStateOf(false) }
    var proto by remember { mutableStateOf(ProtocolId.OSCAR) }
    var address by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("icq.jimm.online") }
    var port by remember { mutableStateOf("5193") }
    var useTls by remember { mutableStateOf(true) }

    fun submit() {
        if (address.isBlank()) return
        val p = port.toIntOrNull() ?: if (useTls) 5193 else 5190
        if (proto == ProtocolId.OSCAR) {
            if (password.isBlank()) return
            store.connectLive(LoginConnectionRequest(address.trim(), password, host.trim(), p, useTls))
        } else {
            store.registerPendingProtocolAccount(proto, address.trim(), host.trim(), p, useTls)
            showAddForm = false; address = ""; password = ""
        }
    }

    val accounts = state.savedAccounts.ifEmpty {
        listOf(SavedAccountUi("cur", ProtocolId.OSCAR, state.selfUin, "icq.jimm.online", 5193, true, active = true))
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        accounts.forEach { acc ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (acc.active) palette.accentSoft else palette.surface)
                    .border(1.dp, if (acc.active) palette.accent else palette.border, RoundedCornerShape(12.dp))
                    .clickable { if (!acc.active && acc.protocolId == ProtocolId.OSCAR) store.switchSavedAccount(acc.id) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("${protocolLabel(acc.protocolId)} · ${acc.uin}", color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("${if (acc.useTls) "TLS" else "TCP"} · ${acc.host}:${acc.port}", color = if (acc.active) palette.accent else palette.textSecondary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                }
                Text(if (acc.active) "Активен" else acc.statusNote, color = if (acc.active) palette.accent else palette.textSecondary, fontSize = 10.5.sp)
            }
        }

        if (showAddForm) {
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.surface).padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(ProtocolId.OSCAR to "ICQ (живой)", ProtocolId.XMPP to "XMPP", ProtocolId.MATRIX to "Matrix", ProtocolId.MESH to "Mesh").forEach { (id, label) ->
                        val on = proto == id
                        Box(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (on) palette.accentSoft else palette.background).clickable {
                                proto = id
                                when (id) {
                                    ProtocolId.OSCAR -> { host = "icq.jimm.online"; port = "5193" }
                                    ProtocolId.XMPP -> { host = "jabber.org"; port = "5222" }
                                    ProtocolId.MATRIX -> { host = "matrix.org"; port = "443" }
                                    else -> { host = "lan-mesh"; port = "0" }
                                }
                            }.padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (on) palette.accent else palette.textSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(if (proto == ProtocolId.OSCAR) "UIN" else "JID / Адрес") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = password, onValueChange = { password = it }, label = { Text("Пароль") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) { submit(); true } else false
                        },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Сервер") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1.5f))
                    OutlinedTextField(value = port, onValueChange = { port = it.filter(Char::isDigit) }, label = { Text("Порт") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(0.7f))
                    Switch(checked = useTls, onCheckedChange = { useTls = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = ::submit, enabled = address.isNotBlank() && (proto != ProtocolId.OSCAR || password.isNotBlank()), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)), modifier = Modifier.weight(1f)) {
                        Text(if (proto == ProtocolId.OSCAR) "Подключить" else "Сохранить профиль", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(onClick = { showAddForm = false }, shape = RoundedCornerShape(10.dp)) { Text("Отмена", color = palette.textSecondary, fontSize = 11.5.sp) }
                }
            }
        } else {
            Button(onClick = { showAddForm = true }, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)), modifier = Modifier.fillMaxWidth()) {
                Text("+ Добавить аккаунт (OSCAR / XMPP / Matrix / Mesh)", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        OutlinedButton(onClick = store::logout, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
            Text("Отключиться и вернуться к экрану входа", color = palette.statusDnd, fontSize = 11.5.sp)
        }
    }
}
