package com.gytxtx.openjbd

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun AboutScreen(
    version: String,
    repositoryUrl: String,
    onOpenSource: () -> Unit,
    onOpenLicenses: () -> Unit,
    onBack: () -> Unit
) {
    AboutPage(R.string.about_title, onBack) { padding ->
        // Wide pages get a little more reading measure without turning the card into a banner.
        val contentWidth = if (LocalConfiguration.current.screenWidthDp >= 840) 720.dp else 560.dp
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                .pageWidth(contentWidth)
                .verticalScroll(rememberScrollState()).padding(horizontal = PageGutter, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val colors = MaterialTheme.colorScheme
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer
            ) {
                Column(
                    Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SignalIllustration(R.drawable.ic_bolt_filled_24, 104.dp)
                    Text(
                        stringResource(R.string.app_name),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineLarge,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        stringResource(R.string.about_description),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                }
            }
            ListGroup(Modifier.padding(top = 16.dp)) {
                SegmentSurface(0, 4) {
                    AboutListRow(R.drawable.ic_info_24, R.string.about_item_app_version, version)
                }
                SegmentSurface(1, 4) {
                    AboutListRow(
                        R.drawable.ic_person_24,
                        R.string.about_item_developer,
                        stringResource(R.string.about_developer_name)
                    )
                }
                SegmentSurface(2, 4) {
                    AboutListRow(R.drawable.ic_code_24, R.string.about_item_source_code, repositoryUrl, onOpenSource)
                }
                SegmentSurface(3, 4) {
                    AboutListRow(R.drawable.ic_description_24, R.string.about_item_licenses, onClick = onOpenLicenses)
                }
            }
        }
    }
}

@Composable
internal fun AboutPage(
    @StringRes title: Int,
    onBack: () -> Unit,
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            PageAppBar(title, navigationIcon = { AppBarAction(R.drawable.ic_arrow_back_24, R.string.action_back, onBack) })
        },
        content = content
    )
}

@Composable
internal fun AboutListRow(
    @DrawableRes icon: Int,
    @StringRes title: Int,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null
) {
    val interaction = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    val trailing: (@Composable () -> Unit)? = if (onClick != null) {
        { RowChevron() }
    } else null
    ListDetailRow(icon, stringResource(title), subtitle, interaction, trailing = trailing)
}
