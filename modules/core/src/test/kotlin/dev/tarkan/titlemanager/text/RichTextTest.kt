package dev.tarkan.titlemanager.text

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RichTextTest {
    @Test
    fun fontKeysCanUsePackPathsButMustIdentifyANamespaceAndPath() {
        val key = "my-server.ui:headings/welcome_1"
        assertEquals(key, RichStyle(font = key).font)
        for (invalid in listOf("heading", ":heading", "hud:", "HUD:heading", "hud:bad key", "hud:x:y")) {
            val failure = assertFailsWith<IllegalArgumentException> { RichStyle(font = invalid) }
            assertContains(failure.message.orEmpty(), invalid)
            assertContains(failure.message.orEmpty(), "namespace:path")
        }
    }
}
