package com.droid.dolphy

import android.content.Context
import android.util.Log
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Storage for the IR database.
 *
 * The full Flipper IR database is NOT bundled in the APK: it lives in
 * `filesDir/irpack` and is fetched on demand. Only the small curated
 * `assets/tv_best_remotes/` set ships in the APK, as a fallback so TV
 * control works offline out of the box.
 *
 * What is downloaded is described by the manifest in
 * `res/raw/ir_pack_manifest.json` (pack URL, version, expected SHA-256 and
 * size). [install] consults that manifest, downloads the pack, verifies its
 * SHA-256 against the manifest, and only then unpacks it — a corrupt or
 * tampered download is rejected before anything is used.
 *
 * Every read goes through here, so the rest of the IR code never has to know
 * whether a given remote came from the pack or from the APK.
 */
object IrPackStore {

    private const val TAG = "IrPackStore"
    private const val DIR = "irpack"
    private const val MARKER = ".installed"

    /** What a downloadable IR pack is: where it lives, which version, and its checksum. */
    @Serializable
    data class IrPackManifest(
        val version: String,
        @SerialName("pack_url") val packUrl: String,
        val sha256: String,
        @SerialName("size_bytes") val sizeBytes: Long,
    )

    private val manifestJson = Json { ignoreUnknownKeys = true }

    /**
     * Parses and validates a manifest document.
     * Throws [SerializationException] on malformed JSON or a missing field, and
     * [IllegalArgumentException] on a non-HTTPS URL or a SHA-256 that is not
     * 64 lowercase hex digits.
     */
    internal fun parseManifest(json: String): IrPackManifest {
        val manifest = manifestJson.decodeFromString<IrPackManifest>(json)
        val sha256 = manifest.sha256.trim().lowercase()
        require(manifest.version.isNotBlank()) { "IR pack manifest has no version" }
        require(manifest.packUrl.startsWith("https://")) {
            "IR pack manifest pack_url must be HTTPS: ${manifest.packUrl}"
        }
        require(sha256.matches(Regex("[0-9a-f]{64}"))) {
            "IR pack manifest sha256 must be 64 hex digits"
        }
        require(manifest.sizeBytes >= 0) { "IR pack manifest has no size_bytes" }
        return manifest.copy(version = manifest.version.trim(), sha256 = sha256)
    }

    /** Loads the manifest bundled with the app. */
    fun loadManifest(context: Context): IrPackManifest {
        val json = context.resources.openRawResource(R.raw.ir_pack_manifest)
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parseManifest(json)
    }

    /** Lowercase hex SHA-256 of a file's contents. */
    internal fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Throws [IOException] when [file]'s SHA-256 does not match [expected].
     * Callers must not use the file after this throws.
     */
    internal fun verifySha256(file: File, expected: String) {
        val actual = sha256(file)
        if (!actual.equals(expected, ignoreCase = true)) {
            throw IOException(
                "IR pack failed its integrity check (SHA-256 mismatch). " +
                    "The download may be corrupt or tampered with — please try again."
            )
        }
    }

    fun root(context: Context): File = File(context.filesDir, DIR)

    fun isInstalled(context: Context): Boolean = File(root(context), MARKER).isFile

    /** Size of the installed pack in bytes, 0 when absent. */
    fun installedSize(context: Context): Long {
        val dir = root(context)
        if (!dir.isDirectory) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun open(context: Context, path: String): InputStream? {
        val file = File(root(context), path)
        if (file.isFile) {
            return try {
                file.inputStream()
            } catch (e: Exception) {
                Log.w(TAG, "pack open failed for $path: ${e.message}")
                null
            }
        }
        return try {
            context.assets.open(path)
        } catch (e: Exception) {
            null
        }
    }

    fun exists(context: Context, path: String): Boolean {
        if (File(root(context), path).isFile) return true
        return try {
            context.assets.open(path).close()
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Directory listing, pack first then APK assets, de-duplicated. */
    fun list(context: Context, dir: String): List<String> {
        val out = LinkedHashSet<String>()
        val target = if (dir.isBlank()) root(context) else File(root(context), dir)
        try {
            target.listFiles()?.forEach { out.add(it.name) }
        } catch (_: Exception) {
        }
        try {
            context.assets.list(dir)?.forEach { out.add(it) }
        } catch (_: Exception) {
        }
        return out.toList()
    }

    /**
     * Downloads and unpacks the database. Returns the number of files written.
     * Throws on network or archive errors so the caller can show a message.
     *
     * The pack is described by the bundled manifest ([loadManifest]): its URL,
     * version and expected SHA-256. The download is verified against the
     * manifest before it is unpacked, so a corrupt or tampered pack is
     * rejected and never used.
     *
     * The archive is unpacked into a staging directory and swapped in only when
     * it is complete and non-empty, so a failed download cannot leave a broken
     * or half-installed pack behind.
     */
    fun install(context: Context, onProgress: (Int) -> Unit = {}): Int {
        val manifest = loadManifest(context)
        val tmp = File(context.cacheDir, "ir-pack.zip")
        val staging = File(context.filesDir, "$DIR.staging")
        val backup = File(context.filesDir, "$DIR.old")
        try {
            download(manifest.packUrl, tmp, onProgress)
            if (manifest.sizeBytes > 0 && tmp.length() != manifest.sizeBytes) {
                throw IOException(
                    "IR pack size mismatch: got ${tmp.length()} bytes, " +
                        "manifest expects ${manifest.sizeBytes}"
                )
            }
            verifySha256(tmp, manifest.sha256)
            if (staging.exists()) staging.deleteRecursively()
            val written = unzip(tmp, staging)
            if (written <= 0) {
                staging.deleteRecursively()
                throw IOException("IR pack archive contained no files")
            }
            val target = root(context)
            if (backup.exists()) backup.deleteRecursively()
            if (target.exists() && !target.renameTo(backup)) {
                staging.deleteRecursively()
                throw IOException("Could not replace the installed IR pack")
            }
            if (!staging.renameTo(target)) {
                if (backup.exists()) backup.renameTo(target)
                staging.deleteRecursively()
                throw IOException("Could not install the IR pack")
            }
            backup.deleteRecursively()
            File(target, MARKER).writeText(manifest.version)
            Log.i(TAG, "IR pack installed: $written files (pack ${manifest.version})")
            return written
        } catch (e: Exception) {
            staging.deleteRecursively()
            throw e
        } finally {
            tmp.delete()
        }
    }

    fun uninstall(context: Context) {
        root(context).deleteRecursively()
    }

    private fun download(url: String, target: File, onProgress: (Int) -> Unit) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Dolphy-Enhanced")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code")
            val total = connection.contentLengthLong
            var copied = 0L
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (total > 0) onProgress(((copied * 100) / total).toInt())
                    }
                }
            }
            if (total > 0 && copied != total) {
                throw IOException("Incomplete download: $copied of $total bytes")
            }
        } finally {
            connection.disconnect()
        }
    }

    internal fun unzip(zip: File, destination: File): Int {
        var count = 0
        val rootPath = destination.canonicalPath + File.separator
        ZipInputStream(zip.inputStream().buffered()).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                // Reject absolute paths and ".." traversal before writing anything.
                val outFile = File(destination, entry.name)
                if (!outFile.canonicalPath.startsWith(rootPath)) {
                    Log.w(TAG, "skipping suspicious entry ${entry.name}")
                    input.closeEntry()
                    continue
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
                    count++
                }
                input.closeEntry()
            }
        }
        return count
    }
}
