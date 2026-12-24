package com.droid.dolphy.hid

import kotlinx.coroutines.delay

sealed interface DuckyCommand {
    data class Delay(val ms: Long) : DuckyCommand
    data class TypeText(val text: String, val submit: Boolean) : DuckyCommand
    data class Press(val modifiers: List<String>, val key: String?) : DuckyCommand
}

object DuckyUtils {
    fun parse(raw: String): List<DuckyCommand> {
        var defaultDelay = 0L
        val result = mutableListOf<DuckyCommand>()

        raw.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("REM", true) || line.startsWith("//")) return@forEach

            val upper = line.uppercase()
            when {
                upper.startsWith("DEFAULT_DELAY ") || upper.startsWith("DEFAULTDELAY ") -> {
                    defaultDelay = line.substringAfter(' ').trim().toLongOrNull() ?: 0L
                }
                upper.startsWith("DELAY ") -> {
                    result += DuckyCommand.Delay(line.substringAfter(' ').trim().toLongOrNull() ?: 0L)
                }
                upper.startsWith("STRINGLN ") -> {
                    result += DuckyCommand.TypeText(line.substringAfter(' '), submit = true)
                    if (defaultDelay > 0) result += DuckyCommand.Delay(defaultDelay)
                }
                upper.startsWith("STRING ") -> {
                    result += DuckyCommand.TypeText(line.substringAfter(' '), submit = false)
                    if (defaultDelay > 0) result += DuckyCommand.Delay(defaultDelay)
                }
                else -> {
                    val tokens = line.split(Regex("\\s+")).flatMap { token ->
                        token.split("+").flatMap { it.split("-") }.filter { it.isNotBlank() }
                    }
                    val mods = mutableListOf<String>()
                    var key: String? = null
                    tokens.forEach { token ->
                        val mapped = mapToken(token)
                        when {
                            mapped.startsWith("MOD_") -> mods += mapped
                            mapped.isNotBlank() -> key = mapped
                        }
                    }
                    if (mods.isNotEmpty() || key != null) {
                        result += DuckyCommand.Press(modifiers = mods, key = key)
                        if (defaultDelay > 0) result += DuckyCommand.Delay(defaultDelay)
                    }
                }
            }
        }
        return result
    }

    private fun mapToken(token: String): String {
        return when (token.uppercase()) {
            "CTRL", "CONTROL" -> "MOD_LCTRL"
            "SHIFT" -> "MOD_LSHIFT"
            "ALT" -> "MOD_LALT"
            "GUI", "WINDOWS", "WIN", "COMMAND" -> "MOD_LMETA"
            "ALTGR" -> "MOD_RALT"
            "MENU", "APP", "APPLICATION" -> "APPLICATION"
            "SPACE" -> "SPACE"
            "ENTER", "RETURN" -> "ENTER"
            "TAB" -> "TAB"
            "ESC", "ESCAPE" -> "ESC"
            "UPARROW", "UP" -> "UP"
            "DOWNARROW", "DOWN" -> "DOWN"
            "LEFTARROW", "LEFT" -> "LEFT"
            "RIGHTARROW", "RIGHT" -> "RIGHT"
            "DELETE", "DEL" -> "DELETE"
            "HOME" -> "HOME"
            "END" -> "END"
            "PAGEUP" -> "PAGEUP"
            "PAGEDOWN" -> "PAGEDOWN"
            "CAPSLOCK" -> "CAPSLOCK"
            "BACKSPACE" -> "BACKSPACE"
            else -> {
                val up = token.uppercase()
                when {
                    up.length == 1 && up[0].isLetterOrDigit() -> up
                    up in keyCodes.keys -> up
                    else -> ""
                }
            }
        }
    }

    suspend fun execute(
        connection: HidController,
        commands: List<DuckyCommand>,
        layout: HidKeyboardLayout = HidKeyboardLayout.QWERTY,
        onProgress: (Float) -> Unit = {},
    ) {
        val total = commands.size.toFloat()
        try {
            commands.forEachIndexed { index, command ->
                try {
                    when (command) {
                        is DuckyCommand.Delay -> delay(command.ms)
                        is DuckyCommand.TypeText -> {
                            typeText(connection, command.text, layout)
                            if (command.submit) tapKey(connection, "ENTER")
                        }
                        is DuckyCommand.Press -> {
                            if (command.key != null) {
                                tapModifiersAndKey(connection, command.modifiers, command.key)
                            } else if (command.modifiers.isNotEmpty()) {

                                command.modifiers.forEach { connection.modifierDown(it) }
                                delay(20)
                                command.modifiers.forEach { connection.modifierUp(it) }
                            }
                        }
                    }
                } catch (e: SecurityException) {

                }
                onProgress((index + 1f) / total)
            }
        } finally {
            try {
                connection.releaseAllKeyboard()
            } catch (e: SecurityException) { }
        }
    }

    /**
     * Types [text] on a host using [layout]: each character is sent as the
     * physical key (plus modifiers) that produces it on that layout.
     * Characters the layout cannot type are skipped, as before.
     */
    suspend fun typeText(
        connection: HidController,
        text: String,
        layout: HidKeyboardLayout = HidKeyboardLayout.QWERTY,
    ) {
        text.forEach { ch ->
            try {
                val stroke = layout.strokeFor(ch)
                if (stroke != null) {
                    if (stroke.modifiers.isEmpty()) {
                        tapKey(connection, stroke.key)
                    } else {
                        tapModifiersAndKey(connection, stroke.modifiers, stroke.key)
                    }
                    if (stroke.deadKey) {
                        // Dead accent key: a following space emits the accent on its own.
                        tapKey(connection, "SPACE")
                    }
                }
            } catch (e: SecurityException) {

            }
            delay(10)
        }
    }

    suspend fun tapKey(connection: HidController, key: String) {
        if (!keyCodes.containsKey(key)) return
        try {
            connection.keyDown(key)
            delay(15)
            connection.keyUp(key)
            delay(15)
        } catch (e: SecurityException) { }
    }

    suspend fun tapModifiersAndKey(connection: HidController, modifiers: List<String>, key: String) {
        try {
            modifiers.forEach { if (keyCodes.containsKey(it)) connection.modifierDown(it) }
            tapKey(connection, key)
            modifiers.reversed().forEach { if (keyCodes.containsKey(it)) connection.modifierUp(it) }
        } catch (e: SecurityException) { }
    }

    suspend fun type(
        connection: HidController,
        text: String,
        layout: HidKeyboardLayout = HidKeyboardLayout.QWERTY,
    ) {
        typeText(connection, text, layout)
    }

}

