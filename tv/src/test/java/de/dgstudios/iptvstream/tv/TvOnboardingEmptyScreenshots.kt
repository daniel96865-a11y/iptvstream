package de.dgstudios.iptvstream.tv

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import com.android.resources.UiMode
import de.dgstudios.iptvstream.core.settings.AppSettings
import de.dgstudios.iptvstream.core.ui.AppBackground
import de.dgstudios.iptvstream.core.ui.AppTheme
import org.junit.Rule
import org.junit.Test

/** Leerer Zustand mit „Zugang hinzufügen“ am Fernseher (eigene JVM, Paparazzi/GraphicsLayer). */
class TvOnboardingEmptyScreenshots {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig(
            screenHeight = 1080, screenWidth = 1920, xdpi = 320, ydpi = 320,
            orientation = ScreenOrientation.LANDSCAPE, density = Density.XHIGH, uiMode = UiMode.TELEVISION, softButtons = false,
        ),
        showSystemUi = false,
        maxPercentDifference = 1.0,
    )

    @Test
    fun leererZustandZugangHinzufuegen() {
        paparazzi.snapshot {
            AppTheme(AppSettings(), isTv = true) {
                AppBackground {
                    Column(Modifier.fillMaxSize().tvSafePadding()) {
                        TvAccessNeeded(onAddAccess = {})
                    }
                }
            }
        }
    }
}
