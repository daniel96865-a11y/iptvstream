package de.dgstudios.iptvstream.core.settings

import de.dgstudios.iptvstream.core.BuildConfig

data class Option(val id: String, val label: String)

sealed interface SettingDef {
    val id: String
    val title: String
}

/** Auswahl mit festen Optionen. Zwei Optionen "on"/"off" gelten als Schalter. */
data class ChoiceDef(
    override val id: String,
    override val title: String,
    val options: List<Option>,
    val default: String,
    val subtitle: String = "",
) : SettingDef {
    val isToggle: Boolean get() = options.size == 2 && options[0].id == "on" && options[1].id == "off"
    fun labelOf(value: String): String = options.firstOrNull { it.id == value }?.label ?: options.first().label
}

data class ActionDef(
    override val id: String,
    override val title: String,
    val subtitle: String = "",
) : SettingDef

data class InfoDef(
    override val id: String,
    override val title: String,
    val value: String,
) : SettingDef

data class SettingsSection(
    val id: String,
    val title: String,
    val items: List<SettingDef>,
)

object SettingsSchema {
    private val onOff = listOf(Option("on", "Ein"), Option("off", "Aus"))

    val accentNames = listOf("Blau", "Violett", "Türkis", "Grün", "Orange", "Rot", "Violett-Cyan")
    val backgroundNames = listOf("Mitternacht", "Ozean", "Aurora", "Sonnenuntergang", "Graphit", "Glas")

    val sections: List<SettingsSection> = listOf(
        SettingsSection(
            "design", "Design",
            listOf(
                ChoiceDef(
                    "mono", "Schwarz-Weiß", onOff, "off",
                    "Oberfläche nur in Schwarz, Weiß und Grau. Senderlogos, Poster und das Videobild bleiben farbig. Aus = Farbthema, Akzentfarbe und Hintergrund unten gelten wieder.",
                ),
                ChoiceDef(
                    "color_theme", "Farbthema",
                    listOf(
                        Option("glas", "Glas & Verlauf"),
                        Option("custom", "Individuell"),
                        Option("blue", "Mitternacht-Blau"),
                        Option("violet", "Royal-Violett"),
                        Option("aqua", "Aqua-Türkis"),
                        Option("green", "Smaragd-Grün"),
                        Option("sunset", "Sonnenuntergang"),
                        Option("coral", "Koralle"),
                        Option("graphite", "Graphit-Rot"),
                    ),
                    "glas",
                    "Abgestimmte Farben für Hintergrund und Glasflächen",
                ),
                ChoiceDef("accent", "Akzentfarbe", accentNames.mapIndexed { i, n -> Option(i.toString(), n) }, "0"),
                ChoiceDef("background", "Hintergrund", backgroundNames.mapIndexed { i, n -> Option(i.toString(), n) }, "0"),
                ChoiceDef(
                    "glass", "Glass-Effekt",
                    listOf(Option("1", "Schwach"), Option("2", "Mittel"), Option("3", "Stark")), "2",
                ),
                ChoiceDef("animations", "Animationen", onOff, "on"),
                ChoiceDef(
                    "theme", "Darstellung",
                    listOf(Option("dark", "Dunkel"), Option("light", "Hell"), Option("system", "System")), "dark",
                ),
                ChoiceDef(
                    "tv_margin", "Bildschirmrand (nur TV)",
                    listOf(
                        Option("small", "Klein (2,5 %)"),
                        Option("normal", "Normal (5 %)"),
                        Option("more", "Größer (7,5 %)"),
                        Option("max", "Maximal (10 %)"),
                    ),
                    "normal",
                    "Ist oben oder rechts etwas abgeschnitten, einen größeren Rand wählen. Viele Fernseher schneiden das Bild an den Rändern ab (Overscan).",
                ),
            ),
        ),
        SettingsSection(
            "clock", "Uhr",
            listOf(
                ChoiceDef("clock", "Uhrzeit anzeigen", onOff, "on"),
                ChoiceDef(
                    "clock_pos", "Position",
                    listOf(
                        Option("tr", "Oben rechts"), Option("tl", "Oben links"),
                        Option("br", "Unten rechts"), Option("bl", "Unten links"),
                    ),
                    "tr",
                ),
                ChoiceDef(
                    "clock_alpha", "Transparenz",
                    listOf(Option("100", "Keine"), Option("70", "Leicht"), Option("50", "Mittel"), Option("30", "Stark")),
                    "70",
                ),
            ),
        ),
        SettingsSection(
            "player", "Player",
            listOf(
                ChoiceDef(
                    "audio_lang", "Audiosprache",
                    listOf(Option("de", "Deutsch"), Option("pl", "Polnisch"), Option("auto", "Original/Automatisch")), "de",
                ),
                ChoiceDef(
                    "sub_lang", "Untertitel",
                    listOf(Option("off", "Aus"), Option("de", "Deutsch"), Option("pl", "Polnisch"), Option("en", "Englisch")),
                    "off",
                ),
                ChoiceDef(
                    "surround", "Tonmodus",
                    listOf(Option("surround", "5.1 Surround (wenn möglich)"), Option("stereo", "Nur Stereo")), "surround",
                ),
                ChoiceDef(
                    "passthrough", "Audio-Passthrough", onOff, "off",
                    "Für stabilen 5.1-Ton ausgeschaltet lassen. Eingeschaltet wird AC3/E-AC3 direkt an den Receiver gegeben.",
                ),
                ChoiceDef(
                    "buffer", "Puffergröße",
                    listOf(Option("small", "Klein (schnell)"), Option("medium", "Mittel"), Option("large", "Groß (stabil)")),
                    "medium",
                    "Klein hält etwa 15 Sekunden vor, groß bis zu 90. Der Sender liegt dann weiter hinter der Live-Sendung.",
                ),
                ChoiceDef(
                    "resize", "Bildmodus",
                    listOf(Option("fit", "Anpassen"), Option("fill", "Füllen"), Option("stretch", "Strecken"), Option("original", "Original")),
                    "fit",
                ),
                ChoiceDef(
                    "compat", "TV-Kompatibilitätsmodus",
                    listOf(Option("auto", "Automatisch"), Option("on", "Ein"), Option("off", "Aus")),
                    "auto",
                    "Auf Fernsehern automatisch aktiv: Bild höchstens 720p, kleinerer Puffer, bei hängendem Bild automatisch anderer Decoder. Wirkt ab dem nächsten Sender.",
                ),
                ChoiceDef("reconnect", "Automatisch neu verbinden", onOff, "on"),
                ChoiceDef(
                    "live_format", "Live-Format",
                    listOf(Option("ts", "MPEG-TS (schnell)"), Option("m3u8", "HLS (kompatibel)")), "ts",
                ),
                ChoiceDef(
                    "live_slow", "Live-Vorlauf aufbauen", onOff, "on",
                    "Live-Sender laufen nach dem Start kaum merklich langsamer (97 %, bei unter 3 s Vorlauf 93 %, nie schneller als normal), bis genug Vorlauf da ist (etwa 6 / 10 / 15 s je nach Puffergröße, nach Hängern mehr). Der Start selbst bleibt unverändert. Ohne Wirkung bei Ton-Durchleitung an den AV-Receiver.",
                ),
                ChoiceDef(
                    "buffer_diag", "Puffer-Diagnose einblenden", onOff, "off",
                    "Zeigt oben im Bild: Puffer und Ziel, Tempo, Zulauf und Wiedergabe (1,00× = Echtzeit), Datenrate, wie oft der Puffer leer lief und neu verbunden wurde, Daten-Stillstand, Grund der letzten Neuverbindung und eines Decoder-Wechsels. Gilt ab dem nächsten Öffnen des Players.",
                ),
                ChoiceDef(
                    "stall_reconnect", "Bei Abbruch oder Datenstillstand neu verbinden", onOff, "on",
                    "Live-TS: Beendet der Anbieter die Verbindung oder kommen etwa 3 s lang keine Daten mehr, wird sofort eine neue Verbindung als nächstes Stück angeschlossen, während der restliche Puffer weiterläuft (kein Warten bis der Puffer leer ist). Der Start bleibt unverändert.",
                ),
                ChoiceDef(
                    "seamless", "Nahtlose Neuverbindung (Test)", onOff, "off",
                    "Öffnet bei Streamende sofort eine neue Verbindung im laufenden Player. Kann Bildruckeln auslösen, wenn der Anbieter Daten wiederholt. Standard aus: dann verbindet die Wiederverbindung neu.",
                ),
                ChoiceDef(
                    "user_agent", "Kennung gegenüber dem Anbieter",
                    listOf(
                        Option("chrome", "Browser (Standard)"),
                        Option("vlc", "VLC"),
                        Option("okhttp", "Android-App"),
                    ) + if (BuildConfig.PLAY_BUILD) emptyList() else listOf(Option("smarters", "IPTV Smarters")),
                    "chrome",
                    "Manche Anbieter behandeln Player unterschiedlich. Wirkt ab dem nächsten Sender.",
                ),
                ChoiceDef("cast", "Chromecast", onOff, "on", "Videos auf Fernseher oder Chromecast senden (nur Handy)"),
            ),
        ),
        SettingsSection(
            "live", "Live TV",
            listOf(
                ChoiceDef(
                    "start_mode", "Beim Start",
                    listOf(
                        Option("list", "Senderliste zeigen"),
                        Option("last", "Zuletzt gesehenen Sender öffnen"),
                        Option("fixed", "Festen Startsender öffnen"),
                    ),
                    "list",
                    "Startsender festlegen: Sender lange drücken",
                ),
                ChoiceDef("show_numbers", "Sendernummern anzeigen", onOff, "on"),
                ChoiceDef(
                    "epg_auto",
                    "EPG automatisch aktualisieren",
                    onOff,
                    "on",
                    "Alle sechs Stunden, auch wenn die App zu ist",
                ),
                ChoiceDef(
                    "epg_de",
                    "Deutscher Programmführer aus dem Netz",
                    listOf(
                        Option("fallback", "Als Ersatz"),
                        Option("prefer", "Bevorzugt"),
                        Option("off", "Aus"),
                    ),
                    // Play-Variante: standardmäßig aus (kein automatischer Abruf externer Programmdaten).
                    if (BuildConfig.PLAY_BUILD) "off" else "fallback",
                    "Für deutsche Sender; wirkt nach der nächsten EPG-Aktualisierung",
                ),
                ActionDef("epg_refresh", "EPG jetzt aktualisieren"),
            ),
        ),
        SettingsSection(
            "general", "Allgemein",
            listOf(
                ChoiceDef(
                    "categories",
                    "Kategorien",
                    listOf(Option("bar", "Leiste"), Option("drawer", "Schublade")),
                    "bar",
                    "Leiste oder durchsuchbare Schublade, für Live-TV, Filme und Serien",
                ),
                ActionDef("profiles", "Profile verwalten", "Hinzufügen, bearbeiten, löschen"),
                ActionDef("reload", "Inhalte neu laden", "Sender, Filme und Serien aktualisieren"),
                ActionDef(
                    "reset_order",
                    "Eigene Sortierung zurücksetzen",
                    "Kategorien und Sender wieder in der ursprünglichen Reihenfolge",
                ),
                ActionDef("check_update", "Nach Updates suchen"),
                ActionDef("browser_key_help", "Tasten-Hilfe", "Übersicht der Tasten und Gesten im Browser (Beta)"),
                InfoDef("language", "App-Sprache", "Deutsch"),
                InfoDef("version", "Version", "1.0.13"),
            ),
        ),
    )

    private val defaults: Map<String, String> =
        sections.flatMap { it.items }.filterIsInstance<ChoiceDef>().associate { it.id to it.default }

    fun defaultOf(id: String): String = defaults[id] ?: ""
}
