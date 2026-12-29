package com.snapper.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
internal fun SettingsScreen(selected: SnapperTheme, onTheme: (SnapperTheme) -> Unit, onBack: () -> Unit) {
    Scaffold(topBar = { BackTopBar("Themes", onBack) }) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            items(SnapperTheme.entries) { theme -> ThemeRow(theme, theme == selected) { onTheme(theme) } }
        }
    }
}

@Composable
private fun ThemeRow(theme: SnapperTheme, selected: Boolean, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    ListItem(
        headlineContent = { Text(theme.title) },
        supportingContent = { Text(theme.description) },
        leadingContent = {
            Box(
                Modifier.size(48.dp).clip(shape).background(theme.preview)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            )
        },
        trailingContent = { RadioButton(selected, onClick = null) },
        modifier = Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
    )
}
