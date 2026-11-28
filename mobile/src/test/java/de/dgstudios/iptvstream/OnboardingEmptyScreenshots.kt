package de.dgstudios.iptvstream

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.Paparazzi
import de.dgstudios.iptvstream.core.settings.AppSettings
import de.dgstudios.iptvstream.core.ui.AppBackground
import de.dgstudios.iptvstream.core.ui.AppTheme
import org.junit.Rule
import org.junit.Test

/** Leerer Zustand mit „Zugang hinzufügen“ am Handy (eigene JVM, Paparazzi/GraphicsLayer). */
class OnboardingEmptyScreenshots {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = BrowserScreenshots.SMALL,
        showSystemUi = false,
        maxPercentDifference = 1.0,
    )

    @Test
    fun leererZustandZugangHinzufuegen() {
        paparazzi.snapshot {
            AppTheme(AppSettings(), isTv = false) {
                AppBackground {
                    Column(Modifier.fillMaxSize()) {
                        ScreenHeader("Filme")
                        AccessNeededEmpty(onAddAccess = {})
                    }
                }
            }
        }
    }
}
