package dev.jimmnext.sharedui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.AnimatedKolobok
import dev.jimmnext.designsystem.JimmDensityMode
import dev.jimmnext.designsystem.JimmVisualStyle
import dev.jimmnext.designsystem.KolobokKind
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.ProtocolBadgeStyle

@Composable
internal fun SettingsDesignTab(
    state: MessengerUiState,
    store: MessengerStore,
    onPickKolobokFolder: ((String) -> Unit) -> Unit = {},
) {
    val palette = LocalJimmColors.current
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("Стиль оформления", color = palette.textSecondary, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(JimmVisualStyle.NEO_JIMM_PRO to "Neo-Jimm Pro", JimmVisualStyle.EMERALD_AIR to "Emerald Air", JimmVisualStyle.OBSIDIAN_SILK to "Obsidian").forEach { (style, name) ->
                val on = state.visualStyle == style
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) palette.accentSoft else palette.surface).clickable { store.setThemeStyle(style, state.darkTheme) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(name, color = if (on) palette.accent else palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Text("Плотность списка и пузырей", color = palette.textSecondary, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            JimmDensityMode.entries.forEach { mode ->
                val on = state.metrics.density == mode
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) palette.accentSoft else palette.surface).clickable { store.setDensityMode(mode) }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                    Text(mode.label, color = if (on) palette.accent else palette.textPrimary, fontSize = 11.sp)
                }
            }
        }
        Text("Значок протокола (ICQ / XMPP)", color = palette.textSecondary, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            ProtocolBadgeStyle.entries.forEach { st ->
                val on = state.metrics.protocolBadgeStyle == st
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) palette.accentSoft else palette.surface).clickable { store.setProtocolBadgeStyle(st) }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                    Text(st.label, color = if (on) palette.accent else palette.textPrimary, fontSize = 11.sp)
                }
            }
        }
        // Живой пак Колобков (Google Noto Animated Apache 2.0 + свой .gif-пак QIP/Jimm)
        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.surface).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnimatedKolobok(kind = KolobokKind.LAUGH, size = state.metrics.kolobokSizeDp.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Размер смайлов/Колобков: ${state.metrics.kolobokSizeDp}dp", color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    Slider(value = state.metrics.kolobokSizeDp.toFloat(), onValueChange = { store.setKolobokSize(it.toInt()) }, valueRange = 22f..52f)
                }
            }
            Text(
                if (state.customKolobokDir != null) "Активен свой GIF-пак: ${state.customKolobokDir}" else "Встроенный пак: Google Noto Animated (Apache 2.0)",
                color = palette.textSecondary,
                fontSize = 10.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { onPickKolobokFolder { dir -> store.setCustomKolobokDir(dir) } },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                    modifier = Modifier.weight(1f),
                ) { Text("📂 Свой .gif-пак Колобков", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                if (state.customKolobokDir != null) {
                    OutlinedButton(onClick = { store.setCustomKolobokDir(null) }, shape = RoundedCornerShape(10.dp)) {
                        Text("Сброс", color = palette.textSecondary, fontSize = 11.sp)
                    }
                }
            }
        }
        SettingSwitchRow("Тёмная тема", state.darkTheme) { store.setThemeStyle(state.visualStyle, it) }
        SettingSwitchRow("Отправлять Колобки и эмодзи сразу по клику", state.metrics.instantSendSmileys) { store.toggleInstantSendSmileys() }
        SettingSwitchRow("Анимация Колобков", state.metrics.animateKoloboks) { store.toggleKolobokAnimation() }
        SettingSwitchRow("Уменьшить анимацию (Reduced Motion)", state.metrics.reducedMotion) { store.toggleReducedMotion() }
    }
}

@Composable
internal fun SettingsSoundTab(
    state: MessengerUiState,
    store: MessengerStore,
    onPickWavFile: ((String) -> Unit) -> Unit = {},
) {
    val palette = LocalJimmColors.current
    val s = state.soundSettings
    var targetEvent by remember { mutableStateOf(SoundEffect.INCOMING_UH_OH) }
    val activeId = when (targetEvent) {
        SoundEffect.INCOMING_UH_OH -> s.incomingSoundId
        SoundEffect.OUTGOING_SEND -> s.outgoingSoundId
        SoundEffect.BUDDY_ONLINE -> s.onlineSoundId
    }
    val activeCustom = when (targetEvent) {
        SoundEffect.INCOMING_UH_OH -> s.incomingCustomWav
        SoundEffect.OUTGOING_SEND -> s.outgoingCustomWav
        SoundEffect.BUDDY_ONLINE -> s.onlineCustomWav
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingSwitchRow("Включить звуки приложения", s.enabled) { v -> store.updateSoundSettings { it.copy(enabled = v) } }
        SettingSwitchRow("Тихий режим (Не беспокоить)", s.dndSilent) { v -> store.updateSoundSettings { it.copy(dndSilent = v) } }
        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.surface).padding(9.dp)) {
            Text("Громкость звуков: ${s.volumePercent}%", color = palette.textPrimary, fontSize = 11.5.sp)
            Slider(value = s.volumePercent.toFloat(), onValueChange = { v -> store.updateSoundSettings { it.copy(volumePercent = v.toInt()) } }, valueRange = 0f..100f)
        }

        Text("Событие для настройки звука:", color = palette.textSecondary, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(SoundEffect.INCOMING_UH_OH to "Входящее", SoundEffect.OUTGOING_SEND to "Отправка", SoundEffect.BUDDY_ONLINE to "Онлайн").forEach { (ev, label) ->
                val on = targetEvent == ev
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) palette.accentSoft else palette.surface).clickable { targetEvent = ev }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (on) palette.accent else palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { store.testSound(targetEvent) },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                modifier = Modifier.weight(1f),
            ) { Text("▶ Прослушать текущий", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = {
                    onPickWavFile { path ->
                        store.updateSoundSettings {
                            when (targetEvent) {
                                SoundEffect.INCOMING_UH_OH -> it.copy(incomingCustomWav = path)
                                SoundEffect.OUTGOING_SEND -> it.copy(outgoingCustomWav = path)
                                SoundEffect.BUDDY_ONLINE -> it.copy(onlineCustomWav = path)
                            }
                        }
                        store.testSound(targetEvent)
                    }
                },
                shape = RoundedCornerShape(10.dp),
            ) { Text("📂 Свой .wav", color = palette.textPrimary, fontSize = 11.sp) }
        }

        if (activeCustom != null) {
            Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(palette.accentSoft).padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Свой файл: ${activeCustom.substringAfterLast('\\').substringAfterLast('/')}", color = palette.accent, fontSize = 10.5.sp)
                Text("Сброс", color = palette.statusDnd, fontSize = 10.5.sp, modifier = Modifier.clickable {
                    store.updateSoundSettings {
                        when (targetEvent) {
                            SoundEffect.INCOMING_UH_OH -> it.copy(incomingCustomWav = null)
                            SoundEffect.OUTGOING_SEND -> it.copy(outgoingCustomWav = null)
                            SoundEffect.BUDDY_ONLINE -> it.copy(onlineCustomWav = null)
                        }
                    }
                })
            }
        }

        Text("Библиотека звуков (Lyria + CC0 — клик сразу проигрывает и выбирает):", color = palette.textSecondary, fontSize = 10.5.sp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            state.soundLibrary.forEach { item ->
                val selected = activeCustom == null && activeId == item.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) palette.accentSoft else palette.surface)
                        .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(9.dp))
                        .clickable {
                            store.updateSoundSettings {
                                when (targetEvent) {
                                    SoundEffect.INCOMING_UH_OH -> it.copy(incomingSoundId = item.id, incomingCustomWav = null)
                                    SoundEffect.OUTGOING_SEND -> it.copy(outgoingSoundId = item.id, outgoingCustomWav = null)
                                    SoundEffect.BUDDY_ONLINE -> it.copy(onlineSoundId = item.id, onlineCustomWav = null)
                                }
                            }
                            store.previewSoundPreset(item.id)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(item.label, color = if (selected) palette.accent else palette.textPrimary, fontSize = 11.5.sp)
                    Text(if (selected) "✓ Выбран" else "▶", color = if (selected) palette.accent else palette.textSecondary, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
internal fun SettingsPrivacyTab(state: MessengerUiState, store: MessengerStore) {
    val palette = LocalJimmColors.current
    val p = state.privacySettings
    var manualBan by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingSwitchRow("Скрывать забаненных из списка контактов", p.hideBannedCompletely) { v -> store.updatePrivacySettings { it.copy(hideBannedCompletely = v) } }
        SettingSwitchRow("Антиспам-бот («Прихожая» для незнакомцев)", p.antiSpamEnabled) { v -> store.updatePrivacySettings { it.copy(antiSpamEnabled = v) } }
        if (p.antiSpamEnabled) {
            OutlinedTextField(value = p.antiSpamQuestion, onValueChange = { q -> store.updatePrivacySettings { it.copy(antiSpamQuestion = q) } }, label = { Text("Контрольный вопрос") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = p.antiSpamAnswer, onValueChange = { a -> store.updatePrivacySettings { it.copy(antiSpamAnswer = a) } }, label = { Text("Правильный ответ") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth())
        }
        Text("Чёрный список / Бан-лист (${p.banned.size})", color = palette.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = manualBan, onValueChange = { manualBan = it }, label = { Text("UIN / адрес для бана") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
            Button(onClick = { store.banManualAddress(manualBan); manualBan = "" }, enabled = manualBan.isNotBlank(), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = palette.statusDnd, contentColor = Color.White)) {
                Text("В бан", fontSize = 11.5.sp)
            }
        }
        if (p.banned.isEmpty()) {
            Text("Бан-лист пуст. Забанить контакт можно по ПКМ или из его карточки.", color = palette.textSecondary, fontSize = 11.sp)
        } else {
            p.banned.forEach { b ->
                Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(palette.surface).padding(horizontal = 10.dp, vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(b.displayName, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("${b.address} · ${b.reason}", color = palette.textSecondary, fontSize = 10.5.sp)
                    }
                    Text("Разбанить", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { store.unbanContact(b.address) }.padding(4.dp))
                }
            }
        }
    }
}

@Composable
internal fun SettingsFoldersAndLabTab(isLab: Boolean, state: MessengerUiState, store: MessengerStore) {
    val palette = LocalJimmColors.current
    if (isLab) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Лаборатория протокола · сырой трафик FLAP/SNAC (пароли скрыты)", color = palette.textSecondary, fontSize = 11.sp)
            LazyColumn(modifier = Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(12.dp)).background(palette.surface).padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items(state.labLines) { line -> Text(line, color = palette.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace) }
            }
        }
        return
    }
    var folderName by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = folderName, onValueChange = { folderName = it }, label = { Text("Название новой папки") }, singleLine = true, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f))
            Button(onClick = { store.createFolder(folderName); folderName = "" }, enabled = folderName.isNotBlank(), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F))) {
                Text("Создать", fontSize = 11.5.sp)
            }
        }
        state.folders.forEach { f ->
            val count = if (f.id == "all") state.contacts.size else state.contacts.count { it.groupId == f.id }
            Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(palette.surface).padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("📁 ${f.title} ($count)", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                if (f.id != "all") {
                    Text("Удалить", color = palette.statusDnd, fontSize = 11.sp, modifier = Modifier.clickable { store.deleteFolder(f.id) }.padding(4.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalJimmColors.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = palette.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
