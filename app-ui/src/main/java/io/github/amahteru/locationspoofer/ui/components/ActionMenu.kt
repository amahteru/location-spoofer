package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.ui.R

class MenuAction(
    val text: String,
    val icon: ImageVector,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
fun deleteAction(onDelete: () -> Unit) =
    MenuAction(
        stringResource(R.string.delete),
        Icons.Rounded.DeleteOutline,
        destructive = true,
        onClick = onDelete,
    )

@Composable
fun ActionMenu(expanded: Boolean, onDismiss: () -> Unit, groups: List<List<MenuAction>>) {
    DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismiss) {
        groups.forEachIndexed { groupIndex, actions ->
            if (groupIndex > 0) Spacer(Modifier.height(MenuDefaults.GroupSpacing))
            DropdownMenuGroup(shapes = MenuDefaults.groupShape(groupIndex, groups.size)) {
                actions.forEachIndexed { index, action ->
                    DropdownMenuItem(
                        onClick = {
                            onDismiss()
                            action.onClick()
                        },
                        text = { Text(action.text) },
                        shape = MenuDefaults.itemShape(index, actions.size).shape,
                        leadingIcon = { Icon(action.icon, contentDescription = null) },
                        colors =
                            if (action.destructive)
                                MenuDefaults.itemColors(
                                    textColor = MaterialTheme.colorScheme.error,
                                    leadingIconColor = MaterialTheme.colorScheme.error,
                                )
                            else MenuDefaults.itemColors(),
                    )
                }
            }
        }
    }
}

@Composable
fun MoreActionsButton(vararg groups: List<MenuAction>) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AppIconButton(
            Icons.Rounded.MoreVert,
            stringResource(R.string.more_options),
            onClick = { expanded = true },
        )
        ActionMenu(expanded, onDismiss = { expanded = false }, groups = groups.toList())
    }
}
