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

/** Een sierlijke letter voor titels (zoals op het icoon) en een goed leesbare voor de rest. */
object Letters {
    @OptIn(ExperimentalTextApi::class)
    val ui = FontFamily(listOf(400, 500, 600, 700).map {
        Font(R.font.source_sans_3, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    })
    val groot = FontFamily(Font(R.font.tenor_sans, FontWeight.Normal))
}

private val Licht = Palet(
    donker = false,
    bg = Color(0xFFF4F1E6),
    vlak = Color(0xFFFFFEF7),
    vlak2 = Color(0xFFFCF9DD),
    tekst = Color(0xFF1B1916),
    tekst2 = Color(0xFF3A3631),
    stil = Color(0xFF6C665C),
    lijn = Color(0xFFE2DCCB),
    chip = Color(0x0F28140A),
    accent = Color(0xFFA51C22),
    accentInkt = Color(0xFF8C161B),
    accentZacht = Color(0x1AA51C22),
    inkt = Color(0xFFA51C22),
    opInkt = Color(0xFFFBF6DC),
    gevaar = Color(0xFFB3261E),
    ok = Color(0xFF2E7D4F),
    waarschuwing = Color(0xFFB4640F),
)

private val Donker = Palet(
    donker = true,
    bg = Color(0xFF141311),
    vlak = Color(0xFF1D1B18),
    vlak2 = Color(0xFF22201B),
    tekst = Color(0xFFF3EED8),
    tekst2 = Color(0xFFD8D2BC),
    stil = Color(0xFFA69F8C),
    lijn = Color(0xFF2E2B25),
    chip = Color(0x14FFF5DC),
    accent = Color(0xFFE0575C),
    accentInkt = Color(0xFFF28C8F),
    accentZacht = Color(0x26E0575C),
    inkt = Color(0xFFE0575C),
    opInkt = Color(0xFF1B0C0C),
    gevaar = Color(0xFFFF8A80),
    ok = Color(0xFF7CCB98),
    waarschuwing = Color(0xFFF0A45A),
)

/** Naam, papier (licht en donker) en een vollere tint voor bolletjes. */
class Notitiekleur(val id: String, val naam: String, val licht: Color, val donker: Color, val vol: Color)

val Notitiekleuren = listOf(
    Notitiekleur("", "Geen kleur", Color(0xFFFCF9DD), Color(0xFF22201B), Color(0xFFD9D2B4)),
    Notitiekleur("rood", "Rood", Color(0xFFF7D9D4), Color(0xFF3A2220), Color(0xFFDD6A62)),
    Notitiekleur("oranje", "Oranje", Color(0xFFF9E1C4), Color(0xFF3A2B1C), Color(0xFFEE9B45)),
    Notitiekleur("geel", "Geel", Color(0xFFFAF0AE), Color(0xFF36321A), Color(0xFFE6C52E)),
    Notitiekleur("groen", "Groen", Color(0xFFDCEDD0), Color(0xFF22301F), Color(0xFF7DB75A)),
    Notitiekleur("blauw", "Blauw", Color(0xFFD5E5F2), Color(0xFF1E2A36), Color(0xFF5B9BD5)),
    Notitiekleur("paars", "Paars", Color(0xFFE6DCF1), Color(0xFF2C2337), Color(0xFFA07FD0)),
    Notitiekleur("grijs", "Grijs", Color(0xFFE5E1D6), Color(0xFF2B2925), Color(0xFFA39E90)),
)

fun notitiekleur(id: String) = Notitiekleuren.firstOrNull { it.id == id } ?: Notitiekleuren[0]

/** Het papier waar een notitie op staat. */
fun Palet.papier(kleur: String): Color = notitiekleur(kleur).let { if (donker) it.donker else it.licht }

@Composable
fun Thema(donker: Boolean, inhoud: @Composable () -> Unit) {
    val p = if (donker) Donker else Licht
    CompositionLocalProvider(
        LocalPalet provides p,
        LocalTextSelectionColors provides TextSelectionColors(p.accent, p.accent.copy(alpha = .28f)),
        content = inhoud,
    )
}
