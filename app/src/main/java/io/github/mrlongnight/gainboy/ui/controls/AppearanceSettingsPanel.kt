package io.github.mrlongnight.gainboy.ui.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mrlongnight.gainboy.ui.state.UiAppearanceController
import io.github.mrlongnight.gainboy.ui.theme.ColorVariant
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import io.github.mrlongnight.gainboy.ui.theme.UiStyle
import io.github.mrlongnight.gainboy.ui.theme.isRetroGbc

@Composable
fun AppearanceSettingsPanel(controller: UiAppearanceController) {
    val settings by controller.settings.collectAsStateWithLifecycle()
    val style = UiStyle.fromStored(settings.uiStyle)
    val variant = ColorVariant.fromStored(settings.colorVariant)
    val variants = if (style == UiStyle.MODERN) {
        listOf(ColorVariant.DARK, ColorVariant.LIGHT)
    } else {
        listOf(ColorVariant.GBC_TEAL, ColorVariant.GBC_BERRY, ColorVariant.GBC_KIWI)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ChoiceDropdown(
            label = "Stil",
            selected = if (style == UiStyle.MODERN) "Modern" else "Retro · Game Boy Color",
            options = listOf("MODERN" to "Modern", "RETRO_GBC" to "Retro · Game Boy Color"),
            onSelected = { controller.setStyle(UiStyle.fromStored(it)) }
        )
        ChoiceDropdown(
            label = "Farbpalette",
            selected = variantLabel(variant),
            options = variants.map { it.name to variantLabel(it) },
            onSelected = { controller.setColorVariant(ColorVariant.fromStored(it)) }
        )
        Text(
            if (isRetroGbc()) {
                "Eckige Bedienelemente, Segment-Meter und kontrastreiche Handheld-Farben."
            } else {
                "Das cleane GainBoy-Design mit dunkler oder heller Oberfläche."
            },
            color = GainBoyColors.Muted,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun ChoiceDropdown(
    label: String,
    selected: String,
    options: List<Pair<String, String>>,
    onSelected: (String) -> Unit
) {
    var expanded by rememberSaveable(label) { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(
                if (isRetroGbc()) 0.dp else 8.dp
            )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("$label: $selected", color = GainBoyColors.Text)
                Text("▾", color = GainBoyColors.Olive)
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { (value, title) ->
                DropdownMenuItem(
                    text = { Text(title) },
                    onClick = {
                        expanded = false
                        onSelected(value)
                    }
                )
            }
        }
    }
}

private fun variantLabel(variant: ColorVariant): String = when (variant) {
    ColorVariant.DARK -> "Dark"
    ColorVariant.LIGHT -> "Light"
    ColorVariant.GBC_TEAL -> "GBC · Teal"
    ColorVariant.GBC_BERRY -> "GBC · Berry"
    ColorVariant.GBC_KIWI -> "GBC · Kiwi"
}
