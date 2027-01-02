/*
 * SPDX-FileCopyrightText: 2015 - 2026 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.core.data

import android.content.res.AssetManager
import android.os.Build
import com.osfans.trime.BuildConfig
import com.osfans.trime.TrimeApplication
import com.osfans.trime.util.DeployNotification
import com.osfans.trime.util.FileUtils
import com.osfans.trime.util.appContext
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

object DataManager {
    private const val DATA_CHECKSUMS_NAME = "checksums.json"

    private val lock = ReentrantLock()

    private val json by lazy { Json }

    private fun deserializeDataChecksums(raw: String): DataChecksums = json.decodeFromString<DataChecksums>(raw)

    private fun serializeDataChecksums(checksums: DataChecksums): String = json.encodeToString(checksums)

    // If Android version supports direct boot, we put the hierarchy in device encrypted storage
    // instead of credential encrypted storage so that data can be accessed before user unlock
    private val dataDir: File =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Timber.d("Using device protected storage")
            appContext.createDeviceProtectedStorageContext().dataDir
        } else {
            File(appContext.applicationInfo.dataDir)
        }

    private fun AssetManager.dataChecksums(): DataChecksums = open(DATA_CHECKSUMS_NAME)
        .bufferedReader()
        .use { it.readText() }
        .let { deserializeDataChecksums(it) }

    private val externalFilesDir get() = TrimeApplication.getInstance().externalFilesDir

    val sharedDataDir = File(externalFilesDir, "shared").also { it.mkdirs() }
    val userDataDir = File(externalFilesDir, "rime").also { it.mkdirs() }

    val prebuiltDataDir = File(sharedDataDir, "build")
    val stagingDir = File(userDataDir, "build")

    /**
     * Return the absolute path of the compiled config file
     * based on given resource id.
     *
     * @param resourceId usually equals the config file name without the extension
     * @return the absolute path of the compiled config file
     */
    @JvmStatic
    fun resolveDeployedResourcePath(resourceId: String): String {
        val defaultPath = File(stagingDir, "$resourceId.yaml")
        if (!defaultPath.exists()) {
            val fallbackPath = File(prebuiltDataDir, "$resourceId.yaml")
            if (fallbackPath.exists()) return fallbackPath.absolutePath
        }
        return defaultPath.absolutePath
    }

    private val userFolderChanged = AtomicBoolean()

    /** Whether files have left the user folder since this was last asked, whoever called [sync]. */
    fun takeUserFolderChange(): Boolean = userFolderChanged.getAndSet(false)

    /** Brings the bundled files up to date and makes way for them in the user folder. */
    fun sync() = lock.withLock {
        val destChecksumsFile = File(dataDir, DATA_CHECKSUMS_NAME)
        val oldChecksums =
            destChecksumsFile
                .runCatching { deserializeDataChecksums(bufferedReader().use { it.readText() }) }
                .getOrElse { DataChecksums("", emptyMap()) }

        val newChecksums = appContext.assets.dataChecksums()

        val diff = DataDiff.diff(oldChecksums, newChecksums)
        diff.sortedByDescending { it.ordinal }.forEach {
            Timber.d("Diff: $it")
            when (it) {
                is DataDiff.CreateFile,
                is DataDiff.UpdateFile,
                -> appContext.assets.copyFile(it.path)

                is DataDiff.DeleteDir,
                is DataDiff.DeleteFile,
                -> removePath(it.path).getOrThrow()
            }
        }

        val updated = diff.filter { it is DataDiff.CreateFile || it is DataDiff.UpdateFile }.map { it.path }
        val result = makeWay(newChecksums, updated.toSet())
        if (result.setAside.isNotEmpty() || result.kept.isNotEmpty()) {
            DeployNotification.showEditedSettings(result.setAside, result.kept)
        }

        destChecksumsFile.bufferedWriter().use {
            it.write(serializeDataChecksums(newChecksums))
        }

        if (result.isChanged) userFolderChanged.set(true)
        Timber.d("Synced!")
    }

    /** Removes untouched copies of the bundled settings that have come into the user folder. */
    fun removeUntouchedCopies(): Boolean = lock.withLock {
        makeWay(appContext.assets.dataChecksums(), emptySet()).isChanged
    }

    private fun makeWay(
        checksums: DataChecksums,
        updated: Set<String>,
    ): BundledSettings.Result {
        val prefix = "${sharedDataDir.name}/"
        return BundledSettings.makeWay(
            userDataDir,
            checksums.files.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) },
            updated.map { it.removePrefix(prefix) }.toSet(),
            File(userDataDir, "${BundledSettings.BACKUP_DIR}/${BuildConfig.BUILD_VERSION_NAME}"),
        ).also { Timber.i("Bundled settings: $it") }
    }

    private fun AssetManager.copyFile(filename: String) {
        open(filename).use { i ->
            File(externalFilesDir, filename)
                .also { it.parentFile?.mkdirs() }
                .outputStream()
                .use { o -> i.copyTo(o) }
        }
    }

    private fun removePath(path: String) = FileUtils.delete(externalFilesDir.resolve(path))
}
