package io.github.gubir34.droiddirstat.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.File

class Volume(val path: String, val label: String, val total: Long, val free: Long, val removable: Boolean) {
    val used get() = total - free
}

object Storage {
    fun hasAccess(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    /** Android 11+: the system page with the "Allow access to manage all files" switch. */
    fun allFilesAccessIntent(ctx: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + ctx.packageName))
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
        }

    fun legacyPermissions() = arrayOf(
        Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.WRITE_EXTERNAL_STORAGE,
    )

    /** Internal storage and SD cards / USB drives that are mounted. */
    fun volumes(ctx: Context): List<Volume> {
        val sm = ctx.getSystemService(StorageManager::class.java)
        val roots = LinkedHashSet<File>()
        roots.add(Environment.getExternalStorageDirectory())
        for (d in ctx.getExternalFilesDirs(null)) {
            if (d == null) continue
            val p = d.path
            val i = p.indexOf("/Android/data/")
            if (i > 0) roots.add(File(p.substring(0, i)))
        }
        return roots.mapNotNull { f ->
            try {
                val st = StatFs(f.path)
                val sv = sm?.getStorageVolume(f)
                Volume(
                    path = f.path,
                    label = sv?.getDescription(ctx) ?: f.name,
                    total = st.totalBytes,
                    free = st.availableBytes,
                    removable = sv?.isRemovable ?: false,
                )
            } catch (e: Exception) {
                null
            }
        }
    }

    fun commonFolders(): List<File> {
        val base = Environment.getExternalStorageDirectory()
        return listOf(
            Environment.DIRECTORY_DOWNLOADS, Environment.DIRECTORY_DCIM, Environment.DIRECTORY_PICTURES,
            Environment.DIRECTORY_MOVIES, Environment.DIRECTORY_MUSIC, Environment.DIRECTORY_DOCUMENTS,
            "Android/media",
        ).map { File(base, it) }.filter { it.isDirectory }
    }
}
