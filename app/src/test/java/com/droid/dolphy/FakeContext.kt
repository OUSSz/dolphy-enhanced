package com.droid.dolphy

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.IntentSender
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.view.Display
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files

/**
 * Minimal hand-written [Context] for plain JVM unit tests.
 *
 * `android.test.mock.MockContext` does not resolve on the unit-test compile
 * classpath, and there is no Robolectric in this module, so tests that need a
 * Context use this instead. [Context] is abstract with ~100 abstract members,
 * so every one of them is stubbed below; only three do anything meaningful:
 *  - [getAssets] throws: the tested stores guard asset reads with
 *    `runCatching`, so a missing asset surfaces as an empty result, never a
 *    crash — exactly the branch the tests assert.
 *  - [getFilesDir] returns a fresh temp dir, so file-backed paths (the
 *    wordlist index) behave as "nothing stored yet" without touching the
 *    working directory.
 *  - [getContentResolver] throws: no tested path needs it; failing loudly
 *    beats silently returning null if one ever does.
 *
 * Everything else returns a harmless default (null / false / 0 / empty body).
 * [getApplicationContext] and the `create*Context` family return `this`, and
 * [getPackageName] returns the app's package, so code that only passes the
 * context along does not trip over a null.
 */
class FakeContext : Context() {

    private val tempDir: File = Files.createTempDirectory("dolphy-test").toFile()

    override fun bindService(p0: Intent?, p1: ServiceConnection?, p2: Int): Boolean = false

    override fun checkCallingOrSelfPermission(p0: String?): Int = 0

    override fun checkCallingOrSelfUriPermission(p0: Uri?, p1: Int): Int = 0

    override fun checkCallingPermission(p0: String?): Int = 0

    override fun checkCallingUriPermission(p0: Uri?, p1: Int): Int = 0

    override fun checkPermission(p0: String?, p1: Int, p2: Int): Int = 0

    override fun checkSelfPermission(p0: String?): Int = 0

    override fun checkUriPermission(p0: Uri?, p1: Int, p2: Int, p3: Int): Int = 0

    override fun checkUriPermission(p0: Uri?, p1: String?, p2: String?, p3: Int, p4: Int, p5: Int): Int = 0

    override fun clearWallpaper() {}

    override fun createConfigurationContext(p0: Configuration?): Context = this

    override fun createContextForSplit(p0: String?): Context? = null

    override fun createDeviceProtectedStorageContext(): Context = this

    override fun createDisplayContext(p0: Display?): Context = this

    override fun createPackageContext(p0: String?, p1: Int): Context = this

    override fun databaseList(): Array<String>? = null

    override fun deleteDatabase(p0: String?): Boolean = false

    override fun deleteFile(p0: String?): Boolean = false

    override fun deleteSharedPreferences(p0: String?): Boolean = false

    override fun enforceCallingOrSelfPermission(p0: String?, p1: String?) {}

    override fun enforceCallingOrSelfUriPermission(p0: Uri?, p1: Int, p2: String?) {}

    override fun enforceCallingPermission(p0: String?, p1: String?) {}

    override fun enforceCallingUriPermission(p0: Uri?, p1: Int, p2: String?) {}

    override fun enforcePermission(p0: String?, p1: Int, p2: Int, p3: String?) {}

    override fun enforceUriPermission(p0: Uri?, p1: Int, p2: Int, p3: Int, p4: String?) {}

    override fun enforceUriPermission(p0: Uri?, p1: String?, p2: String?, p3: Int, p4: Int, p5: Int, p6: String?) {}

    override fun fileList(): Array<String>? = null

    override fun getApplicationContext(): Context = this

    override fun getApplicationInfo(): ApplicationInfo? = null

    override fun getAssets(): AssetManager =
        throw IOException("FakeContext has no assets")

    override fun getCacheDir(): File? = null

    override fun getClassLoader(): ClassLoader? = null

    override fun getCodeCacheDir(): File? = null

    override fun getContentResolver(): ContentResolver =
        throw UnsupportedOperationException("FakeContext has no ContentResolver")

    override fun getDataDir(): File? = null

    override fun getDatabasePath(p0: String?): File? = null

    override fun getDir(p0: String?, p1: Int): File? = null

    override fun getExternalCacheDir(): File? = null

    override fun getExternalCacheDirs(): Array<File>? = null

    override fun getExternalFilesDir(p0: String?): File? = null

    override fun getExternalFilesDirs(p0: String?): Array<File>? = null

    override fun getExternalMediaDirs(): Array<File>? = null

    override fun getFileStreamPath(p0: String?): File? = null

    override fun getFilesDir(): File = tempDir

    override fun getMainLooper(): Looper? = null

    override fun getNoBackupFilesDir(): File? = null

    override fun getObbDir(): File? = null

    override fun getObbDirs(): Array<File>? = null

    override fun getPackageCodePath(): String? = null

    override fun getPackageManager(): PackageManager? = null

    override fun getPackageName(): String = "com.droid.dolphy"

    override fun getPackageResourcePath(): String? = null

    override fun getResources(): Resources? = null

    override fun getSharedPreferences(p0: String?, p1: Int): SharedPreferences? = null

    override fun getSystemService(p0: String?): Any? = null

    override fun getSystemServiceName(p0: Class<*>?): String? = null

    override fun getTheme(): Resources.Theme? = null

    override fun getWallpaper(): Drawable? = null

    override fun getWallpaperDesiredMinimumHeight(): Int = 0

    override fun getWallpaperDesiredMinimumWidth(): Int = 0

    override fun grantUriPermission(p0: String?, p1: Uri?, p2: Int) {}

    override fun isDeviceProtectedStorage(): Boolean = false

    override fun moveDatabaseFrom(p0: Context?, p1: String?): Boolean = false

    override fun moveSharedPreferencesFrom(p0: Context?, p1: String?): Boolean = false

    override fun openFileInput(p0: String?): FileInputStream? = null

    override fun openFileOutput(p0: String?, p1: Int): FileOutputStream? = null

    override fun openOrCreateDatabase(p0: String?, p1: Int, p2: SQLiteDatabase.CursorFactory?): SQLiteDatabase? = null

    override fun openOrCreateDatabase(p0: String?, p1: Int, p2: SQLiteDatabase.CursorFactory?, p3: DatabaseErrorHandler?): SQLiteDatabase? = null

    override fun peekWallpaper(): Drawable? = null

    override fun registerReceiver(p0: BroadcastReceiver?, p1: IntentFilter?): Intent? = null

    override fun registerReceiver(p0: BroadcastReceiver?, p1: IntentFilter?, p2: Int): Intent? = null

    override fun registerReceiver(p0: BroadcastReceiver?, p1: IntentFilter?, p2: String?, p3: Handler?): Intent? = null

    override fun registerReceiver(p0: BroadcastReceiver?, p1: IntentFilter?, p2: String?, p3: Handler?, p4: Int): Intent? = null

    override fun removeStickyBroadcast(p0: Intent?) {}

    override fun removeStickyBroadcastAsUser(p0: Intent?, p1: UserHandle?) {}

    override fun revokeUriPermission(p0: Uri?, p1: Int) {}

    override fun revokeUriPermission(p0: String?, p1: Uri?, p2: Int) {}

    override fun sendBroadcast(p0: Intent?) {}

    override fun sendBroadcast(p0: Intent?, p1: String?) {}

    override fun sendBroadcastAsUser(p0: Intent?, p1: UserHandle?) {}

    override fun sendBroadcastAsUser(p0: Intent?, p1: UserHandle?, p2: String?) {}

    override fun sendOrderedBroadcast(p0: Intent?, p1: String?) {}

    override fun sendOrderedBroadcast(p0: Intent?, p1: String?, p2: BroadcastReceiver?, p3: Handler?, p4: Int, p5: String?, p6: Bundle?) {}

    override fun sendOrderedBroadcastAsUser(p0: Intent?, p1: UserHandle?, p2: String?, p3: BroadcastReceiver?, p4: Handler?, p5: Int, p6: String?, p7: Bundle?) {}

    override fun sendStickyBroadcast(p0: Intent?) {}

    override fun sendStickyBroadcastAsUser(p0: Intent?, p1: UserHandle?) {}

    override fun sendStickyOrderedBroadcast(p0: Intent?, p1: BroadcastReceiver?, p2: Handler?, p3: Int, p4: String?, p5: Bundle?) {}

    override fun sendStickyOrderedBroadcastAsUser(p0: Intent?, p1: UserHandle?, p2: BroadcastReceiver?, p3: Handler?, p4: Int, p5: String?, p6: Bundle?) {}

    override fun setTheme(p0: Int) {}

    override fun setWallpaper(p0: Bitmap?) {}

    override fun setWallpaper(p0: InputStream?) {}

    override fun startActivities(p0: Array<Intent>?) {}

    override fun startActivities(p0: Array<Intent>?, p1: Bundle?) {}

    override fun startActivity(p0: Intent?) {}

    override fun startActivity(p0: Intent?, p1: Bundle?) {}

    override fun startForegroundService(p0: Intent?): ComponentName? = null

    override fun startInstrumentation(p0: ComponentName?, p1: String?, p2: Bundle?): Boolean = false

    override fun startIntentSender(p0: IntentSender?, p1: Intent?, p2: Int, p3: Int, p4: Int) {}

    override fun startIntentSender(p0: IntentSender?, p1: Intent?, p2: Int, p3: Int, p4: Int, p5: Bundle?) {}

    override fun startService(p0: Intent?): ComponentName? = null

    override fun stopService(p0: Intent?): Boolean = false

    override fun unbindService(p0: ServiceConnection?) {}

    override fun unregisterReceiver(p0: BroadcastReceiver?) {}

}
