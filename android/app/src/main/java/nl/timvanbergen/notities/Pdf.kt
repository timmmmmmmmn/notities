package nl.timvanbergen.notities

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/** Een geopende PDF: per pagina de verhouding hoogte : breedte. */
class PdfInfo(val id: String, val naam: String, val hoogtes: List<Float>)

/**
 * PDF's openen met Notities: het bestand wordt in de app bewaard en de pagina's worden met
 * Androids eigen PdfRenderer als plaatjes getekend (zie Pdfscherm.kt).
 */
object Pdf {
    private var token: String? = null
    private var file: File? = null
    private var name = "Document.pdf"
    private var renderer: PdfRenderer? = null

    /** Kopieert de PDF uit de andere app en geeft de gegevens voor het scherm terug (of null). */
    @Synchronized
    fun open(context: Context, uri: Uri): PdfInfo? = runCatching {
        close()
        val dir = File(context.cacheDir, "pdf").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        name = displayName(context, uri) ?: "Document.pdf"
        val id = System.currentTimeMillis().toString(36)
        val copy = File(dir, "$id.pdf")
        context.contentResolver.openInputStream(uri)!!.use { input -> copy.outputStream().use { input.copyTo(it) } }
        val pdf = PdfRenderer(ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY))
        val hoogtes = ArrayList<Float>()
        for (i in 0 until pdf.pageCount) {
            pdf.openPage(i).use { hoogtes += it.height.toFloat() / it.width }
        }
        renderer = pdf
        file = copy
        token = id
        PdfInfo(id, name, hoogtes)
    }.getOrNull()

    private fun displayName(context: Context, uri: Uri): String? =
        if (uri.scheme == "file") uri.lastPathSegment
        else context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    @Synchronized
    private fun close() {
        runCatching { renderer?.close() }
        renderer = null
        token = null
    }

    /** Eén pagina als plaatje van [breedte] pixels breed. */
    @Synchronized
    fun pagina(id: String, index: Int, breedte: Int): Bitmap? = runCatching {
        val pdf = renderer?.takeIf { id == token && index in 0 until it.pageCount } ?: return null
        pdf.openPage(index).use { page ->
            val h = (page.height * breedte.toFloat() / page.width).roundToInt().coerceIn(1, breedte * 4)
            Bitmap.createBitmap(breedte, h, Bitmap.Config.ARGB_8888).also {
                it.eraseColor(Color.WHITE)
                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
    }.getOrNull()

    /** De tekst uit de PDF (Android 15+); op oudere toestellen een lege tekst. */
    @Synchronized
    fun text(id: String): String {
        if (id != token || Build.VERSION.SDK_INT < 35) return ""
        val pdf = renderer ?: return ""
        val out = StringBuilder()
        for (i in 0 until min(pdf.pageCount, 200)) {
            runCatching {
                pdf.openPage(i).use { page ->
                    val text = page.textContents.joinToString("\n") { it.text }.trim()
                    if (text.isNotEmpty()) out.append(text).append("\n\n")
                }
            }
            if (out.length > 150_000) break
        }
        return out.toString().trim()
    }

    private fun shareable(context: Context, id: String): Uri? {
        val f = file?.takeIf { id == token } ?: return null
        val named = File(f.parentFile, name.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").ifEmpty { "Document.pdf" })
        if (!named.exists()) f.copyTo(named, overwrite = true)
        return FileProvider.getUriForFile(context, "${context.packageName}.files", named)
    }

    fun share(context: Context, id: String) {
        val uri = shareable(context, id) ?: return
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "PDF delen"))
    }

    fun openWith(context: Context, id: String) {
        val uri = shareable(context, id) ?: return
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(Intent.createChooser(view, "Openen met"))
        } catch (_: ActivityNotFoundException) {
        }
    }
}
