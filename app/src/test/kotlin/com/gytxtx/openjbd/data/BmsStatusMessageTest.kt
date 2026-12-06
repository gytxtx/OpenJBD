package com.gytxtx.openjbd.data

import com.gytxtx.openjbd.R
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class BmsStatusMessageTest {
    @Test
    fun reconnectMessageRendersItsReasonAndDelayInTheCurrentLanguage() {
        val message = BmsStatusMessage(
            R.string.status_reconnecting,
            listOf(BmsStatusMessage(R.string.status_connection_failed, listOf(133)), 10L)
        )

        fun render(reason: String, retry: String): String = message.render { id, args ->
            String.format(Locale.ROOT, if (id == R.string.status_connection_failed) reason else retry, *args)
        }

        assertEquals("Failed (133). Retrying in 10 s.", render("Failed (%d).", "%s Retrying in %d s."))
        assertEquals(
            "连接失败 (133)。 10 秒后重连。",
            render("连接失败 (%d)。", "%s %d 秒后重连。")
        )
    }
}
