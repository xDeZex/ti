package orrery.app.platform

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Hands a picture to Android's share sheet. */
@Composable
fun rememberImageShare(): (Bitmap) -> Unit {
    // The activity, which the share sheet opens over.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return { bitmap -> scope.launch { share(context, bitmap) } }
}

private suspend fun share(context: Context, bitmap: Bitmap) {
    try {
        val file = withContext(Dispatchers.IO) { write(File(context.cacheDir, "share"), bitmap) }
        // The manifest declares this authority, and res/xml/share_paths.xml this directory.
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The share sheet reads the picture for its preview through the clip data.
        send.clipData = ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(send, null))
    } catch (_: IOException) {
        Toast.makeText(context, "The image could not be saved.", Toast.LENGTH_LONG).show()
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "Nothing here can share an image.", Toast.LENGTH_LONG).show()
    }
}

/** One file, written over each time. */
private fun write(directory: File, bitmap: Bitmap): File {
    if (!directory.isDirectory && !directory.mkdirs()) throw IOException("cannot make $directory")
    val file = File(directory, "orrery-summary.png")
    file.outputStream().use {
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("cannot encode the picture")
    }
    return file
}
