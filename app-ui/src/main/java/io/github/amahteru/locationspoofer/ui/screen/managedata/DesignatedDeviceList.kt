package io.github.amahteru.locationspoofer.ui.screen.managedata

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppIconButton
import io.github.amahteru.locationspoofer.ui.components.AppTextButton
import io.github.amahteru.locationspoofer.ui.components.LabelTone
import io.github.amahteru.locationspoofer.ui.components.RadioItem
import io.github.amahteru.locationspoofer.ui.components.SectionTitle
import io.github.amahteru.locationspoofer.ui.components.StatusLabel
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

data class DeviceBadge(@StringRes val text: Int, val tone: LabelTone)

fun <T> LazyListScope.deviceItems(
    @StringRes title: Int,
    @StringRes addLabel: Int,
    @StringRes autoLabel: Int,
    @StringRes emptyText: Int,
    items: List<T>,
    id: (T) -> String,
    isSelected: (T) -> Boolean,
    headline: (T) -> String,
    badges: (T) -> List<DeviceBadge> = { emptyList() },
    details: (T) -> List<String>,
    onSelect: (String?) -> Unit,
    onAdd: () -> Unit,
    onEdit: (T) -> Unit,
    onDelete: (String) -> Unit,
) {
    item(key = "$title-title") {
        Row(Modifier.animateItem(), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(title), Modifier.weight(1f))
            AppTextButton(stringResource(addLabel), onAdd, icon = Icons.Rounded.Add)
        }
    }
    item(key = "$title-auto") {
        RadioItem(
            shapes = ListItemDefaults.segmentedShapes(0, items.size + 1),
            selected = items.none(isSelected),
            onSelect = { onSelect(null) },
            modifier = Modifier.animateItem(),
        ) {
            Text(stringResource(autoLabel))
        }
    }
    if (items.isEmpty()) {
        item(key = "$title-empty") {
            Text(
                text = stringResource(emptyText),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.animateItem().padding(AppSpacing.lg),
            )
        }
    }
    itemsIndexed(items, key = { _, item -> "$title-${id(item)}" }) { index, item ->
        RadioItem(
            shapes = ListItemDefaults.segmentedShapes(index + 1, items.size + 1),
            selected = isSelected(item),
            onSelect = { onSelect(id(item)) },
            modifier = Modifier.animateItem(),
            supporting = {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    details(item).forEach { line ->
                        Text(line, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    val itemBadges = badges(item)
                    if (itemBadges.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                            itemBadges.forEach {
                                StatusLabel(text = stringResource(it.text), tone = it.tone)
                            }
                        }
                    }
                }
            },
            trailing = {
                Row {
                    AppIconButton(
                        Icons.Rounded.Edit,
                        stringResource(R.string.edit),
                        onClick = { onEdit(item) },
                    )
                    AppIconButton(
                        Icons.Rounded.DeleteOutline,
                        stringResource(R.string.delete),
                        onClick = { onDelete(id(item)) },
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            },
        ) {
            Text(headline(item), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
