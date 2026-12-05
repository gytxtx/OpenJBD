package com.gytxtx.openjbd

import android.content.Intent
import android.content.IntentFilter
import android.os.PatternMatcher
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AboutActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Test
    fun aboutShowsInstalledVersionAndOpensExactProjectLink() {
        val main = compose.activity
        val version = checkNotNull(main.packageManager.getPackageInfo(main.packageName, 0).versionName)
        val settings = main.getString(R.string.nav_settings)
        openAbout(main)

        compose.onNode(hasText(main.getString(R.string.about_item_app_version)) and hasText(version))
            .performScrollTo().assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithContentDescription(main.getString(R.string.action_back)).assertHeightIsAtLeast(48.dp)

        val projectLink = IntentFilter(Intent.ACTION_VIEW).apply {
            addDataScheme("https")
            addDataAuthority("github.com", null)
            addDataPath("/gytxtx/OpenJBD", PatternMatcher.PATTERN_LITERAL)
        }
        val monitor = instrumentation.addMonitor(projectLink, null, true)
        try {
            compose.onNodeWithText(main.getString(R.string.about_item_source_code)).performScrollTo().performClick()
            assertEquals(1, monitor.hits)
        } finally {
            instrumentation.removeMonitor(monitor)
        }

        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        waitForText(settings)
        compose.onMainTab(settings).assertIsSelected()
    }

    @Test
    fun licenseDetailsShowOriginalTextsScrollAndReturnToAbout() {
        val main = compose.activity
        val back = main.getString(R.string.action_back)
        val ok = main.getString(android.R.string.ok)
        openAbout(main)
        compose.onNodeWithText(main.getString(R.string.about_item_licenses)).performScrollTo().performClick()
        waitForText(main.getString(R.string.licenses_title))

        val list = compose.onNode(hasScrollAction())
        val lastLicense = main.getString(R.string.license_item_fragment)
        list.performScrollToNode(hasText(lastLicense))
        compose.onNodeWithText(lastLicense).assertIsDisplayed()

        val openJbd = main.getString(R.string.license_item_openjbd)
        list.performScrollToNode(hasText(openJbd))
        compose.onNode(hasText(openJbd) and hasText(main.getString(R.string.license_mit))).performClick()
        compose.onNode(hasAnyAncestor(isDialog()) and hasText("Permission is hereby granted", substring = true))
            .assertIsDisplayed()
        compose.onNodeWithText(ok).assertIsDisplayed().performClick()
        compose.onNode(isDialog()).assertDoesNotExist()

        val composeLicense = main.getString(R.string.license_item_compose)
        list.performScrollToNode(hasText(composeLicense))
        compose.onNode(hasText(composeLicense) and hasText(main.getString(R.string.license_apache_2))).performClick()
        compose.onNode(hasAnyAncestor(isDialog()) and hasText("Version 2.0, January 2004", substring = true))
            .assertIsDisplayed()
        val licenseBody = compose.onNode(hasAnyAncestor(isDialog()) and hasScrollAction())
        licenseBody.performTouchInput { swipeUp() }
        val scroll = licenseBody.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue(scroll.value() > 0f)
        compose.onNodeWithText(ok).assertIsDisplayed()

        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithText(main.getString(R.string.licenses_title)).assertIsDisplayed()
        compose.onNodeWithContentDescription(back).performClick()
        waitForText(main.getString(R.string.about_description))
        compose.onNodeWithContentDescription(back).performClick()
        val settings = main.getString(R.string.nav_settings)
        waitForText(settings)
        compose.onMainTab(settings).assertIsSelected()
    }

    private fun openAbout(main: MainActivity) {
        compose.onMainTab(main.getString(R.string.nav_settings)).performClick()
        compose.onNodeWithText(main.getString(R.string.setting_about)).performScrollTo().performClick()
        val description = main.getString(R.string.about_description)
        waitForText(description)
        compose.onNodeWithText(description).assertIsDisplayed()
    }

    private fun waitForText(text: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }
}
