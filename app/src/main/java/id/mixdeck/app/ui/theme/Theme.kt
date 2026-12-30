package id.mixdeck.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object MixDeckColors {
    val ConsoleGround = Color(0xFF0D1014)
    val ChassisSurface = Color(0xFF151A21)
    val StripSurface = Color(0xFF1C232D)
    val StripRaised = Color(0xFF232C39)
    val ControlBorder = Color(0xFF4A5A6D)
    val BorderBright = Color(0xFF6B7D92)
    val WellBorder = Color(0xFF2A3442)
    val TextPrimary = Color(0xFFF0F4F8)
    val TextSecondary = Color(0xFF9FB0C3)
    val TextMuted = Color(0xFF8B9DB2)
    val AccentAmber = Color(0xFFF59E0B)
    val AmberText = Color(0xFFFBBF24)
    val MeterGreen = Color(0xFF22C55E)
    val MeterYellow = Color(0xFFF59E0B)
    val MuteRed = Color(0xFFC81E1E)
    val SoloCyan = Color(0xFF38BDF8)
    val MeterTrackBg = Color(0xFF11161D)
}

private val ConsoleDarkScheme = darkColorScheme(
    primary = MixDeckColors.AccentAmber,
    onPrimary = MixDeckColors.ConsoleGround,
    secondary = MixDeckColors.SoloCyan,
    onSecondary = MixDeckColors.ConsoleGround,
    background = MixDeckColors.ConsoleGround,
    onBackground = MixDeckColors.TextPrimary,
    surface = MixDeckColors.ChassisSurface,
    onSurface = MixDeckColors.TextPrimary,
    surfaceVariant = MixDeckColors.StripSurface,
    onSurfaceVariant = MixDeckColors.TextSecondary,
    outline = MixDeckColors.ControlBorder,
    error = MixDeckColors.MuteRed,
    onError = Color.White
)

val TabularReadoutStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontFeatureSettings = "tnum",
    fontWeight = FontWeight.SemiBold,
    fontSize = 12.sp,
    color = MixDeckColors.TextPrimary
)

private val ConsoleTypography = Typography(
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        color = MixDeckColors.TextPrimary
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        color = MixDeckColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        color = MixDeckColors.TextPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontFeatureSettings = "tnum",
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        color = MixDeckColors.TextSecondary
    )
)

@Composable
fun MixDeckTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ConsoleDarkScheme,
        typography = ConsoleTypography,
        content = content
    )
}
