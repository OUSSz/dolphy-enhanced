package com.droid.dolphy

import android.content.ContentResolver
import android.content.Context
import android.content.res.AssetManager
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * Minimal hand-written [Context] for plain JVM unit tests.
 *
 * `android.test.mock.MockContext` does not resolve on the unit-test compile
 * classpath, and there is no Robolectric in this module, so tests that need a
 * Context use this instead. Only the calls the tested code paths reach are
 * overridden:
 *  - [getAssets] throws: the tested stores guard asset reads with
 *    `runCatching`, so a missing asset surfaces as an empty result, never a
 *    crash — exactly the branch the tests assert.
 *  - [getFilesDir] returns a fresh temp dir, so file-backed paths (the
 *    wordlist index) behave as "nothing stored yet" without touching the
 *    working directory.
 *  - [getContentResolver] throws: no tested path needs it; failing loudly
 *    beats silently returning null if one ever does.
 *
 * Every other [Context] method keeps the unit-test default (null / 0 /
 * false via `testOptions.unitTests.isReturnDefaultValues`).
 */
class FakeContext : Context() {

    private val tempDir: File = Files.createTempDirectory("dolphy-test").toFile()

    override fun getAssets(): AssetManager =
        throw IOException("FakeContext has no assets")

    override fun getFilesDir(): File = tempDir

    override fun getContentResolver(): ContentResolver =
        throw UnsupportedOperationException("FakeContext has no ContentResolver")
}
