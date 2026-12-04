package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun <T> SingleChoiceSegmentedRow(
    options: List<T>,
    selected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable (T) -> Unit)? = null,
    content: @Composable (T) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            val active = selected(option)
            SegmentedButton(
                selected = active,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                icon =
                    if (icon != null) {
                        {
                            SegmentedButtonDefaults.Icon(
                                active = active,
                                inactiveContent = { icon(option) },
                            )
                        }
                    } else {
                        { SegmentedButtonDefaults.Icon(active) }
                    },
            ) {
                content(option)
            }
        }
    }
}
