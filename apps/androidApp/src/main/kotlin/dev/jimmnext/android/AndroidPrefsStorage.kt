package dev.jimmnext.android

import android.content.Context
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

/**
 * Локальное сохранение пользовательских настроек Android (без паролей в SharedPreferences).
 */
object AndroidPrefsStorage {
    private const val PREF_NAME = "jimmnext_prefs"

    fun loadInto(context: Context, store: MessengerStore) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (!p.contains("uin")) return
        runCatching {
            val style = runCatching { JimmVisualStyle.valueOf(p.getString("style", "NEO_JIMM_PRO")!!) }.getOrDefault(JimmVisualStyle.NEO_JIMM_PRO)
            val density = runCatching { JimmDensityMode.valueOf(p.getString("density", "COMPACT")!!) }.getOrDefault(JimmDensityMode.COMPACT)
            val badgeStyle = runCatching { ProtocolBadgeStyle.valueOf(p.getString("badgeStyle", "DOT")!!) }.getOrDefault(ProtocolBadgeStyle.DOT)
            val metrics = JimmMetrics(
                density = density,
                protocolBadgeStyle = badgeStyle,
                showProtocolBadges = badgeStyle != ProtocolBadgeStyle.HIDDEN,
                kolobokSizeDp = p.getInt("kolobokSize", 36).coerceIn(22, 52),
                animateKoloboks = p.getBoolean("animateKoloboks", true),
                instantSendSmileys = p.getBoolean("instantSendSmileys", true),
                reducedMotion = p.getBoolean("reducedMotion", false),
            )
            val profile = SelfProfileUi(
                nickname = p.getString("nick", "").orEmpty(),
                firstName = p.getString("firstName", "").orEmpty(),
                lastName = p.getString("lastName", "").orEmpty(),
                city = p.getString("city", "").orEmpty(),
                about = p.getString("about", "").orEmpty(),
                avatarImagePath = p.getString("avatarPath", null)?.takeIf { it.isNotBlank() },
            )
            val sound = SoundSettingsUi(
                enabled = p.getBoolean("soundEnabled", true),
                classicUhOh = p.getBoolean("soundUhOh", true),
                playOnSend = p.getBoolean("soundSend", true),
                playOnOnline = p.getBoolean("soundOnline", false),
                volumePercent = p.getInt("soundVol", 85).coerceIn(0, 100),
                dndSilent = p.getBoolean("soundDnd", false),
                incomingSoundId = p.getString("soundInId", "lyria_upward_1")!!,
                outgoingSoundId = p.getString("soundOutId", "lyria_knotted_2")!!,
                onlineSoundId = p.getString("soundOnId", "lyria_soft_1")!!,
                incomingCustomWav = p.getString("soundInWav", null)?.takeIf { it.isNotBlank() },
                outgoingCustomWav = p.getString("soundOutWav", null)?.takeIf { it.isNotBlank() },
                onlineCustomWav = p.getString("soundOnWav", null)?.takeIf { it.isNotBlank() },
            )
            val banned = p.getString("banned", "").orEmpty()
                .split("|").filter { it.isNotBlank() }
                .map { BannedEntryUi(it, it, "Сохранён в бан-листе") }
            val privacy = PrivacySettingsUi(
                banned = banned,
                hideBannedCompletely = p.getBoolean("hideBanned", true),
                antiSpamEnabled = p.getBoolean("antiSpam", false),
                antiSpamQuestion = p.getString("antiSpamQ", "Сколько будет два плюс два?")!!,
                antiSpamAnswer = p.getString("antiSpamA", "4")!!,
            )
            val folders = p.getString("customFolders", "").orEmpty()
                .split("|").filter { it.isNotBlank() }
                .mapIndexed { idx, title -> FolderUi("saved-$idx", title, isCustom = true) }

            store.applyThemeAndPrefs(
                selfUin = p.getString("uin", "900900")!!,
                selfXStatus = p.getString("xStatus", "☕ Кофе")!!,
                selfProfile = profile,
                visualStyle = style,
                darkTheme = p.getBoolean("dark", true),
                metrics = metrics,
                soundSettings = sound,
                privacySettings = privacy,
                customKolobokDir = null,
                customFolders = folders,
            )
        }
    }

    fun save(context: Context, state: MessengerUiState) {
        val e = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
        e.putString("uin", state.selfUin)
        e.putString("xStatus", state.selfXStatus)
        e.putString("style", state.visualStyle.name)
        e.putBoolean("dark", state.darkTheme)
        e.putString("density", state.metrics.density.name)
        e.putString("badgeStyle", state.metrics.protocolBadgeStyle.name)
        e.putInt("kolobokSize", state.metrics.kolobokSizeDp)
        e.putBoolean("animateKoloboks", state.metrics.animateKoloboks)
        e.putBoolean("instantSendSmileys", state.metrics.instantSendSmileys)
        e.putBoolean("reducedMotion", state.metrics.reducedMotion)
        e.putString("nick", state.selfProfile.nickname)
        e.putString("firstName", state.selfProfile.firstName)
        e.putString("lastName", state.selfProfile.lastName)
        e.putString("city", state.selfProfile.city)
        e.putString("about", state.selfProfile.about)
        e.putString("avatarPath", state.selfProfile.avatarImagePath.orEmpty())
        e.putBoolean("soundEnabled", state.soundSettings.enabled)
        e.putBoolean("soundUhOh", state.soundSettings.classicUhOh)
        e.putBoolean("soundSend", state.soundSettings.playOnSend)
        e.putBoolean("soundOnline", state.soundSettings.playOnOnline)
        e.putInt("soundVol", state.soundSettings.volumePercent)
        e.putBoolean("soundDnd", state.soundSettings.dndSilent)
        e.putString("soundInId", state.soundSettings.incomingSoundId)
        e.putString("soundOutId", state.soundSettings.outgoingSoundId)
        e.putString("soundOnId", state.soundSettings.onlineSoundId)
        e.putString("soundInWav", state.soundSettings.incomingCustomWav.orEmpty())
        e.putString("soundOutWav", state.soundSettings.outgoingCustomWav.orEmpty())
        e.putString("soundOnWav", state.soundSettings.onlineCustomWav.orEmpty())
        e.putString("banned", state.privacySettings.banned.joinToString("|") { it.address })
        e.putBoolean("hideBanned", state.privacySettings.hideBannedCompletely)
        e.putBoolean("antiSpam", state.privacySettings.antiSpamEnabled)
        e.putString("antiSpamQ", state.privacySettings.antiSpamQuestion)
        e.putString("antiSpamA", state.privacySettings.antiSpamAnswer)
        e.putString("customFolders", state.folders.filter { it.isCustom }.joinToString("|") { it.title })
        e.apply()
    }
}
