package de.dgstudios.iptvstream.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Alle Werte liegen als Strings im DataStore; Standardwerte kommen aus [SettingsSchema]. */
data class AppSettings(val raw: Map<String, String> = emptyMap()) {
    fun get(id: String): String = raw[id] ?: SettingsSchema.defaultOf(id)
    fun on(id: String): Boolean = get(id) == "on"
    fun int(id: String, def: Int = 0): Int = get(id).toIntOrNull() ?: def
    fun raw(id: String): String? = raw[id]

    val colorTheme: String get() = get("color_theme")
    val accent: Int get() = int("accent")
    val background: Int get() = int("background")
    val glass: Int get() = int("glass", 2)
    val animations: Boolean get() = on("animations")
    val theme: String get() = get("theme")
    /** Schwarz-Weiß-Oberfläche (Test). */
    val mono: Boolean get() = on("mono")
    val clockOn: Boolean get() = on("clock")
    val clockPos: String get() = get("clock_pos")
    val clockAlpha: Float get() = int("clock_alpha", 70) / 100f
    val audioLang: String get() = get("audio_lang")
    val subLang: String get() = get("sub_lang")
    val surround: Boolean get() = get("surround") == "surround"
    val passthrough: Boolean get() = on("passthrough")
    val buffer: String get() = get("buffer")
    val compat: String get() = get("compat")
    val resize: String get() = get("resize")
    val reconnect: Boolean get() = on("reconnect")
    val liveFormat: String get() = get("live_format")
    val userAgent: String get() = get("user_agent")
    val seamless: Boolean get() = on("seamless")
    /** Live-TS: Vorlauf nach dem Start durch kaum merklich langsamere Wiedergabe aufbauen. */
    val liveSlow: Boolean get() = on("live_slow")
    /** Eine Zeile mit Puffer, Tempo, Zulauf und Datenrate im Player einblenden. */
    val bufferDiag: Boolean get() = on("buffer_diag")
    val stallReconnect: Boolean get() = on("stall_reconnect")
    val castEnabled: Boolean get() = on("cast")
    val startMode: String get() = get("start_mode")
    val showNumbers: Boolean get() = on("show_numbers")
    val epgAuto: Boolean get() = on("epg_auto")
    val epgGerman: String get() = get("epg_de")
    /** true: durchsuchbare Schublade. false: bisherige Kategorieleiste. */
    val categoryDrawer: Boolean get() = get("categories") == "drawer"
    /** Fernseher: Rand gegen Overscan ("small", "normal", "more", "max"). */
    val tvMargin: String get() = get("tv_margin")
    /** true, wenn die Anmeldung abgeschlossen oder mit „Ohne Zugang weiter“ übersprungen wurde. */
    val onboardingDone: Boolean get() = raw[SettingsStore.ONBOARDING_DONE] == "1"
}

class SettingsStore(private val context: Context) {

    val flow: Flow<AppSettings> = context.settingsDataStore.data
        .map { prefs ->
            val m = HashMap<String, String>()
            for ((k, v) in prefs.asMap()) m[k.name] = v.toString()
            AppSettings(m)
        }
        .distinctUntilChanged()

    suspend fun current(): AppSettings = flow.first()

    suspend fun set(key: String, value: String) {
        context.settingsDataStore.edit { it[stringPreferencesKey(key)] = value }
    }

    suspend fun remove(key: String) {
        context.settingsDataStore.edit { it.remove(stringPreferencesKey(key)) }
    }

    suspend fun getRaw(key: String): String? = current().raw[key]

    companion object {
        const val ACTIVE_PROFILE = "active_profile"
        fun lastChannelKey(profileId: Long) = "last_channel_$profileId"
        fun fixedChannelKey(profileId: Long) = "fixed_channel_$profileId"
        fun listPosKey(profileId: Long, section: String) = "listpos_${section}_$profileId"
        fun syncRetryKey(profileId: Long) = "sync_retry_$profileId"
        fun catOrderKey(profileId: Long, type: String) = "cat_order_${type}_$profileId"
        fun catHiddenKey(profileId: Long, type: String) = "cat_hidden_${type}_$profileId"
        fun channelOrderKey(profileId: Long, categoryId: String) = "ch_order_${profileId}_$categoryId"
        fun channelHiddenKey(profileId: Long) = "ch_hidden_$profileId"
        fun channelOrderPrefix(profileId: Long) = "ch_order_${profileId}_"
        /** Zuletzt genutztes Nicht-Frei-Profil, damit der Schalter „Meine Sender“ zurückfindet. */
        const val LAST_PROVIDER_PROFILE = "last_provider_profile"

        /** Fernseher: Freie Sender einmalig von Deutsch+Italienisch auf nur Deutsch umgestellt. */
        const val FREE_TV_DE_ONLY = "free_tv_de_only_v1"

        /** Anmeldung erledigt oder ohne Zugang weitergegangen; bestehende Installationen werden gesetzt. */
        const val ONBOARDING_DONE = "onboarding_done"
    }
}
