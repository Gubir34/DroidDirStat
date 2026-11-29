package io.github.gubir34.droiddirstat.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import io.github.gubir34.droiddirstat.R
import io.github.gubir34.droiddirstat.scan.ExtRegistry
import java.io.File

object FileActions {
    private fun uriOf(ctx: Context, f: File) = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    private fun mimeOf(f: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ExtRegistry.extensionOf(f.name)) ?: "*/*"

    fun open(ctx: Context, path: String) {
        val f = File(path)
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uriOf(ctx, f), mimeOf(f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(Intent.createChooser(i, f.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, R.string.no_app_to_open, Toast.LENGTH_SHORT).show()
        } catch (e: IllegalArgumentException) {
            Toast.makeText(ctx, R.string.no_app_to_open, Toast.LENGTH_SHORT).show()
        }
    }

    fun share(ctx: Context, paths: List<String>) {
        val files = paths.map(::File).filter { it.isFile }
        if (files.isEmpty()) return
        val uris = ArrayList(files.map { uriOf(ctx, it) })
        val i = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).setType(mimeOf(files[0])).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Deletes files and folders; returns the paths that are gone afterwards. */
    fun delete(paths: List<String>): List<String> = paths.filter { p ->
        val f = File(p)
        f.deleteRecursively() || !f.exists()
    }

    /** Tells the media database about deleted files so galleries stop showing them. */
    fun forgetInMediaStore(ctx: Context, paths: List<String>) {
        if (paths.isNotEmpty()) MediaScannerConnection.scanFile(ctx, paths.toTypedArray(), null, null)
    }
}
