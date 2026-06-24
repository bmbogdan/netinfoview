package eu.mihaibadea.netinfoview.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------------------
// Warm Blue brand palette (see android-design-system/colors.md — drift = bug).
// ---------------------------------------------------------------------------

// Light scheme
val LightPrimary             = Color(0xFF3D5A80)
val LightOnPrimary           = Color(0xFFFFFFFF)
val LightPrimaryContainer    = Color(0xFFD6E2F5)
val LightOnPrimaryContainer  = Color(0xFF0E1B30)
val LightSecondary           = Color(0xFF5E7A95)
val LightOnSecondary         = Color(0xFFFFFFFF)
val LightSecondaryContainer  = Color(0xFFE0EAF3)
val LightOnSecondaryContainer= Color(0xFF1A2A3C)
val LightTertiary            = Color(0xFFC36A4E)
val LightOnTertiary          = Color(0xFFFFFFFF)
val LightTertiaryContainer   = Color(0xFFFDD9CC)
val LightOnTertiaryContainer = Color(0xFF3E1502)
val LightError               = Color(0xFFBA1A1A)
val LightOnError             = Color(0xFFFFFFFF)
val LightErrorContainer      = Color(0xFFFFDAD6)
val LightOnErrorContainer    = Color(0xFF410002)
val LightBackground          = Color(0xFFFBF8F3)
val LightOnBackground        = Color(0xFF1C1A17)
val LightSurface             = Color(0xFFFBF8F3)
val LightOnSurface           = Color(0xFF1C1A17)
val LightSurfaceVariant      = Color(0xFFE8E2D6)
val LightOnSurfaceVariant    = Color(0xFF4A4640)
val LightSurfaceTint         = Color(0xFF3D5A80)
val LightOutline             = Color(0xFF7B766C)
val LightOutlineVariant      = Color(0xFFCDC7BC)
val LightInverseSurface      = Color(0xFF312E2A)
val LightInverseOnSurface    = Color(0xFFF4EFE8)
val LightInversePrimary      = Color(0xFFA8C3EE)
val LightScrim               = Color(0xFF000000)

// Dark scheme
val DarkPrimary              = Color(0xFFA8C3EE)
val DarkOnPrimary            = Color(0xFF0E2950)
val DarkPrimaryContainer     = Color(0xFF234876)
val DarkOnPrimaryContainer   = Color(0xFFD6E2F5)
val DarkSecondary            = Color(0xFFB6CFE0)
val DarkOnSecondary          = Color(0xFF1F3447)
val DarkSecondaryContainer   = Color(0xFF34495D)
val DarkOnSecondaryContainer = Color(0xFFE0EAF3)
val DarkTertiary             = Color(0xFFFFB59E)
val DarkOnTertiary           = Color(0xFF5D1A07)
val DarkTertiaryContainer    = Color(0xFF7C341E)
val DarkOnTertiaryContainer  = Color(0xFFFDD9CC)
val DarkError                = Color(0xFFFFB4AB)
val DarkOnError              = Color(0xFF690005)
val DarkErrorContainer       = Color(0xFF93000A)
val DarkOnErrorContainer     = Color(0xFFFFDAD6)
val DarkBackground           = Color(0xFF14130F)
val DarkOnBackground         = Color(0xFFE8E4DC)
val DarkSurface              = Color(0xFF14130F)
val DarkOnSurface            = Color(0xFFE8E4DC)
val DarkSurfaceVariant       = Color(0xFF4A4640)
val DarkOnSurfaceVariant     = Color(0xFFCDC7BC)
val DarkSurfaceTint          = Color(0xFFA8C3EE)
val DarkOutline              = Color(0xFF959087)
val DarkOutlineVariant       = Color(0xFF4A4640)
val DarkInverseSurface       = Color(0xFFE8E4DC)
val DarkInverseOnSurface     = Color(0xFF312E2A)
val DarkInversePrimary       = Color(0xFF3D5A80)
val DarkScrim                = Color(0xFF000000)

// ---------------------------------------------------------------------------
// Extended (non-M3) semantic colors. `success` drives the "online" indicator;
// keep light/dark values here, never inline a hex at a call site.
// ---------------------------------------------------------------------------
data class ExtendedColors(
    val success: Color,
    val onSuccess: Color,
)

val LightExtendedColors = ExtendedColors(
    success = Color(0xFF2E6B43),
    onSuccess = Color(0xFFFFFFFF),
)

val DarkExtendedColors = ExtendedColors(
    success = Color(0xFF8FD6A6),
    onSuccess = Color(0xFF0B3D20),
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }

val MaterialTheme.extended: ExtendedColors
    @Composable get() = LocalExtendedColors.current
