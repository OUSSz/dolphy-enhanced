package com.droid.dolphy.plugin.ai

import com.droid.dolphy.plugin.ai.PluginValidator.IssueCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for [PluginValidator] — the gate between "the model wrote it" and
 * "Install is offered". Every check is exercised with a small source that
 * isolates exactly one failure, plus the real bundled example, which must
 * validate clean (it is the format the generator is told to imitate).
 */
class PluginValidatorTest {

    private fun validPlugin(
        id: String = "test_notes",
        permissions: String = "[]",
        extra: String = "",
    ): String = """
        __id__ = "$id"
        __name__ = "Test Notes"
        __version__ = "1.0.0"
        __author__ = "generated"
        __description__ = "Quick notes"
        __icon__ = "rounded:note"
        __permissions__ = $permissions

        class TestNotes(BasePlugin):
            def on_plugin_load(self):
                self.add_module(title="Notes", description="Quick notes", icon="note", screen="main", section="PLUGINS")

            def screen_main(self, ui, api, state):
                return ui.column([
                    ui.text("Hello"),
                    ui.button("Add", self.add_note),
                ])

            def add_note(self):
                self.refresh()
        $extra
    """.trimIndent()

    private fun codes(result: PluginValidator.ValidationResult) =
        result.errors.map { it.code } to result.warnings.map { it.code }

    @Test
    fun `valid plugin passes with no issues`() {
        val result = PluginValidator.validate(validPlugin(permissions = "[\"wifi\", \"bluetooth\"]"))

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
        assertTrue(result.warnings.isEmpty())
        assertEquals(listOf("wifi", "bluetooth"), result.permissions)
        assertEquals("test_notes", result.pluginId)
    }

    @Test
    fun `bundled wifi example validates with no errors`() {
        // The bundled example is 198 lines, so it trips the 120-line guidance
        // warning for generated plugins — that guidance targets model output,
        // not hand-written examples. Errors must still be empty.
        val source = javaClass.classLoader
            ?.getResourceAsStream("wifi_scanner_md3e.dolphyplugin")
            ?.bufferedReader()?.readText()
            ?: error("example plugin not on test classpath")
        val result = PluginValidator.validate(source)

        assertTrue("expected no errors, got ${result.errors}", result.isValid)
        assertEquals(listOf(IssueCode.TOO_LONG), result.warnings.map { it.code })
        assertEquals(listOf("wifi"), result.permissions)
        assertEquals("wifi_scanner_md3e", result.pluginId)
    }

    @Test
    fun `missing id is an error`() {
        val source = validPlugin().replace("__id__ = \"test_notes\"\n", "")
        val (errors, _) = codes(PluginValidator.validate(source))

        assertEquals(listOf(IssueCode.MISSING_ID), errors)
    }

    @Test
    fun `invalid id is an error`() {
        val result = PluginValidator.validate(validPlugin(id = "Test-Notes"))
        val (errors, _) = codes(result)

        assertEquals(listOf(IssueCode.INVALID_ID), errors)
        assertEquals("Test-Notes", result.errors.single().detail)
    }

    @Test
    fun `missing name version description and icon are errors`() {
        val source = validPlugin()
            .replace("__name__ = \"Test Notes\"\n", "")
            .replace("__version__ = \"1.0.0\"\n", "")
            .replace("__description__ = \"Quick notes\"\n", "")
            .replace("__icon__ = \"rounded:note\"\n", "")
        val (errors, _) = codes(PluginValidator.validate(source))

        assertEquals(
            listOf(
                IssueCode.MISSING_NAME,
                IssueCode.MISSING_VERSION,
                IssueCode.MISSING_DESCRIPTION,
                IssueCode.MISSING_ICON,
            ),
            errors,
        )
    }

    @Test
    fun `non semver version is only a warning`() {
        val source = validPlugin().replace("\"1.0.0\"", "\"1.0-beta\"")
        val result = PluginValidator.validate(source)

        assertTrue(result.isValid)
        assertEquals(listOf(IssueCode.INVALID_VERSION), result.warnings.map { it.code })
    }

    @Test
    fun `no BasePlugin class is an error`() {
        val source = validPlugin().replace("class TestNotes(BasePlugin):", "class TestNotes:")
        val (errors, _) = codes(PluginValidator.validate(source))

        assertEquals(listOf(IssueCode.NO_PLUGIN_CLASS), errors)
    }

    @Test
    fun `two BasePlugin classes are a warning`() {
        val source = validPlugin(extra = "\nclass SecondOne(BasePlugin):\n    pass\n")
        val result = PluginValidator.validate(source)

        assertTrue(result.isValid)
        assertEquals(listOf(IssueCode.MULTIPLE_PLUGIN_CLASSES), result.warnings.map { it.code })
    }

    @Test
    fun `no screen is an error`() {
        val source = validPlugin()
            .replace("self.add_module(title=\"Notes\", description=\"Quick notes\", icon=\"note\", screen=\"main\", section=\"PLUGINS\")", "pass")
            .replace("    def screen_main(self, ui, api, state):\n        return ui.column([\n            ui.text(\"Hello\"),\n            ui.button(\"Add\", self.add_note),\n        ])\n", "")
        val (errors, _) = codes(PluginValidator.validate(source))

        assertEquals(listOf(IssueCode.NO_SCREEN), errors)
    }

    @Test
    fun `unknown permission is an error naming the group`() {
        val result = PluginValidator.validate(validPlugin(permissions = "[\"wifi\", \"teleport\"]"))
        val (errors, _) = codes(result)

        assertEquals(listOf(IssueCode.UNKNOWN_PERMISSION), errors)
        assertEquals("teleport", result.errors.single().detail)
        assertFalse(result.isValid)
    }

    @Test
    fun `banned constructs are errors`() {
        val banned = listOf(
            "import subprocess" to "subprocess",
            "eval(\"1+1\")" to "eval(",
            "exec(code)" to "exec(",
            "os.system(\"ls\")" to "os.system",
            "__import__(\"os\")" to "__import__",
        )
        for ((snippet, construct) in banned) {
            val result = PluginValidator.validate(validPlugin(extra = "\n$snippet\n"))
            assertTrue("expected BANNED_CONSTRUCT for $snippet, got ${result.errors}", result.errors.any {
                it.code == IssueCode.BANNED_CONSTRUCT && it.detail == construct
            })
            assertFalse(result.isValid)
        }
    }

    @Test
    fun `banned word inside a string does not trip the check`() {
        val source = validPlugin(extra = "\n    # a note about subprocess for the reader\n    label = \"never call eval( here\"\n")
        val result = PluginValidator.validate(source)

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun `network import is a warning not an error`() {
        val result = PluginValidator.validate(validPlugin(extra = "\nimport socket\n"))

        assertTrue(result.isValid)
        assertEquals(listOf(IssueCode.NETWORK_IMPORT), result.warnings.map { it.code })
        assertEquals("import socket", result.warnings.single().detail)
    }

    @Test
    fun `open call is a warning`() {
        val result = PluginValidator.validate(validPlugin(extra = "\n    data = open(\"notes.txt\").read()\n"))

        assertTrue(result.isValid)
        assertEquals(listOf(IssueCode.FILE_ACCESS), result.warnings.map { it.code })
    }

    @Test
    fun `over 120 lines is a warning naming the count`() {
        val padding = (1..115).joinToString("\n") { "    # filler line $it" }
        val source = validPlugin(extra = "\n$padding\n")
        val result = PluginValidator.validate(source)

        assertTrue(result.isValid)
        assertTrue(source.lines().size > PluginValidator.MAX_LINES)
        assertEquals(listOf(IssueCode.TOO_LONG), result.warnings.map { it.code })
        assertEquals(source.lines().size.toString(), result.warnings.single().detail)
    }

    @Test
    fun `unclosed bracket is an error`() {
        val source = validPlugin().replace(
            "ui.button(\"Add\", self.add_note),\n        ])",
            "ui.button(\"Add\", self.add_note),\n",
        )
        val result = PluginValidator.validate(source)

        assertFalse(result.isValid)
        assertEquals(listOf(IssueCode.UNBALANCED_BRACKETS), result.errors.map { it.code })
    }

    @Test
    fun `bracket inside a string does not count`() {
        val source = validPlugin(extra = "\n    label = \"a smile ( and a bracket ]\"\n")
        val result = PluginValidator.validate(source)

        assertTrue(result.errors.none { it.code == IssueCode.UNBALANCED_BRACKETS })
    }
}
