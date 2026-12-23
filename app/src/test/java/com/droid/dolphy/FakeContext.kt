package com.droid.dolphy

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.res.AssetManager
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * Minimal hand-written [Context] for plain JVM unit tests.
 *
 * `android.test.mock.MockContext` does not resolve on the unit-test compile
 * classpath, and there is no Robolectric in this module, so tests that need a
 * Context use this instead.
 *
 * Only the members the compiler actually requires are implemented — no more:
 *  - [getAssets] throws: the tested stores guard asset reads with
 *    `runCatching`, so a missing asset surfaces as an empty result, never a
 *    crash — exactly the branch the tests assert.
 *  - [getFilesDir] returns a fresh temp dir, so file-backed paths (the
 *    wordlist index) behave as "nothing stored yet" without touching the
 *    working directory.
 *  - [getContentResolver] throws: no tested path needs it; failing loudly
 *    beats silently returning null if one ever does.
 *  - [bindService] returns false: the one abstract member the compiler
 *    demanded beyond the three above (CI run #6). Its parameters must be
 *    non-null (`Intent`, `ServiceConnection`) to match the framework
 *    declaration — nullable types do not override it (CI runs #8/#9).
 *
 * Do NOT pre-emptively stub the rest of [Context]'s abstract members: CI
 * run #8 proved the SDK's `Context` differs from the local android.jar —
 * extra overrides fail with "override nothing". If the compiler asks for
 * another member, add exactly that one.
 */
class FakeContext : Context() {

    private val tempDir: File = Files.createTempDirectory("dolphy-test").toFile()

    override fun getAssets(): AssetManager =
        throw IOException("FakeContext has no assets")

    override fun getFilesDir(): File = tempDir

    override fun getContentResolver(): ContentResolver =
        throw UnsupportedOperationException("FakeContext has no ContentResolver")

    override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean = false
}
