package com.gytxtx.openjbd.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class Material3ResourceTest {
    @Test
    fun appThemeUsesMaterial3ColorRoles() {
        val theme = style(parse("values/styles.xml"), "AppTheme")
        assertEquals("Theme.Material3.DayNight.NoActionBar", theme.getAttribute("parent"))
        assertItem(theme, "colorPrimaryContainer", "@color/primary_container")
        assertItem(theme, "colorOnPrimaryContainer", "@color/on_primary_container")
        assertItem(theme, "colorSecondaryContainer", "@color/secondary_container")
        assertItem(theme, "colorOnSecondaryContainer", "@color/on_secondary_container")
        assertItem(theme, "colorSurface", "@color/surface")
        assertItem(theme, "colorOnSurfaceVariant", "@color/on_surface_variant")
        assertItem(theme, "colorErrorContainer", "@color/error_container")
        assertItem(theme, "colorOnErrorContainer", "@color/on_error_container")
    }

    @Test
    fun lightAndDarkThemesProvideReadableTextAndControls() {
        val textPairs = listOf(
            "on_surface" to "surface",
            "on_surface_variant" to "surface",
            "primary" to "surface",
            "primary" to "surface_container",
            "primary" to "surface_container_low",
            "primary" to "secondary_container",
            "on_primary" to "primary",
            "on_primary_container" to "primary_container",
            "on_secondary" to "secondary",
            "on_secondary_container" to "secondary_container",
            "on_tertiary" to "tertiary",
            "on_tertiary_container" to "tertiary_container",
            "on_error" to "error",
            "on_error_container" to "error_container"
        )
        val tonalSurfaces = listOf(
            "surface_container_lowest",
            "surface_container_low",
            "surface_container",
            "surface_container_high",
            "surface_container_highest"
        )
        for (directory in listOf("values", "values-night")) {
            val colors = "$directory/colors.xml"
            for ((foreground, background) in textPairs) {
                assertContrastAtLeast(colors, foreground, background, 4.5)
            }
            for (surface in tonalSurfaces) {
                assertContrastAtLeast(colors, "on_surface", surface, 4.5)
                assertContrastAtLeast(colors, "on_surface_variant", surface, 4.5)
            }
            val luminances = tonalSurfaces.map { relativeLuminance(colorValue(colors, it)) }
            assertTrue("$directory tonal surfaces must be distinct and ordered", luminances.zipWithNext().all {
                (lower, higher) -> if (directory == "values") lower > higher else lower < higher
            })
            assertContrastAtLeast(colors, "outline", "surface", 3.0)
            assertContrastAtLeast(colors, "outline", "surface_container_lowest", 3.0)
            assertContrastAtLeast(colors, "outline", "surface_container_low", 3.0)
            assertContrastAtLeast(colors, "outline", "surface_variant", 3.0)
            assertContrastAtLeast(colors, "primary", "surface_variant", 3.0)
            assertContrastAtLeast(colors, "tertiary", "surface_variant", 3.0)
        }
    }

    @Test
    fun cardSurfacesAreVisuallyDistinctFromTheirPageBackground() {
        assertContrastAtLeast("values/colors.xml", "surface_container_lowest", "surface", 1.10)
        assertContrastAtLeast("values-night/colors.xml", "surface_container_low", "surface", 1.10)
    }

    @Test
    fun dashboardUsesReadableTelemetryColors() {
        val colors = "values/colors.xml"
        val textPairs = listOf(
            "dashboard_on_surface" to "dashboard_panel",
            "dashboard_on_surface_variant" to "dashboard_background",
            "dashboard_on_surface_variant" to "dashboard_panel",
            "dashboard_on_surface_variant" to "dashboard_panel_high",
            "on_telemetry_container" to "telemetry_container",
            "on_telemetry_accent" to "telemetry_accent",
            "dashboard_on_live_container" to "dashboard_live_container",
            "dashboard_on_error_container" to "dashboard_error_container"
        )
        for ((foreground, background) in textPairs) {
            assertContrastAtLeast(colors, foreground, background, 4.5)
        }
        assertContrastAtLeast(colors, "telemetry_accent", "telemetry_track", 3.0)
    }

    @Test
    fun englishAndChineseStringsUseMatchingKeysAndNoDotSeparators() {
        val default = elements(parse("values/strings.xml"), "string")
        val chinese = elements(parse("values-zh-rCN/strings.xml"), "string")
        val translatableKeys = default.filter { it.getAttribute("translatable") != "false" }
            .map { it.getAttribute("name") }.toSet()
        assertEquals(translatableKeys, chinese.map { it.getAttribute("name") }.toSet())
        val forbidden = setOf(0x00B7, 0x0387, 0x2022, 0x2027, 0x2219, 0x22C5, 0x30FB, 0xFF65)
        for (string in default + chinese) {
            assertTrue("Invalid separator in ${string.getAttribute("name")}", string.textContent.none { it.code in forbidden })
        }
    }

    @Test
    fun devicePermissionErrorDefinesLocalizedRecoveryAction() {
        assertString("values/strings.xml", "action_select_device", "Select device")
        assertString("values/strings.xml", "action_grant_permission", "Grant permission")
        assertString("values/strings.xml", "action_open_app_settings", "Open app settings")
        assertString("values/strings.xml", "device_placeholder_permission_denied_title", "Bluetooth permission required")
        assertString("values/strings.xml", "device_placeholder_permission_denied_subtitle", "Allow Bluetooth permission to scan for nearby BMS devices.")

        assertString("values-zh-rCN/strings.xml", "action_select_device", "选择设备")
        assertString("values-zh-rCN/strings.xml", "action_grant_permission", "授予权限")
        assertString("values-zh-rCN/strings.xml", "action_open_app_settings", "打开应用设置")
        assertString("values-zh-rCN/strings.xml", "device_placeholder_permission_denied_title", "需要蓝牙权限")
        assertString("values-zh-rCN/strings.xml", "device_placeholder_permission_denied_subtitle", "授予蓝牙权限后才能扫描附近的 BMS 设备。")
    }

    @Test
    fun definesProjectDimensions() {
        assertDimen("values/dimens.xml", "space_8", "8dp")
        assertDimen("values/dimens.xml", "space_12", "12dp")
        assertDimen("values/dimens.xml", "space_14", "14dp")
        assertDimen("values/dimens.xml", "space_16", "16dp")
        assertDimen("values/dimens.xml", "space_18", "18dp")
        assertDimen("values/dimens.xml", "space_24", "24dp")
        assertDimen("values/dimens.xml", "touch_target_min", "48dp")
        assertDimen("values/dimens.xml", "top_app_bar_height", "56dp")
        assertDimen("values/dimens.xml", "list_top_app_bar_height", "72dp")
        assertDimen("values/dimens.xml", "placeholder_illustration_size", "88dp")
    }

    companion object {
        private fun parse(relativePath: String): Document {
            val file = File("src/main/res", relativePath)
            assertEquals("Resource file must exist", true, file.isFile)
            val factory = DocumentBuilderFactory.newInstance()
            factory.isNamespaceAware = true
            return factory.newDocumentBuilder().parse(file)
        }

        private fun style(document: Document, name: String): Element {
            for (element in elements(document, "style")) {
                if (name == element.getAttribute("name")) {
                    return element
                }
            }
            throw AssertionError("Missing style: $name")
        }

        private fun assertItem(style: Element, name: String, expectedValue: String) {
            for (item in childElements(style, "item")) {
                if (name == item.getAttribute("name")) {
                    assertEquals("Unexpected value for $name", expectedValue, item.textContent.trim())
                    return
                }
            }
            throw AssertionError("Missing item $name in style ${style.getAttribute("name")}")
        }

        private fun assertString(relativePath: String, name: String, expectedValue: String) {
            val document = parse(relativePath)
            for (string in elements(document, "string")) {
                if (name == string.getAttribute("name")) {
                    assertEquals("Unexpected value for string $name", expectedValue, string.textContent.trim())
                    return
                }
            }
            throw AssertionError("Missing string $name in $relativePath")
        }

        private fun assertDimen(relativePath: String, name: String, expectedValue: String) {
            val document = parse(relativePath)
            for (dimen in elements(document, "dimen")) {
                if (name == dimen.getAttribute("name")) {
                    assertEquals("Unexpected value for dimen $name", expectedValue, dimen.textContent.trim())
                    return
                }
            }
            throw AssertionError("Missing dimen $name in $relativePath")
        }

        private fun colorValue(relativePath: String, name: String): String {
            val document = parse(relativePath)
            for (color in elements(document, "color")) {
                if (name == color.getAttribute("name")) {
                    return color.textContent.trim()
                }
            }
            throw AssertionError("Missing color $name in $relativePath")
        }

        private fun assertContrastAtLeast(
            relativePath: String,
            foregroundName: String,
            backgroundName: String,
            minimum: Double
        ) {
            val foreground = colorValue(relativePath, foregroundName)
            val background = colorValue(relativePath, backgroundName)
            val contrast = contrastRatio(foreground, background)
            if (contrast < minimum) {
                fail(
                    "$relativePath contrast $foregroundName/$backgroundName was $contrast, expected at least $minimum"
                )
            }
        }

        private fun contrastRatio(first: String, second: String): Double {
            val firstLuminance = relativeLuminance(first)
            val secondLuminance = relativeLuminance(second)
            val lighter = maxOf(firstLuminance, secondLuminance)
            val darker = minOf(firstLuminance, secondLuminance)
            return (lighter + 0.05) / (darker + 0.05)
        }

        private fun relativeLuminance(color: String): Double {
            val red = Integer.parseInt(color.substring(1, 3), 16)
            val green = Integer.parseInt(color.substring(3, 5), 16)
            val blue = Integer.parseInt(color.substring(5, 7), 16)
            return 0.2126 * linearChannel(red) + 0.7152 * linearChannel(green) + 0.0722 * linearChannel(blue)
        }

        private fun linearChannel(value: Int): Double {
            val channel = value / 255.0
            return if (channel <= 0.04045) channel / 12.92 else Math.pow(
                (channel + 0.055) / 1.055,
                2.4
            )
        }

        private fun elements(document: Document, tagName: String): List<Element> {
            val result = mutableListOf<Element>()
            val nodes = document.getElementsByTagName(tagName)
            for (index in 0 until nodes.length) {
                val node = nodes.item(index)
                if (node is Element) {
                    result.add(node)
                }
            }
            return result
        }

        private fun childElements(parent: Element, tagName: String): List<Element> {
            val result = mutableListOf<Element>()
            val nodes = parent.childNodes
            for (index in 0 until nodes.length) {
                val node = nodes.item(index)
                if (node is Element && tagName == node.nodeName) {
                    result.add(node)
                }
            }
            return result
        }
    }
}
