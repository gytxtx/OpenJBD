package com.gytxtx.openjbd

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.io.IOException

private data class LicenseItem(
    @param:StringRes val name: Int,
    @param:StringRes val licenseName: Int = R.string.license_apache_2,
    @param:RawRes val text: Int = R.raw.license_apache_20
)

private val licenseItems = listOf(
    LicenseItem(R.string.license_item_openjbd, R.string.license_mit, R.raw.license_mit),
    LicenseItem(R.string.license_item_compose),
    LicenseItem(R.string.license_item_material_components),
    LicenseItem(R.string.license_item_material_symbols),
    LicenseItem(R.string.license_item_navigation),
    LicenseItem(R.string.license_item_lifecycle),
    LicenseItem(R.string.license_item_hilt),
    LicenseItem(R.string.license_item_core_ktx),
    LicenseItem(R.string.license_item_appcompat),
    LicenseItem(R.string.license_item_datastore),
    LicenseItem(R.string.license_item_kotlinx_serialization),
    LicenseItem(R.string.license_item_fragment)
)

@Composable
internal fun LicensesScreen(onBack: () -> Unit) {
    var selectedName by rememberSaveable { mutableStateOf<Int?>(null) }
    AboutPage(R.string.licenses_title, onBack) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).pageWidth(560.dp),
            contentPadding = PaddingValues(start = PageGutter, top = 12.dp, end = PageGutter, bottom = 24.dp)
        ) {
            item("licenses") {
                GroupCard {
                    licenseItems.forEachIndexed { index, item ->
                        if (index > 0) InsetDivider(start = 72.dp)
                        AboutListRow(
                            R.drawable.ic_description_24,
                            item.name,
                            subtitle = stringResource(item.licenseName),
                            onClick = { selectedName = item.name }
                        )
                    }
                }
            }
        }
    }
    licenseItems.firstOrNull { it.name == selectedName }?.let { item ->
        LicenseDetailsDialog(item, onDismiss = { selectedName = null })
    }
}

@Composable
private fun LicenseDetailsDialog(item: LicenseItem, onDismiss: () -> Unit) {
    val resources = LocalResources.current
    val text = remember(resources, item.text) {
        try {
            resources.openRawResource(item.text).bufferedReader().use { it.readText() }
        } catch (_: IOException) {
            ""
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(item.name),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge
                )
                StatusBadge(stringResource(item.licenseName), BadgeTone.Accent)
            }
        },
        text = {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Text(
                    text,
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(14.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.ok))
            }
        }
    )
}
