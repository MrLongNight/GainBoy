package io.github.mrlongnight.gainboy.ui.theme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
private val GainBoyScheme=darkColorScheme(
 primary=GainBoyColors.Olive,onPrimary=GainBoyColors.Background,secondary=GainBoyColors.Amber,
 background=GainBoyColors.Background,surface=GainBoyColors.Card,surfaceVariant=GainBoyColors.Outline,
 onBackground=GainBoyColors.Text,onSurface=GainBoyColors.Text,outline=GainBoyColors.Outline,error=GainBoyColors.Play
)
@Composable fun GainBoyTheme(content:@Composable ()->Unit){
 MaterialTheme(colorScheme=GainBoyScheme,typography=GainBoyTypography,content=content)
}