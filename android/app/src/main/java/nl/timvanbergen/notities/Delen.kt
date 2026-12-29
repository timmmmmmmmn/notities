package nl.timvanbergen.notities

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate

/** Een notitie delen via het deelmenu van Android (WhatsApp, mail, ...). */
fun deel(context: Context, titel: String, tekst: String) {
    if (tekst.length > 80_000) return deelBestand(context, titel, tekst)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, titel).putExtra(Intent.EXTRA_TEXT, tekst)
    runCatching { context.startActivity(Intent.createChooser(send, "Delen")) }
}

fun deelAlles(context: Context, stand: Notitiestand) = deel(context, "Notities", stand.alsMarkdown())

/** Te lang voor het deelmenu (Android weigert dat): dan als tekstbestand. */
private fun deelBestand(context: Context, titel: String, tekst: String) {
    val naam = titel.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(60).ifEmpty { "Notitie" }
    val f = File(File(context.cacheDir, "delen").apply { deleteRecursively(); mkdirs() }, "$naam ${LocalDate.now()}.md")
    runCatching {
        f.writeText(tekst)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/markdown").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, titel).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Delen"))
    }
}
