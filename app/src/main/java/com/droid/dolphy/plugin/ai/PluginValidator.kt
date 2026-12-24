package com.droid.dolphy.plugin.ai

/**
 * Structural validation for generated `.dolphyplugin` sources.
 *
 * A generated plugin is executable Python that runs with the permissions it
 * declares, so "the model wrote it" is not a reason to install it. This
 * validator checks the output against the exact contract the generator is
 * given in [AiModuleProvider]'s system prompt, *before* the Install button
 * is offered:
 *
 * - required header metadata (`__id__`, `__name__`, `__version__`,
 *   `__description__`, `__icon__`) is present and well-formed;
 * - exactly one class extends `BasePlugin` and it registers at least one
 *   screen (a `screen_*` method or an `add_module` call);
 * - every declared permission group is one the generator is allowed to use;
 * - no dangerous execution constructs (`subprocess`, `eval`, `exec`,
 *   `__import__`, `os.system` …) and no raw network/file access, which the
 *   plugin `api` bridge exists for.
 *
 * Errors block installation; warnings are shown in the review card but do
 * not block it — the human review step stays the final judge.
 *
 * This is structural, not a full Python parse: there is no Python parser on
 * the unit-test classpath, and the runtime (Chaquopy) still refuses to start
 * a syntactically broken plugin at install time. The bracket-balance check
 * catches the most common model failure — truncated output — without
 * pretending to be a compiler.
 */
object PluginValidator {

    /** Permission groups the generator's system prompt allows. */
    val ALLOWED_PERMISSIONS = setOf("wifi", "bluetooth", "nfc", "storage", "network", "dex")

    /** Generated plugins should stay under this many lines (system prompt). */
    const val MAX_LINES = 120

    enum class IssueCode {
        MISSING_ID,
        INVALID_ID,
        MISSING_NAME,
        MISSING_VERSION,
        INVALID_VERSION,
        MISSING_DESCRIPTION,
        MISSING_ICON,
        NO_PLUGIN_CLASS,
        MULTIPLE_PLUGIN_CLASSES,
        NO_SCREEN,
        UNKNOWN_PERMISSION,
        BANNED_CONSTRUCT,
        NETWORK_IMPORT,
        FILE_ACCESS,
        TOO_LONG,
        UNBALANCED_BRACKETS,
    }

    data class Issue(val code: IssueCode, val detail: String? = null)

    data class ValidationResult(
        val errors: List<Issue>,
        val warnings: List<Issue>,
        /** Permission groups the source declares, in order, deduplicated. */
        val permissions: List<String>,
        /** The parsed plugin id, or null when it is missing/invalid. */
        val pluginId: String?,
    ) {
        val isValid: Boolean get() = errors.isEmpty()
    }

    private val ID_PATTERN = Regex("^[a-z][a-z0-9_]{0,63}$")
    private val VERSION_PATTERN = Regex("^\\d+\\.\\d+(\\.\\d+)?$")

    /** Constructs that let generated code escape the plugin sandbox. */
    private val BANNED_CONSTRUCTS = listOf(
        "subprocess",
        "eval(",
        "exec(",
        "__import__",
        "os.system",
        "os.popen",
        "os.remove",
        "os.unlink",
        "shutil.rmtree",
    )

    /** Raw network access: generated plugins must use the `api` bridge. */
    private val NETWORK_IMPORTS = listOf(
        "import socket",
        "from socket",
        "import urllib",
        "from urllib",
        "import requests",
        "import http.client",
        "from http.client",
        "import httpx",
    )

    fun validate(source: String): ValidationResult {
        val errors = mutableListOf<Issue>()
        val warnings = mutableListOf<Issue>()

        // ---- header metadata (same top-level `__x__ = "..."` shape the
        // runtime's parseManifest reads, so the two can never disagree). ----
        fun headerValue(key: String): String? {
            val pattern = Regex("(?m)^\\s*${Regex.escape(key)}\\s*=\\s*([\"'])(.*?)\\1\\s*$")
            return pattern.find(source)?.groupValues?.getOrNull(2)
        }

        val id = headerValue("__id__")
        var pluginId: String? = null
        if (id.isNullOrBlank()) {
            errors += Issue(IssueCode.MISSING_ID)
        } else if (!ID_PATTERN.matches(id)) {
            errors += Issue(IssueCode.INVALID_ID, id)
        } else {
            pluginId = id
        }

        if (headerValue("__name__").isNullOrBlank()) errors += Issue(IssueCode.MISSING_NAME)
        val version = headerValue("__version__")
        if (version.isNullOrBlank()) {
            errors += Issue(IssueCode.MISSING_VERSION)
        } else if (!VERSION_PATTERN.matches(version)) {
            warnings += Issue(IssueCode.INVALID_VERSION, version)
        }
        if (headerValue("__description__").isNullOrBlank()) errors += Issue(IssueCode.MISSING_DESCRIPTION)
        if (headerValue("__icon__").isNullOrBlank()) errors += Issue(IssueCode.MISSING_ICON)

        // ---- structure: one BasePlugin subclass with at least one screen. ----
        val pluginClasses = Regex("(?m)^\\s*class\\s+\\w+\\s*\\(\\s*BasePlugin\\s*\\)").findAll(source).count()
        when {
            pluginClasses == 0 -> errors += Issue(IssueCode.NO_PLUGIN_CLASS)
            pluginClasses > 1 -> warnings += Issue(IssueCode.MULTIPLE_PLUGIN_CLASSES)
        }
        val hasScreen = Regex("(?m)^\\s*def\\s+screen_\\w+\\s*\\(").containsMatchIn(source) ||
            source.contains("add_module(")
        if (!hasScreen) errors += Issue(IssueCode.NO_SCREEN)

        // ---- declared permissions. ----
        val permissions = parsePermissions(source)
        for (permission in permissions) {
            if (permission !in ALLOWED_PERMISSIONS) {
                errors += Issue(IssueCode.UNKNOWN_PERMISSION, permission)
            }
        }

        // ---- dangerous / out-of-contract code. String literals and comments
        // are blanked first so a word inside a message cannot trip a check. ----
        val codeOnly = stripStringsAndComments(source)
        for (construct in BANNED_CONSTRUCTS) {
            if (codeOnly.contains(construct)) {
                errors += Issue(IssueCode.BANNED_CONSTRUCT, construct)
            }
        }
        for (networkImport in NETWORK_IMPORTS) {
            if (Regex("(?m)^\\s*${Regex.escape(networkImport)}\\b").containsMatchIn(codeOnly)) {
                warnings += Issue(IssueCode.NETWORK_IMPORT, networkImport)
            }
        }
        if (Regex("(?m)\\bopen\\s*\\(").containsMatchIn(codeOnly)) {
            warnings += Issue(IssueCode.FILE_ACCESS)
        }

        // ---- size and truncation. ----
        val lineCount = source.lines().size
        if (lineCount > MAX_LINES) warnings += Issue(IssueCode.TOO_LONG, lineCount.toString())
        checkBrackets(source)?.let { errors += Issue(IssueCode.UNBALANCED_BRACKETS, it) }

        return ValidationResult(errors, warnings, permissions, pluginId)
    }

    /** Parses the `__permissions__ = [...]` header, if present. */
    fun parsePermissions(source: String): List<String> {
        val body = Regex("(?ms)^\\s*__permissions__\\s*=\\s*\\[(.*?)]\\s*$")
            .find(source)?.groupValues?.getOrNull(1).orEmpty()
        return Regex("[\"']([^\"']+)[\"']")
            .findAll(body)
            .map { it.groupValues[1].trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()
    }

    /**
     * Returns the source with string literals and `#` comments replaced by
     * spaces (newlines preserved, so line numbers survive). Used so that
     * content checks only see real code.
     */
    internal fun stripStringsAndComments(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        while (i < source.length) {
            val c = source[i]
            when {
                c == '#' -> {
                    // Line comment to end of line.
                    while (i < source.length && source[i] != '\n') {
                        out.append(' ')
                        i++
                    }
                }
                c == '\'' || c == '"' -> {
                    val triple = source.startsWith(c.toString().repeat(3), i)
                    val quote = if (triple) c.toString().repeat(3) else c.toString()
                    out.append(" ".repeat(quote.length))
                    i += quote.length
                    while (i < source.length) {
                        if (triple) {
                            if (source.startsWith(quote, i)) {
                                out.append(" ".repeat(quote.length))
                                i += quote.length
                                break
                            }
                            out.append(if (source[i] == '\n') '\n' else ' ')
                            i++
                        } else {
                            when {
                                source[i] == '\\' && i + 1 < source.length -> {
                                    out.append("  ")
                                    i += 2
                                }
                                source[i] == c -> {
                                    out.append(' ')
                                    i++
                                    break
                                }
                                source[i] == '\n' -> {
                                    out.append('\n')
                                    i++
                                    break
                                }
                                else -> {
                                    out.append(' ')
                                    i++
                                }
                            }
                        }
                    }
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    /**
     * Checks `()`, `[]` and `{}` balance, ignoring strings and comments.
     * Returns a short description of the first problem, or null when balanced.
     */
    internal fun checkBrackets(source: String): String? {
        val stack = ArrayDeque<Char>()
        val pairs = mapOf(')' to '(', ']' to '[', '}' to '{')
        val stripped = stripStringsAndComments(source)
        for ((index, c) in stripped.withIndex()) {
            when (c) {
                '(', '[', '{' -> stack.addLast(c)
                ')', ']', '}' -> {
                    val expected = pairs[c]
                    val open = stack.removeLastOrNull()
                    if (open != expected) {
                        return "unexpected '$c' at line ${stripped.substring(0, index).count { it == '\n' } + 1}"
                    }
                }
            }
        }
        val open = stack.removeLastOrNull()
        if (open != null) return "unclosed '$open'"
        return null
    }
}
