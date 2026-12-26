package dev.jimmnext.desktop

import dev.jimmnext.designsystem.JimmDensityMode
import dev.jimmnext.designsystem.JimmMetrics
import dev.jimmnext.designsystem.JimmVisualStyle
import dev.jimmnext.designsystem.ProtocolBadgeStyle
import dev.jimmnext.sharedui.BannedEntryUi
import dev.jimmnext.sharedui.FolderUi
import dev.jimmnext.sharedui.MessengerStore
import dev.jimmnext.sharedui.MessengerUiState
import dev.jimmnext.sharedui.PrivacySettingsUi
import dev.jimmnext.sharedui.SelfProfileUi
import dev.jimmnext.sharedui.SoundSettingsUi
import java.io.File
import java.util.Properties

/**
 * Локальное сохранение настроек, профиля, пути к аватарке, выбранных звуков, папок и бан-листа
 * в %USERPROFILE%\.jimmnext\prefs.properties. Пароли сюда НИКОГДА не пишутся (AGENTS.md §4.3).
 */
object DesktopPrefsStorage {
    private val prefsFile = File(System.getProperty("user.home"), ".jimmnext/prefs.properties")

    fun loadInto(store: MessengerStore) {
        if (!prefsFile.isFile) return
        runCatching {
            val p = Properties()
            prefsFile.bufferedReader(Charsets.UTF_8).use { p.load(it) }

            val style = runCatching { JimmVisualStyle.valueOf(p.getProperty("style", "NEO_JIMM_PRO")) }
                .getOrDefault(JimmVisualStyle.NEO_JIMM_PRO)
            val density = runCatching { JimmDensityMode.valueOf(p.getProperty("density", "COMPACT")) }
                .getOrDefault(JimmDensityMode.COMPACT)
            val badgeStyle = runCatching { ProtocolBadgeStyle.valueOf(p.getProperty("badgeStyle", "DOT")) }
                .getOrDefault(ProtocolBadgeStyle.DOT)
            val dark = p.getProperty("dark", "true").toBoolean()

            val metrics = JimmMetrics(
                density = density,
                protocolBadgeStyle = badgeStyle,
                showProtocolBadges = badgeStyle != ProtocolBadgeStyle.HIDDEN,
                kolobokSizeDp = p.getProperty("kolobokSize", "36").toIntOrNull()?.coerceIn(22, 52) ?: 36,
                animateKoloboks = p.getProperty("animateKoloboks", "true").toBoolean(),
                instantSendSmileys = p.getProperty("instantSendSmileys", "true").toBoolean(),
                reducedMotion = p.getProperty("reducedMotion", "false").toBoolean(),
            )
            val profile = SelfProfileUi(
                nickname = p.getProperty("nick", ""),
                firstName = p.getProperty("firstName", ""),
                lastName = p.getProperty("lastName", ""),
                city = p.getProperty("city", ""),
                about = p.getProperty("about", ""),
                avatarImagePath = p.getProperty("avatarPath", "").takeIf { it.isNotBlank() && File(it).isFile },
            )
            val sound = SoundSettingsUi(
                enabled = p.getProperty("soundEnabled", "true").toBoolean(),
                classicUhOh = p.getProperty("soundUhOh", "true").toBoolean(),
                playOnSend = p.getProperty("soundSend", "true").toBoolean(),
                playOnOnline = p.getProperty("soundOnline", "false").toBoolean(),
                volumePercent = p.getProperty("soundVol", "85").toIntOrNull()?.coerceIn(0, 100) ?: 85,
                dndSilent = p.getProperty("soundDnd", "false").toBoolean(),
                incomingSoundId = p.getProperty("soundInId", "lyria_upward_1"),
                outgoingSoundId = p.getProperty("soundOutId", "lyria_knotted_2"),
                onlineSoundId = p.getProperty("soundOnId", "lyria_soft_1"),
                incomingCustomWav = p.getProperty("soundInWav", "").takeIf { it.isNotBlank() && File(it).isFile },
                outgoingCustomWav = p.getProperty("soundOutWav", "").takeIf { it.isNotBlank() && File(it).isFile },
                onlineCustomWav = p.getProperty("soundOnWav", "").takeIf { it.isNotBlank() && File(it).isFile },
            )
            val banned = p.getProperty("banned", "")
                .split("|").filter { it.isNotBlank() }
                .map { addr -> BannedEntryUi(addr, addr, "Сохранён в бан-листе") }
            val privacy = PrivacySettingsUi(
                banned = banned,
                hideBannedCompletely = p.getProperty("hideBanned", "true").toBoolean(),
                antiSpamEnabled = p.getProperty("antiSpam", "false").toBoolean(),
                antiSpamQuestion = p.getProperty("antiSpamQ", "Сколько будет два плюс два?"),
                antiSpamAnswer = p.getProperty("antiSpamA", "4"),
            )
            val customFolders = p.getProperty("customFolders", "")
                .split("|").filter { it.isNotBlank() }
                .mapIndexed { idx, title -> FolderUi("saved-$idx", title, isCustom = true) }

            store.applyThemeAndPrefs(
                selfUin = p.getProperty("uin", "900900"),
                selfXStatus = p.getProperty("xStatus", "☕ Кофе"),
                selfProfile = profile,
                visualStyle = style,
                darkTheme = dark,
                metrics = metrics,
                soundSettings = sound,
                privacySettings = privacy,
                customKolobokDir = p.getProperty("kolobokDir", "").takeIf { it.isNotBlank() && File(it).isDirectory },
                customFolders = customFolders,
            )
        }
    }

    fun save(state: MessengerUiState) {
        runCatching {
            prefsFile.parentFile?.mkdirs()
            val p = Properties()
            p["uin"] = state.selfUin
            p["xStatus"] = state.selfXStatus
            p["style"] = state.visualStyle.name
            p["dark"] = state.darkTheme.toString()
            p["density"] = state.metrics.density.name
            p["badgeStyle"] = state.metrics.protocolBadgeStyle.name
            p["kolobokSize"] = state.metrics.kolobokSizeDp.toString()
            p["animateKoloboks"] = state.metrics.animateKoloboks.toString()
            p["instantSendSmileys"] = state.metrics.instantSendSmileys.toString()
            p["reducedMotion"] = state.metrics.reducedMotion.toString()
            p["nick"] = state.selfProfile.nickname
            p["firstName"] = state.selfProfile.firstName
            p["lastName"] = state.selfProfile.lastName
            p["city"] = state.selfProfile.city
            p["about"] = state.selfProfile.about
            p["avatarPath"] = state.selfProfile.avatarImagePath.orEmpty()
            p["kolobokDir"] = state.customKolobokDir.orEmpty()
            p["soundEnabled"] = state.soundSettings.enabled.toString()
            p["soundUhOh"] = state.soundSettings.classicUhOh.toString()
            p["soundSend"] = state.soundSettings.playOnSend.toString()
            p["soundOnline"] = state.soundSettings.playOnOnline.toString()
            p["soundVol"] = state.soundSettings.volumePercent.toString()
            p["soundDnd"] = state.soundSettings.dndSilent.toString()
            p["soundInId"] = state.soundSettings.incomingSoundId
            p["soundOutId"] = state.soundSettings.outgoingSoundId
            p["soundOnId"] = state.soundSettings.onlineSoundId
            p["soundInWav"] = state.soundSettings.incomingCustomWav.orEmpty()
            p["soundOutWav"] = state.soundSettings.outgoingCustomWav.orEmpty()
            p["soundOnWav"] = state.soundSettings.onlineCustomWav.orEmpty()
            p["banned"] = state.privacySettings.banned.joinToString("|") { it.address }
            p["hideBanned"] = state.privacySettings.hideBannedCompletely.toString()
            p["antiSpam"] = state.privacySettings.antiSpamEnabled.toString()
            p["antiSpamQ"] = state.privacySettings.antiSpamQuestion
            p["antiSpamA"] = state.privacySettings.antiSpamAnswer
            p["customFolders"] = state.folders.filter { it.isCustom }.joinToString("|") { it.title }
            prefsFile.bufferedWriter(Charsets.UTF_8).use { p.store(it, "JimmNext User Preferences (no secrets)") }
        }
    }
}
