package de.dgstudios.iptvstream.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import com.android.resources.UiMode
import de.dgstudios.iptvstream.core.data.Onboarding
import de.dgstudios.iptvstream.core.settings.AppSettings
import de.dgstudios.iptvstream.core.ui.AppBackground
import de.dgstudios.iptvstream.core.ui.AppTheme
import de.dgstudios.iptvstream.core.ui.LocalAppStyle
import org.junit.Rule
import org.junit.Test

/** Anmeldung mit „Ohne Zugang weiter“ und leerer Zustand „Zugang hinzufügen“ am Fernseher. */
class TvOnboardingScreenshots {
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
    fun anmeldungOhneZugangWeiter() {
        paparazzi.snapshot {
            AppTheme(AppSettings(), isTv = true) {
                AppBackground {
                    val s = LocalAppStyle.current
                    Column(
                        Modifier.fillMaxSize().tvSafePadding().padding(end = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Willkommen", color = s.onSurface, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                        Text(Onboarding.WELCOME_BODY, color = s.onSurfaceDim, fontSize = 17.sp)
                        TvButton(Onboarding.SKIP, onClick = {})
                        TvButton("Mit Handy übertragen", onClick = {})
                        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvButton("Xtream Codes", onClick = {}, selected = true)
                            TvButton("M3U / M3U8", onClick = {})
                            TvButton("Freie Sender", onClick = {})
                        }
                    }
                }
            }
        }
    }

}
