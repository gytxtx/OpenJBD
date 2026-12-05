package com.gytxtx.openjbd

import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.gytxtx.openjbd.data.BmsUiState
import com.gytxtx.openjbd.data.ConnectionState
import com.gytxtx.openjbd.protocol.JbdCellVoltages
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

internal fun SemanticsNodeInteractionsProvider.onMainTab(label: String) = onNode(
    hasText(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
)

class MainNavigationTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules = withoutBmsAutoConnect(compose)

    @Test
    fun tabsRestoreTheirOwnScrollPositionsAfterSwitchingAndRecreation() {
        val activity = compose.activity
        val repository = activity.repository
        val live = BmsUiState.withConnectionState(
            ConnectionState.READING, true, "JBD", null, null,
            sampleBmsBasicInfo(), JbdCellVoltages(List(32) { 3.3f })
        )
        val lastCell = activity.getString(R.string.cell_label, 32)
        val lastParameter = activity.getString(R.string.param_protection_state)
        val overview = activity.getString(R.string.nav_overview)
        val parameters = activity.getString(R.string.nav_parameters)
        val settings = activity.getString(R.string.nav_settings)
        val about = activity.getString(R.string.setting_about)
        val dashboard = activity.getString(R.string.action_dashboard)
        val disconnect = activity.getString(R.string.action_disconnect)

        try {
            compose.runOnIdle {
                activity.connectionManager.disconnect()
                repository.update(live)
            }
            compose.onNodeWithContentDescription(dashboard).assertIsDisplayed()
            compose.onNodeWithContentDescription(disconnect).assertIsDisplayed()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(lastCell))
            compose.onNodeWithText(lastCell).assertIsDisplayed()

            compose.onMainTab(parameters).performClick().assertIsSelected()
            compose.onNodeWithContentDescription(dashboard).assertDoesNotExist()
            compose.onNodeWithContentDescription(disconnect).assertDoesNotExist()
            compose.onNodeWithTag("parameters_list").performScrollToNode(hasText(lastParameter))
            compose.onNodeWithText(lastParameter).assertIsDisplayed()

            compose.onMainTab(settings).performClick().assertIsSelected()
            compose.onNodeWithText(about).performScrollTo().assertIsDisplayed()
            val settingsScroll = settingsScrollPosition()
            compose.onMainTab(overview).performClick().assertIsSelected()
            compose.onNodeWithText(lastCell).assertIsDisplayed()
            compose.onMainTab(parameters).performClick().assertIsSelected()
            compose.onNodeWithText(lastParameter).assertIsDisplayed()
            compose.onMainTab(parameters).performClick().assertIsSelected()
            compose.onNodeWithText(lastParameter).assertIsDisplayed()

            val before = parameterScrollPosition()
            compose.activityRule.scenario.recreate()
            compose.onMainTab(parameters).assertIsSelected()
            assertEquals("Parameters still have fixture after recreation", live.basicInfo, repository.getSnapshot().basicInfo)
            assertEquals("Parameter scroll position after recreation", before, parameterScrollPosition(), 0f)
            compose.onNodeWithText(lastParameter).assertIsDisplayed()
            compose.onMainTab(overview).performClick().assertIsSelected()
            compose.onNodeWithText(lastCell).assertIsDisplayed()
            compose.onMainTab(settings).performClick().assertIsSelected()
            assertEquals(settingsScroll, settingsScrollPosition(), 0f)
            compose.onNodeWithText(about).assertIsDisplayed()
        } finally {
            compose.runOnIdle { repository.update(BmsUiState.disconnected(null, null, null)) }
        }
    }

    @Test
    fun backFromMainTabLeavesActivityWithoutVisitingAnotherTab() {
        val activity = compose.activity
        compose.onMainTab(activity.getString(R.string.nav_parameters)).performClick().assertIsSelected()
        compose.onMainTab(activity.getString(R.string.nav_settings)).performClick().assertIsSelected()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(5_000) {
            var resumed = true
            instrumentation.runOnMainSync {
                resumed = ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity) == Stage.RESUMED
            }
            !resumed
        }
    }

    private fun settingsScrollPosition(): Float = compose.onNode(hasScrollAction()).fetchSemanticsNode()
        .config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun parameterScrollPosition(): Float = compose.onNodeWithTag("parameters_list").fetchSemanticsNode()
        .config[SemanticsProperties.VerticalScrollAxisRange].value()
}
