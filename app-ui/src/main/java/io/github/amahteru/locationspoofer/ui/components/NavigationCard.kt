package io.github.amahteru.locationspoofer.ui.components

import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
fun NavigationListItem(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    ListItem(
        onClick = onClick,
        modifier = modifier,
        leadingContent = {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        supportingContent = summary?.let { { Text(it) } },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    ) {
        Text(title)
    }
}

@Composable
fun NavigationCard(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    summary: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Card(modifier = Modifier.fillMaxWidth(), colors = AppDefaults.cardColors()) {
        NavigationListItem(
            icon = icon,
            title = title,
            onClick = onClick,
            summary = summary,
            trailing = trailing
        )
    }
}
