package com.gytxtx.openjbd

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp

internal data class SettingOption(val value: String, val label: Int, val shortLabel: Int = label)

internal enum class SettingMenu(
    val title: Int,
    val icon: Int,
    val options: List<SettingOption>,
    val defaultIndex: Int = 0
) {
    Theme(
        R.string.setting_theme,
        R.drawable.ic_dark_mode_24,
        listOf(
            SettingOption(AppSettings.VALUE_SYSTEM, R.string.setting_theme_system),
            SettingOption(AppSettings.VALUE_LIGHT, R.string.setting_theme_light),
            SettingOption(AppSettings.VALUE_DARK, R.string.setting_theme_dark)
        )
    ),
    Language(
        R.string.setting_language,
        R.drawable.ic_language_24,
        listOf(
            SettingOption(AppSettings.VALUE_SYSTEM, R.string.setting_language_system),
            SettingOption(AppSettings.VALUE_ZH, R.string.setting_language_zh),
            SettingOption(AppSettings.VALUE_EN, R.string.setting_language_en)
        )
    ),
    Temperature(
        R.string.setting_temperature_unit,
        R.drawable.ic_thermostat_24,
        listOf(
            SettingOption(AppSettings.VALUE_C, R.string.setting_temp_celsius, R.string.unit_celsius),
            SettingOption(AppSettings.VALUE_F, R.string.setting_temp_fahrenheit, R.string.unit_fahrenheit)
        )
    ),
    CellView(
        R.string.setting_cell_view,
        R.drawable.ic_grid_view_24,
        listOf(
            SettingOption(AppSettings.VALUE_CELL_LIST, R.string.setting_cell_view_list),
            SettingOption(AppSettings.VALUE_CELL_GRID, R.string.setting_cell_view_grid)
        )
    ),
    Refresh(
        R.string.setting_refresh_interval,
        R.drawable.ic_sync_24,
        listOf(
            SettingOption(AppSettings.VALUE_REFRESH_1S, R.string.setting_refresh_1s),
            SettingOption(AppSettings.VALUE_REFRESH_2S, R.string.setting_refresh_2s),
            SettingOption(AppSettings.VALUE_REFRESH_5S, R.string.setting_refresh_5s),
            SettingOption(AppSettings.VALUE_REFRESH_10S, R.string.setting_refresh_10s)
        ),
        defaultIndex = 1
    )
}

internal data class SettingsValues(
    val theme: String,
    val language: String,
    val temperature: String,
    val cellView: String,
    val refresh: String,
    val autoConnect: Boolean
) {
    companion object {
        fun read(context: Context) = SettingsValues(
            theme = AppSettings.themeValue(context),
            language = AppSettings.languageValue(context),
            temperature = AppSettings.prefs(context).getString(AppSettings.PREF_TEMP_UNIT, AppSettings.VALUE_C)
                ?: AppSettings.VALUE_C,
            cellView = AppSettings.cellViewValue(context),
            refresh = AppSettings.refreshIntervalValue(context),
            autoConnect = AppSettings.autoConnectEnabled(context)
        )
    }
}

@Composable
internal fun SettingsScreen(
    values: SettingsValues,
    onSelect: (SettingMenu, String) -> Unit,
    onAutoConnect: (Boolean) -> Unit,
    onAbout: () -> Unit
) {
    var activeMenu by rememberSaveable { mutableStateOf<SettingMenu?>(null) }
    val showMenu: (SettingMenu) -> Unit = { activeMenu = it }
    val sections = listOf<@Composable () -> Unit>(
        {
            SettingsSection(R.string.settings_group_monitoring) {
                SegmentSurface(0, 3) { SegmentedSetting(SettingMenu.CellView, values.cellView, onSelect) }
                SegmentSurface(1, 3) { SegmentedSetting(SettingMenu.Temperature, values.temperature, onSelect) }
                SegmentSurface(2, 3) { SettingsMenuRow(SettingMenu.Refresh, values.refresh, showMenu) }
            }
        },
        {
            SettingsSection(R.string.settings_group_connection) {
                SegmentSurface(0, 1) {
                    ListDetailRow(
                        R.drawable.ic_bluetooth_searching_24,
                        stringResource(R.string.setting_auto_connect),
                        subtitle = stringResource(R.string.setting_auto_connect_subtitle),
                        modifier = Modifier.toggleable(values.autoConnect, role = Role.Switch, onValueChange = onAutoConnect)
                    ) {
                        Switch(checked = values.autoConnect, onCheckedChange = null, thumbContent = {
                            SwitchThumb(values.autoConnect)
                        })
                    }
                }
            }
        },
        {
            SettingsSection(R.string.settings_group_appearance) {
                SegmentSurface(0, 2) { SettingsMenuRow(SettingMenu.Theme, values.theme, showMenu) }
                SegmentSurface(1, 2) { SettingsMenuRow(SettingMenu.Language, values.language, showMenu) }
            }
        },
        {
            SegmentSurface(0, 1) {
                ListDetailRow(
                    R.drawable.ic_info_24,
                    stringResource(R.string.setting_about),
                    stringResource(R.string.setting_about_subtitle),
                    Modifier.clickable(role = Role.Button, onClick = onAbout)
                ) { RowChevron() }
            }
        }
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageWidthDp = pageMeasure(maxWidth)
        val panelCount = contentColumns(pageWidthDp)
        val runs = distributeSections(sections, panelCount)
        val panelPairs = runs.map { run -> @Composable { run.forEach { it() } } }
        Column(
            modifier = Modifier.fillMaxSize().pageWidth(pageWidthDp).verticalScroll(rememberScrollState())
                .padding(start = PageGutter, top = 8.dp, end = PageGutter, bottom = 24.dp)
        ) {
            ResponsivePanels(
                columns = runs.size,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                panels = panelPairs
            )
        }
    }
    activeMenu?.let { menu ->
        val current = when (menu) {
            SettingMenu.Theme -> values.theme
            SettingMenu.Language -> values.language
            SettingMenu.Temperature -> values.temperature
            SettingMenu.CellView -> values.cellView
            SettingMenu.Refresh -> values.refresh
        }
        SettingsDialog(menu, current, onDismiss = { activeMenu = null }) { value ->
            activeMenu = null
            if (value != current) onSelect(menu, value)
        }
    }
}

@Composable
private fun SettingsSection(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ListSectionHeading(title, Modifier.padding(start = 4.dp), MaterialTheme.colorScheme.primary)
        ListGroup(content = content)
    }
}

private fun SettingMenu.selectedOption(current: String) =
    options.firstOrNull { it.value == current } ?: options[defaultIndex]

@Composable
private fun SegmentedSetting(menu: SettingMenu, current: String, onSelect: (SettingMenu, String) -> Unit) {
    val selected = menu.selectedOption(current)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconTile(menu.icon, Modifier.size(36.dp), shape = MaterialTheme.shapes.small, iconSize = 20.dp)
            ListSectionHeading(menu.title)
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            menu.options.forEachIndexed { index, option ->
                val isSelected = option == selected
                SegmentedButton(
                    selected = isSelected,
                    onClick = { if (option.value != current) onSelect(menu, option.value) },
                    shape = SegmentedButtonDefaults.itemShape(index, menu.options.size),
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    icon = {
                        SegmentedButtonDefaults.Icon(
                            active = isSelected,
                            activeContent = {
                                Icon(
                                    painterResource(R.drawable.ic_check_24),
                                    contentDescription = null,
                                    modifier = Modifier.size(SegmentedButtonDefaults.IconSize)
                                )
                            }
                        )
                    }
                ) {
                    val labelModifier = if (option.shortLabel != option.label) {
                        val spokenLabel = stringResource(option.label)
                        Modifier.clearAndSetSemantics { contentDescription = spokenLabel }
                    } else Modifier
                    Text(stringResource(option.shortLabel), labelModifier)
                }
            }
        }
    }
}

@Composable
private fun SettingsMenuRow(menu: SettingMenu, current: String, showMenu: (SettingMenu) -> Unit) {
    ListDetailRow(
        menu.icon,
        stringResource(menu.title),
        stringResource(menu.selectedOption(current).label),
        Modifier.clickable(role = Role.Button) { showMenu(menu) }
    ) { RowChevron() }
}

@Composable
private fun SettingsDialog(
    menu: SettingMenu,
    current: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val selected = menu.selectedOption(current)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { ListSectionHeading(menu.title) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                menu.options.forEach { option ->
                    val isSelected = option == selected
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(isSelected, role = Role.RadioButton) { onSelect(option.value) }
                            .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = isSelected, onClick = null)
                        Text(stringResource(option.label), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

@Composable
private fun SwitchThumb(checked: Boolean) {
    Icon(
        painterResource(if (checked) R.drawable.ic_check_24 else R.drawable.ic_close_24),
        contentDescription = null,
        modifier = Modifier.size(SwitchDefaults.IconSize)
    )
}
