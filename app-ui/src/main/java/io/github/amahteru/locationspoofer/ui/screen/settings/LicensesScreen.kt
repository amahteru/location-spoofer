package io.github.amahteru.locationspoofer.ui.screen.settings

import androidx.annotation.RawRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.mikepenz.aboutlibraries.ui.compose.android.produceLibraries
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.mikepenz.aboutlibraries.ui.compose.style.LibraryActionBadges
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.NavigationItem
import io.github.amahteru.locationspoofer.ui.components.SectionTitle
import io.github.amahteru.locationspoofer.ui.components.ShapeBadge
import io.github.amahteru.locationspoofer.ui.components.SubPage

@Composable
fun LicensesScreen(@RawRes librariesRes: Int, onClose: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val libraries by produceLibraries(librariesRes)

    SubPage(
        title = stringResource(R.string.licenses_title),
        onBack = onClose,
        scrollable = false,
    ) {
        LibrariesContainer(
            libraries = libraries,
            modifier = Modifier.weight(1f),
            actionLabels =
                LibraryActionBadges(
                    source = stringResource(R.string.licenses_action_source),
                    website = stringResource(R.string.licenses_action_website),
                    sponsor = stringResource(R.string.licenses_action_sponsor),
                    viewLicense = stringResource(R.string.licenses_action_view_license),
                ),
            header = {
                item {
                    ListSection(title = stringResource(R.string.licenses_project_section)) {
                        item { shapes ->
                            NavigationItem(
                                shapes = shapes,
                                title = stringResource(R.string.licenses_project_title),
                                onClick = {
                                    uriHandler.openUri(
                                        "https://github.com/amahteru/location-spoofer/blob/main/LICENSE"
                                    )
                                },
                                trailing = {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                    )
                                },
                            ) {
                                ShapeBadge(Icons.Rounded.Gavel)
                            }
                        }
                    }
                }
                item {
                    SectionTitle(stringResource(R.string.licenses_third_party_section))
                }
            },
        )
    }
}
