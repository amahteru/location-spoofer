package io.github.amahteru.locationspoofer.ui.screen.settings

import android.content.ClipData
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.ListSectionScope
import io.github.amahteru.locationspoofer.ui.components.SubPage
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import kotlinx.coroutines.launch

@Composable
fun SignatureAuthScreen(uiState: AppState, onClose: () -> Unit) {
    val packageName = LocalContext.current.packageName
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    fun ListSectionScope.copyableItem(@StringRes label: Int, value: String, shown: String) =
        item { shapes ->
            SegmentedListItem(
                onClick = {
                    scope.launch {
                        clipboard.setClipEntry(ClipData.newPlainText(null, value).toClipEntry())
                    }
                },
                shapes = shapes,
                overlineContent = { Text(stringResource(label)) },
                trailingContent = {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.copy),
                    )
                },
                colors = AppDefaults.listItemColors(),
            ) {
                Text(shown, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

    val readingText = stringResource(R.string.reading_signature)
    SubPage(title = stringResource(R.string.env_and_signature), onBack = onClose) {
        ListSection {
            copyableItem(R.string.app_package_name, packageName, packageName)
            copyableItem(
                R.string.app_sha1,
                uiState.appSha1,
                uiState.appSha1.ifBlank { readingText },
            )
        }
    }
}
