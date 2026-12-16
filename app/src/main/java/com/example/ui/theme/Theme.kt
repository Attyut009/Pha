package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PhantomColorScheme = darkColorScheme(
  primary = SpectralCyan,
  onPrimary = VoidMidnight,
  primaryContainer = CryptSurfaceElevated,
  onPrimaryContainer = SpectralCyan,
  secondary = EctoplasmGreen,
  onSecondary = VoidMidnight,
  secondaryContainer = CryptSurfaceElevated,
  onSecondaryContainer = EctoplasmGreen,
  tertiary = EmberOrange,
  onTertiary = VoidMidnight,
  background = VoidMidnight,
  onBackground = BoneWhite,
  surface = CryptSurface,
  onSurface = BoneWhite,
  surfaceVariant = CryptSurfaceElevated,
  onSurfaceVariant = AshGrey,
  outline = HauntedOutline,
  error = CrimsonBlast,
  onError = BoneWhite
)

private val PhantomShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(24.dp)
)

@Composable
fun PhantomJetTheme(
  content: @Composable () -> Unit
) {
  MaterialTheme(
    colorScheme = PhantomColorScheme,
    typography = PhantomTypography,
    shapes = PhantomShapes,
    content = content
  )
}
