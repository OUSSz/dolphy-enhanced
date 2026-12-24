package com.droid.dolphy.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Verifies the bundled wordlist packs declared in
 * `app/src/main/assets/wordlists/manifest.json`: every pack file exists, has
 * no duplicate or unusable lines, and holds real content for its language.
 *
 * The store itself cannot be tested against real assets on the JVM
 * ([FakeContext] has no assets), so this test reads the asset files straight
 * from the repository. Gradle runs unit tests with the module directory as
 * the working directory, so `src/main/assets/...` resolves; if the layout
 * ever changes, the test assumes the manifest away instead of failing on a
 * path that moved.
 */
class WordlistPacksTest {

    @Serializable
    private data class Manifest(val version: Int = 2, val packs: List<PackRef> = emptyList())

    @Serializable
    private data class PackRef(
        val id: String,
        val file: String,
        val titleKey: String = "",
        val minLength: Int = 8,
    )

    private val json = Json { ignoreUnknownKeys = true }

    private fun manifestFile(): File {
        val candidates = listOf(
            File("src/main/assets/wordlists/manifest.json"),
            File("app/src/main/assets/wordlists/manifest.json"),
        )
        val found = candidates.firstOrNull { it.exists() }
        assumeTrue("wordlists manifest not found from the test working directory", found != null)
        return found!!
    }

    private fun manifest(): Pair<File, Manifest> {
        val file = manifestFile()
        val parsed = json.decodeFromString<Manifest>(file.readText(Charsets.UTF_8))
        return file.parentFile!! to parsed
    }

    @Test
    fun `the manifest declares eight packs with unique ids and title keys`() {
        val (_, manifest) = manifest()
        assertEquals(2, manifest.version)
        assertEquals(
            listOf(
                "common", "router_defaults",
                "common_ar", "common_es", "common_fr", "common_ja", "common_ru", "common_zh",
            ),
            manifest.packs.map { it.id },
        )
        assertEquals(manifest.packs.size, manifest.packs.map { it.id }.toSet().size)
        assertTrue(manifest.packs.all { it.titleKey.isNotBlank() && it.minLength == 8 })
    }

    @Test
    fun `every pack file exists and holds unique usable lines`() {
        val (dir, manifest) = manifest()
        for (pack in manifest.packs) {
            val file = File(dir, pack.file)
            assertTrue("missing pack file: ${pack.file}", file.exists())
            val lines = file.readLines(Charsets.UTF_8)
            assertTrue("${pack.id} is nearly empty", lines.size >= 50)
            val normalised = lines.mapNotNull { WordlistStore.normalise(it) }
            assertEquals("${pack.id} has blank or unusable lines", lines.size, normalised.size)
            assertEquals("${pack.id} has duplicate lines", normalised.size, normalised.toSet().size)
            assertTrue(
                "${pack.id} has too few usable (>= 8 char) entries",
                normalised.count { it.length >= 8 } >= 50,
            )
        }
    }

    @Test
    fun `language packs hold words in their own script`() {
        val (dir, manifest) = manifest()
        val byId = manifest.packs.associateBy { it.id }
        fun lines(id: String) = File(dir, byId.getValue(id).file).readLines(Charsets.UTF_8)
        assertTrue(lines("common_ru").any { line -> line.any { it in '\u0400'..'\u04FF' } })
        assertTrue(lines("common_ar").any { line -> line.any { it in '\u0600'..'\u06FF' } })
        assertTrue(lines("common_fr").any { it.contains("azerty") })
        assertTrue(lines("common_es").any { it.contains("contraseña") })
        assertTrue(lines("common_zh").any { it.contains("woaini") })
        assertTrue(lines("common_ja").any { it.contains("sakura") })
    }
}
