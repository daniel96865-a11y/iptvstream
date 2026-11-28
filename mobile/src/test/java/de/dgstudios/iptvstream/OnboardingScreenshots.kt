package de.dgstudios.iptvstream

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.Paparazzi
import de.dgstudios.iptvstream.core.data.Onboarding
import de.dgstudios.iptvstream.core.settings.AppSettings
import de.dgstudios.iptvstream.core.ui.AppBackground
import de.dgstudios.iptvstream.core.ui.AppTheme
import de.dgstudios.iptvstream.core.ui.LocalAppStyle
import org.junit.Rule
import org.junit.Test

/** Anmeldung mit „Ohne Zugang weiter“ und leerer Zustand „Zugang hinzufügen“ am Handy. */
class OnboardingScreenshots {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = BrowserScreenshots.SMALL,
        showSystemUi = false,
        maxPercentDifference = 1.0,
    )

    @Test
    fun anmeldungOhneZugangWeiter() {
        paparazzi.snapshot {
            AppTheme(AppSettings(), isTv = false) {
                AppBackground {
                    val s = LocalAppStyle.current
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Spacer(Modifier.height(24.dp))
                        Text("Willkommen", color = s.onSurface, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Text(Onboarding.WELCOME_BODY, color = s.onSurfaceDim, fontSize = 14.sp)
                        SecondaryButton(Onboarding.SKIP, onClick = {}, modifier = Modifier.fillMaxWidth())
                        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlassChip("Xtream Codes", selected = true, onClick = {})
                            GlassChip("M3U / M3U8", selected = false, onClick = {})
                            GlassChip("Freie Sender", selected = false, onClick = {})
                        }
                    }
                }
            }
        }
    }

}
