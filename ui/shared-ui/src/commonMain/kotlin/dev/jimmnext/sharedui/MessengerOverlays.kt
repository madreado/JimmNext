package dev.jimmnext.sharedui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.LocalJimmColors

private val SETTINGS_SECTIONS = listOf(
    "profile" to "👤 Профиль",
    "accounts" to "🔑 Аккаунты",
    "design" to "🎨 Дизайн",
    "sound" to "🔔 Звук «О-оу!»",
    "privacy" to "🛡 Бан-лист",
    "folders" to "📁 Папки",
    "lab" to "🧪 Протокол Lab",
)

@Composable
fun SettingsAndLabModal(
    state: MessengerUiState,
    store: MessengerStore,
    avatarLoader: (String) -> ImageBitmap? = { null },
    onPickAvatarFile: ((String) -> Unit) -> Unit = {},
    onPickWavFile: ((String) -> Unit) -> Unit = {},
    onPickKolobokFolder: ((String) -> Unit) -> Unit = {},
) {
    val palette = LocalJimmColors.current
    var section by remember { mutableStateOf("profile") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .clickable { store.toggleSettingsModal(false) },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(0.94f)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(palette.background)
                .border(1.dp, palette.border, RoundedCornerShape(22.dp))
                .clickable(enabled = false) {},
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⚙ Настройки JimmNext", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("✕", color = palette.textSecondary, fontSize = 14.sp, modifier = Modifier.clickable { store.toggleSettingsModal(false) }.padding(4.dp))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

            Row(modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
                // Левое меню разделов
                Column(
                    modifier = Modifier.width(154.dp).fillMaxHeight().background(palette.surface).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    SETTINGS_SECTIONS.forEach { (id, label) ->
                        val on = section == id
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) palette.accentSoft else Color.Transparent)
                                .clickable { section = id }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                label,
                                color = if (on) palette.accent else palette.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(palette.border))

                // Правая панель контента
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                ) {
                    when (section) {
                        "profile" -> SettingsProfileTab(state, store, avatarLoader, onPickAvatarFile)
                        "accounts" -> SettingsAccountsTab(state, store)
                        "design" -> SettingsDesignTab(state, store, onPickKolobokFolder)
                        "sound" -> SettingsSoundTab(state, store, onPickWavFile)
                        "privacy" -> SettingsPrivacyTab(state, store)
                        "folders" -> SettingsFoldersAndLabTab(isLab = false, state = state, store = store)
                        else -> SettingsFoldersAndLabTab(isLab = true, state = state, store = store)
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

private val MAIN_OSCAR_STATUSES = listOf(
    "ONLINE" to "🟢 В сети",
    "FREE_FOR_CHAT" to "💬 Поболтать",
    "AWAY" to "🟡 Отошёл",
    "OCCUPIED" to "🟠 Занят",
    "DND" to "🔴 Не беспок.",
    "INVISIBLE" to "🟣 Невидимый",
)

@Composable
fun PresenceQuickModal(
    currentMainStatus: String,
    currentXStatus: String,
    onPickMainStatus: (String) -> Unit,
    onPickXStatus: (String) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalJimmColors.current
    var customNote by remember { mutableStateOf("") }
    var selectedBase by remember { mutableStateOf(currentXStatus) }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.50f)).clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(22.dp))
                .background(palette.background)
                .border(1.dp, palette.border, RoundedCornerShape(22.dp))
                .clickable(enabled = false) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Статус и X-статус", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("✕", color = palette.textSecondary, fontSize = 14.sp, modifier = Modifier.clickable(onClick = onClose).padding(4.dp))
            }

            Text("Основной статус (отправляется на сервер OSCAR)", color = palette.textSecondary, fontSize = 11.5.sp)
            MAIN_OSCAR_STATUSES.chunked(3).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { (code, label) ->
                        val on = currentMainStatus.equals(code, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (on) palette.accentSoft else palette.surface)
                                .border(1.dp, if (on) palette.accent else palette.border, RoundedCornerShape(11.dp))
                                .clickable { onPickMainStatus(code) }
                                .padding(horizontal = 9.dp, vertical = 9.dp),
                        ) {
                            Text(label, color = if (on) palette.accent else palette.textPrimary, fontSize = 12.5.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            Text("X-статус (32 классических Jimm/ICQ)", color = palette.textSecondary, fontSize = 11.5.sp)
            LazyColumn(modifier = Modifier.fillMaxWidth().height(230.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(CLASSIC_X_STATUSES.chunked(3)) { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                        if (customNote.isBlank()) onPickXStatus(status)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                            ) {
                                Text(status, color = if (on) palette.accent else palette.textPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        onPickXStatus(if (customNote.isNotBlank()) "$icon ${customNote.trim()}" else selectedBase)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                ) { Text("ОК", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp) }
            }
        }
    }
}
