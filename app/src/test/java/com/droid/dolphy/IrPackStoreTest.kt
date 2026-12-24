package com.droid.dolphy

import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class IrPackStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun zipOf(entries: Map<String, String>): File {
        val zip = File(temp.root, "pack-${System.nanoTime()}.zip")
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            for ((name, content) in entries) {
                out.putNextEntry(ZipEntry(name))
                out.write(content.toByteArray())
                out.closeEntry()
            }
        }
        return zip
    }

    @Test
    fun `unzips a valid pack and counts files`() {
        val zip = zipOf(
            mapOf(
                "Flipper-IRDB-main/TV/LG/model.ir" to "name: Power\n",
                "Flipper-IRDB-main/AC/Daikin/model.ir" to "name: On\n",
            )
        )
        val dest = File(temp.root, "out")
        val count = IrPackStore.unzip(zip, dest)

        assertEquals(2, count)
        assertEquals("name: Power\n", File(dest, "Flipper-IRDB-main/TV/LG/model.ir").readText())
        assertEquals("name: On\n", File(dest, "Flipper-IRDB-main/AC/Daikin/model.ir").readText())
    }

    @Test
    fun `zip-slip entries are skipped`() {
        val zip = zipOf(
            mapOf(
                "Flipper-IRDB-main/TV/LG/model.ir" to "name: Power\n",
                "../escaped.txt" to "nope",
                "../../escaped2.txt" to "nope",
            )
        )
        val dest = File(temp.root, "safe/out")
        val count = IrPackStore.unzip(zip, dest)

        assertEquals(1, count)
        assertTrue(File(dest, "Flipper-IRDB-main/TV/LG/model.ir").isFile)
        assertFalse(File(temp.root, "escaped.txt").exists())
        assertFalse(File(temp.root, "safe/escaped.txt").exists())
        assertFalse(File(temp.root.parentFile, "escaped2.txt").exists())
    }

    @Test
    fun `an empty archive writes zero files`() {
        val zip = File(temp.root, "empty.zip")
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            out.putNextEntry(ZipEntry("Flipper-IRDB-main/TV/empty/"))
            out.closeEntry()
        }
        val dest = File(temp.root, "empty-out")
        assertEquals(0, IrPackStore.unzip(zip, dest))
    }

    private fun validManifestJson(
        version: String = "v1",
        packUrl: String = "https://example.com/ir-pack.zip",
        sha256: String = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
        sizeBytes: Long = 3,
    ): String = """{"version": "$version", "pack_url": "$packUrl", "sha256": "$sha256", "size_bytes": $sizeBytes}"""

    @Test
    fun `parses a valid manifest`() {
        val manifest = IrPackStore.parseManifest(validManifestJson())

        assertEquals("v1", manifest.version)
        assertEquals("https://example.com/ir-pack.zip", manifest.packUrl)
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            manifest.sha256,
        )
        assertEquals(3L, manifest.sizeBytes)
    }

    @Test
    fun `manifest without a checksum is rejected`() {
        assertThrows(SerializationException::class.java) {
            IrPackStore.parseManifest(
                """{"version": "v1", "pack_url": "https://example.com/ir-pack.zip", "size_bytes": 3}"""
            )
        }
    }

    @Test
    fun `manifest with a short checksum is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            IrPackStore.parseManifest(validManifestJson(sha256 = "abc123"))
        }
    }

    @Test
    fun `manifest with a non-https url is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            IrPackStore.parseManifest(validManifestJson(packUrl = "http://example.com/ir-pack.zip"))
        }
    }

    @Test
    fun `manifest without a version is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            IrPackStore.parseManifest(validManifestJson(version = ""))
        }
    }

    @Test
    fun `sha256 matches the known digest`() {
        val file = File(temp.root, "abc.txt").apply { writeText("abc") }

        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            IrPackStore.sha256(file),
        )
    }

    @Test
    fun `verifySha256 accepts a matching file`() {
        val file = File(temp.root, "pack.zip").apply { writeText("abc") }

        IrPackStore.verifySha256(
            file,
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
        )
    }

    @Test
    fun `verifySha256 rejects a tampered file`() {
        val file = File(temp.root, "tampered.zip").apply { writeText("abc") }

        assertThrows(IOException::class.java) {
            IrPackStore.verifySha256(
                file,
                "0000000000000000000000000000000000000000000000000000000000000000",
            )
        }
    }
}
