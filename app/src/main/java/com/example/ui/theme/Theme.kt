package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class ChatLankaExtendedColors(
  val isDark: Boolean,
  val incomingBubble: Color,
  val outgoingBubbleStart: Color,
  val outgoingBubbleEnd: Color,
  val outgoingText: Color,
  val onlineDot: Color,
  val readTick: Color,
  val subtleBorder: Color,
  val cardSurface: Color,
  val mutedText: Color,
)

val LocalChatLankaColors =
  staticCompositionLocalOf {
    ChatLankaExtendedColors(
      isDark = true,
      incomingBubble = IncomingBubbleDark,
      outgoingBubbleStart = OutgoingBubbleStart,
      outgoingBubbleEnd = OutgoingBubbleEnd,
      outgoingText = TextPrimary,
      onlineDot = OnlineGreen,
      readTick = ReadBlue,
      subtleBorder = BorderSubtle,
      cardSurface = NavyElevated,
      mutedText = TextMuted,
    )
  }

private val ChatLankaDarkScheme =
  darkColorScheme(
    primary = BluePrimary,
    onPrimary = TextPrimary,
    primaryContainer = BlueContainer,
    onPrimaryContainer = BlueSoft,
    secondary = BlueSky,
    onSecondary = NavyBg,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = BlueSky,
    tertiary = BlueSoft,
    onTertiary = NavyBg,
    background = NavyBg,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = NavyElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = NavyBg,
    surfaceContainerLow = NavySurface,
    surfaceContainer = NavyElevated,
    surfaceContainerHigh = NavyGlass,
    surfaceContainerHighest = NavyHighlight,
    outline = BorderSubtle,
    outlineVariant = BorderSubtle.copy(alpha = 0.6f),
    error = ErrorCoral,
    onError = TextPrimary,
    errorContainer = ErrorContainer,
    onErrorContainer = ErrorCoral,
  )

private val ChatLankaLightScheme =
  lightColorScheme(
    primary = BluePrimary,
    onPrimary = Color.White,
    primaryContainer = LightBubbleOutgoing,
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevated,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBg,
    surfaceContainer = LightElevated,
    outline = LightBorder,
    error = Color(0xFFDC2626),
    onError = Color.White,
  )

val ChatLankaShapes =
  Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun ChatLankaTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
  val colorScheme = if (darkTheme) ChatLankaDarkScheme else ChatLankaLightScheme
  val extended =
    if (darkTheme) {
      ChatLankaExtendedColors(
        isDark = true,
        incomingBubble = IncomingBubbleDark,
        outgoingBubbleStart = OutgoingBubbleStart,
        outgoingBubbleEnd = OutgoingBubbleEnd,
        outgoingText = TextPrimary,
        onlineDot = OnlineGreen,
        readTick = ReadBlue,
        subtleBorder = BorderSubtle,
        cardSurface = NavyElevated,
        mutedText = TextMuted,
      )
    } else {
      ChatLankaExtendedColors(
        isDark = false,
        incomingBubble = LightBubbleIncoming,
        outgoingBubbleStart = Color(0xFF2563EB),
        outgoingBubbleEnd = Color(0xFF1D4ED8),
        outgoingText = Color.White,
        onlineDot = OnlineGreen,
        readTick = Color(0xFF38BDF8),
        subtleBorder = LightBorder,
        cardSurface = LightSurface,
        mutedText = LightTextSecondary,
      )
    }

  CompositionLocalProvider(LocalChatLankaColors provides extended) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      shapes = ChatLankaShapes,
      content = content,
    )
  }
}
