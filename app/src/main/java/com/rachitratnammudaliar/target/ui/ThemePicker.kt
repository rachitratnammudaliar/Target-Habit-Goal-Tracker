package com.rachitratnammudaliar.target.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rachitratnammudaliar.target.ui.theme.ThemeMode

/** Every theme as a chip with a dot in its accent colour, wrapping onto as many lines as it needs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemePicker(selected: ThemeMode, onPick: (ThemeMode) -> Unit) {
    androidx.compose.material3.Text("Theme", style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ThemeMode.entries.forEach { m ->
            FilterChip(
                selected = m == selected,
                onClick = { onPick(m) },
                label = { Text(m.label) },
                leadingIcon = m.tokens?.let { tk -> { Box(Modifier.size(14.dp).background(tk.accent, CircleShape)) } },
            )
        }
    }
}
