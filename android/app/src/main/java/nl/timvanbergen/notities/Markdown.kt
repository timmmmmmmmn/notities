package nl.timvanbergen.notities

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import nl.timvanbergen.notities.ui.*

/** Een stukje van de leesweergave. */
sealed class Blok {
    class Alinea(val tekst: String) : Blok()
    class Kop(val diepte: Int, val tekst: String) : Blok()
    class Punt(val merk: String, val tekst: String) : Blok()
    class Taak(val regel: Int, val klaar: Boolean, val tekst: String) : Blok()
    class Citaat(val tekst: String) : Blok()
    class Code(val tekst: String) : Blok()
    data object Streep : Blok()
}

private val TAAK = Regex("^\\s*(?:[-*]\\s+)?\\[( |x|X)]\\s?(.*)$")
private val KOP = Regex("^(#{1,3})\\s+(.*)$")
private val PUNT = Regex("^\\s*[-*•]\\s+(.*)$")
private val CIJFER = Regex("^\\s*(\\d+)[.)]\\s+(.*)$")
private val CITAAT = Regex("^>\\s?(.*)$")
private val STREEP = Regex("^(-{3,}|\\*{3,})\\s*$")

fun blokken(tekst: String): List<Blok> = buildList {
    val regels = tekst.split('\n')
    val alinea = ArrayList<String>()
    fun spoel() { if (alinea.isNotEmpty()) add(Blok.Alinea(alinea.joinToString("\n"))); alinea.clear() }
    var i = 0
    while (i < regels.size) {
        val r = regels[i]
        val taak = TAAK.find(r)
        val kop = KOP.find(r)
        val punt = PUNT.find(r)
        val cijfer = CIJFER.find(r)
        val citaat = CITAAT.find(r)
        when {
            r.startsWith("```") -> {
                spoel()
                val code = ArrayList<String>()
                while (++i < regels.size && !regels[i].startsWith("```")) code += regels[i]
                add(Blok.Code(code.joinToString("\n")))
            }
            taak != null -> { spoel(); if (taak.groupValues[2].isNotBlank()) add(Blok.Taak(i, taak.groupValues[1] != " ", taak.groupValues[2])) }
            kop != null -> { spoel(); add(Blok.Kop(kop.groupValues[1].length, kop.groupValues[2])) }
            STREEP.matches(r) -> { spoel(); add(Blok.Streep) }
            punt != null -> { spoel(); add(Blok.Punt("•", punt.groupValues[1])) }
            cijfer != null -> { spoel(); add(Blok.Punt("${cijfer.groupValues[1]}.", cijfer.groupValues[2])) }
            citaat != null -> { spoel(); add(Blok.Citaat(citaat.groupValues[1])) }
            r.isBlank() -> spoel()
            else -> alinea += r
        }
        i++
    }
    spoel()
}

private val INLINE = Regex(
    "`([^`]+)`" + "|\\*\\*([^*]+)\\*\\*" + "|(?<![*\\w])\\*([^*\\n]+)\\*(?!\\w)" + "|(?<!\\w)_([^_\\n]+)_(?!\\w)" + "|~~([^~]+)~~" +
        "|\\[([^]]+)]\\((https?://[^\\s)]+)\\)" + "|(?<![^\\s(])(https?://[^\\s<]+[^\\s<.,;:!?)])",
)

/** Vet, schuin, doorgestreept, code en links binnen een regel. */
private fun inline(tekst: String, p: Palet): AnnotatedString = buildAnnotatedString {
    fun zet(s: String) {
        var na = 0
        for (m in INLINE.findAll(s)) {
            append(s.substring(na, m.range.first))
            na = m.range.last + 1
            val g = m.groupValues
            val link = TextLinkStyles(SpanStyle(color = p.accentInkt, textDecoration = TextDecoration.Underline))
            when {
                g[1].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = p.chip)) { append(g[1]) }
                g[2].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { zet(g[2]) }
                g[3].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { zet(g[3]) }
                g[4].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { zet(g[4]) }
                g[5].isNotEmpty() -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { zet(g[5]) }
                g[6].isNotEmpty() -> withLink(LinkAnnotation.Url(g[7], link)) { append(g[6]) }
                else -> withLink(LinkAnnotation.Url(g[8], link)) { append(g[8]) }
            }
        }
        append(s.substring(na))
    }
    zet(tekst)
}

/** De leesweergave. Afvinkvakjes werken echt: [vink] krijgt het nummer van de regel. */
@Composable
fun Leesweergave(tekst: String, modifier: Modifier = Modifier, vink: ((Int, Boolean) -> Unit)?) {
    val p = LocalPalet.current
    val alles = remember(tekst) { blokken(tekst) }
    val lees = stijl(18, regel = 1.6f)
    if (alles.isEmpty()) return Tekst("Nog niets om te lezen.", 17, p.stil, modifier = modifier)
    SelectionContainer(modifier) {
        Column(Modifier.fillMaxWidth()) {
            alles.forEachIndexed { i, b ->
                val ruim = Modifier.padding(top = if (i == 0) 0.dp else 12.dp)
                val dicht = Modifier.padding(top = if (i == 0) 0.dp else if (alles[i - 1]::class == b::class) 3.dp else 12.dp)
                when (b) {
                    is Blok.Alinea -> BasicText(remember(b, p) { inline(b.tekst, p) }, ruim, lees)
                    is Blok.Kop -> BasicText(remember(b, p) { inline(b.tekst, p) }, Modifier.padding(top = if (i == 0) 0.dp else 22.dp), stijl(listOf(28, 23, 19)[b.diepte - 1], dikte = FontWeight.Bold, letters = Letters.groot, regel = 1.25f))
                    is Blok.Punt -> Row(dicht) {
                        Tekst(b.merk, 18, p.accentInkt, FontWeight.SemiBold, Modifier.widthIn(min = 24.dp).padding(end = 8.dp), regel = 1.6f)
                        BasicText(remember(b, p) { inline(b.tekst, p) }, Modifier.weight(1f), lees)
                    }
                    is Blok.Taak -> Row(
                        dicht.fillMaxWidth().then(if (vink != null) Modifier.druk(schaal = .99f) { vink(b.regel, !b.klaar) } else Modifier),
                        Arrangement.spacedBy(11.dp),
                    ) {
                        Vinkvak(b.klaar, Modifier.padding(top = 3.dp))
                        BasicText(remember(b, p) { inline(b.tekst, p) }, Modifier.weight(1f), if (b.klaar) lees.copy(color = p.stil, textDecoration = TextDecoration.LineThrough) else lees)
                    }
                    is Blok.Citaat -> Row(dicht.height(IntrinsicSize.Min)) {
                        Box(Modifier.width(4.dp).fillMaxHeight().background(p.accent, RoundedCornerShape(2.dp)))
                        BasicText(remember(b, p) { inline(b.tekst, p) }, Modifier.padding(start = 14.dp), lees.copy(color = p.tekst2))
                    }
                    is Blok.Code -> Box(ruim.fillMaxWidth().background(p.chip, RoundedCornerShape(12.dp)).horizontalScroll(rememberScrollState()).padding(14.dp, 12.dp)) {
                        Tekst(b.tekst, 15, letters = FontFamily.Monospace)
                    }
                    Blok.Streep -> Box(Modifier.padding(vertical = 18.dp).fillMaxWidth().height(1.dp).background(p.lijn))
                }
            }
        }
    }
}
