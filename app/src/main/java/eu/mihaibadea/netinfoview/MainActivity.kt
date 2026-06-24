package eu.mihaibadea.netinfoview

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import eu.mihaibadea.netinfoview.ui.NetworkInfoScreen
import eu.mihaibadea.netinfoview.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Let the transparent bottom bar show the backdrop without a contrast scrim.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            var overrideDarkTheme by rememberSaveable { mutableStateOf<Boolean?>(null) }
            val darkTheme = overrideDarkTheme ?: isSystemInDarkTheme()

            AppTheme(darkTheme = darkTheme) {
                // Match system-bar icon contrast to the theme. Bar backgrounds stay
                // transparent via enableEdgeToEdge() + the XML window theme.
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !darkTheme
                        isAppearanceLightNavigationBars = !darkTheme
                    }
                }

                NetworkInfoScreen(
                    modifier = Modifier,
                    isDark = darkTheme,
                    onToggleTheme = { overrideDarkTheme = !(darkTheme) }
                )
            }
        }
    }
}
