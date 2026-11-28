package de.dgstudios.iptvstream.core.data

import de.dgstudios.iptvstream.core.data.db.ProfileEntity
import de.dgstudios.iptvstream.core.data.db.ProfileType

/** Regeln für den ersten Start ohne Anbieter-Zugang. */
object Onboarding {
    /** Zeigt die Anmeldung, bis der Nutzer einen Zugang speichert oder ohne Zugang weitergeht. */
    fun shouldShow(loaded: Boolean, done: Boolean): Boolean = loaded && !done

    /**
     * Bestehende Installationen (schon mindestens ein Profil) nicht erneut durch die Anmeldung schicken.
     * Eine frische Installation hat noch keine Profile, bevor „Ohne Zugang weiter“ oder Anmelden läuft.
     */
    fun markDoneForExistingInstall(hadProfiles: Boolean): Boolean = hadProfiles

    fun isProvider(profile: ProfileEntity?): Boolean =
        profile != null && profile.type != ProfileType.FREE

    fun hasProvider(profiles: List<ProfileEntity>): Boolean =
        profiles.any { isProvider(it) }

    const val SKIP = "Ohne Zugang weiter"
    const val ADD_ACCESS = "Zugang hinzufügen"
    const val EMPTY_TITLE = "Noch kein Zugang"
    const val EMPTY_MESSAGE =
        "Füge deinen IPTV-Anbieter hinzu, um Live-TV, Filme, Serien und den Programmführer zu nutzen. Freie Sender und den Browser (Beta) kannst du ohne Zugang verwenden."
    const val WELCOME_BODY =
        "Verbinde deinen IPTV-Anbieter oder mach ohne Zugang weiter. Freie Sender und den Browser (Beta) stehen dir sofort zur Verfügung. Filme, Serien und das Live-TV deines Anbieters kannst du später hinzufügen."
}
