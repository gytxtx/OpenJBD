package com.gytxtx.openjbd

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runners.model.Statement

internal fun withoutBmsAutoConnect(activityRule: TestRule): TestRule =
    RuleChain.outerRule(TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                val prefs = AppSettings.prefs(context)
                val key = AppSettings.PREF_AUTO_CONNECT
                val saved = prefs.all[key]
                check(prefs.edit().putBoolean(key, false).commit())
                try {
                    base.evaluate()
                } finally {
                    val editor = prefs.edit()
                    when (saved) {
                        is Boolean -> editor.putBoolean(key, saved)
                        is String -> editor.putString(key, saved)
                        else -> editor.remove(key)
                    }
                    check(editor.commit())
                }
            }
        }
    }).around(activityRule)
