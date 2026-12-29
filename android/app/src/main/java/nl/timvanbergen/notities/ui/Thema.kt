package nl.timvanbergen.notities.ui

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import nl.timvanbergen.notities.R

/** Google Sans Flex: strak voor tekst, met ronde hoeken voor titels. */
object Letters {
    @OptIn(ExperimentalTextApi::class)
    private fun familie(rond: Float) = FontFamily(listOf(400, 500, 600, 700, 800).map {
        Font(R.font.google_sans_flex, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it), FontVariation.Setting("ROND", rond)))
    })
    val ui = familie(0f)
    val groot = familie(100f)
}

// De vlakken van Dartscheme, met het rood van het icoon.
private val Licht = Palet(
    donker = false,
    bg = Color(0xFFF4F2F0),
    vlak = Color(0xFFFFFFFF),
    blad = Color(0xFFF4F2F0),
    tekst = Color(0xFF000000),
    tekst2 = Color(0xFF333130),
    stil = Color(0xFF706B68),
    lijn = Color(0x1F433C3C),
    chip = Color(0x14807878),
    accent = Color(0xFFD12A30),
    accentInkt = Color(0xFFB81F26),
    accentZacht = Color(0x1FD12A30),
    inkt = Color(0xFF000000),
    opInkt = Color.White,
    gevaar = Color(0xFFD70015),
    ok = Color(0xFF248A3D),
    waarschuwing = Color(0xFFB25000),
)

private val Donker = Palet(
    donker = true,
    bg = Color(0xFF000000),
    vlak = Color(0xFF1C1C1E),
    blad = Color(0xFF100E0E),
    tekst = Color(0xFFFFFFFF),
    tekst2 = Color(0xFFD6D1D1),
    stil = Color(0xFF9F9898),
    lijn = Color(0x33585454),
    chip = Color(0x33807878),
    accent = Color(0xFFE5484D),
    accentInkt = Color(0xFFFF8589),
    accentZacht = Color(0x33E5484D),
    inkt = Color(0xFFFFFFFF),
    opInkt = Color(0xFF000000),
    gevaar = Color(0xFFFF6961),
    ok = Color(0xFF30D158),
    waarschuwing = Color(0xFFFFB340),
)

/** De kleur van een notitie. Op het scherm wordt het een verloop, zie [Duo]. */
class Notitiekleur(val id: String, val naam: String, val vol: Color)

val Notitiekleuren = listOf(
    Notitiekleur("", "Geen kleur", Color(0xFFB8B0AC)),
    Notitiekleur("rood", "Rood", Color(0xFFF04438)),
    Notitiekleur("oranje", "Oranje", Color(0xFFFF9500)),
    Notitiekleur("geel", "Geel", Color(0xFFF5C400)),
    Notitiekleur("groen", "Groen", Color(0xFF30B65A)),
    Notitiekleur("blauw", "Blauw", Color(0xFF2F80ED)),
    Notitiekleur("paars", "Paars", Color(0xFF9B5CF6)),
    Notitiekleur("grijs", "Grijs", Color(0xFF7D8894)),
)

fun notitiekleur(id: String) = Notitiekleuren.firstOrNull { it.id == id } ?: Notitiekleuren[0]

/** Het verloop van een notitie, of niets als hij geen kleur heeft. */
fun notitieduo(id: String): Duo? = if (id.isEmpty()) null else duo(notitiekleur(id).vol)

@Composable
fun Thema(donker: Boolean, inhoud: @Composable () -> Unit) {
    val p = if (donker) Donker else Licht
    CompositionLocalProvider(
        LocalPalet provides p,
        LocalTextSelectionColors provides TextSelectionColors(p.accent, p.accent.copy(alpha = .28f)),
        content = inhoud,
    )
}
