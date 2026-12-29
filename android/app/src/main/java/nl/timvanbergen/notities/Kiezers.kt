package nl.timvanbergen.notities

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import nl.timvanbergen.notities.ui.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private val DG = listOf("ma", "di", "wo", "do", "vr", "za", "zo")
private val LocalDate.dag get() = DAGEN[dayOfWeek.value - 1]
private val LocalDate.maand get() = MAANDEN[monthValue - 1]
private val LocalDate.weekBegin: LocalDate get() = minusDays((dayOfWeek.value - 1).toLong())
fun String.hoofd() = replaceFirstChar { it.uppercase() }

/** "Vandaag", "Morgen" of "Vr 2 jan". */
fun dagkort(d: LocalDate): String = when (ChronoUnit.DAYS.between(LocalDate.now(), d)) {
    0L -> "Vandaag"
    1L -> "Morgen"
    else -> "${DG[d.dayOfWeek.value - 1].hoofd()} ${d.dayOfMonth} ${d.maand.take(3).let { if (it == "maa") "mrt" else it }}" + if (d.year != LocalDate.now().year) " ${d.year}" else ""
}

private val EERSTE: LocalDate = LocalDate.of(1970, 1, 1)
private fun maandNr(d: LocalDate) = ChronoUnit.MONTHS.between(EERSTE, d.withDayOfMonth(1)).toInt()

/** Een kleine maand om een dag in aan te wijzen; opzij vegen gaat naar een andere maand. */
@Composable
fun Maandkiezer(
    gekozen: LocalDate,
    vandaag: LocalDate,
    modifier: Modifier = Modifier,
    /** Kleuren van de stipjes onder een dag. */
    stippen: (LocalDate) -> List<Color> = { emptyList() },
    opMaand: (LocalDate) -> Unit = {},
    kopregel: Boolean = false,
    kies: (LocalDate) -> Unit,
) {
    val p = LocalPalet.current
    val pager = rememberPagerState(maandNr(gekozen)) { 2400 }
    val scope = rememberCoroutineScope()
    LaunchedEffect(gekozen) { val n = maandNr(gekozen); if (n != pager.currentPage) { if (abs(n - pager.currentPage) < 4) pager.animateScrollToPage(n) else pager.scrollToPage(n) } }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { opMaand(EERSTE.plusMonths(it.toLong())) } }
    Column(modifier) {
        if (kopregel) Row(Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val m = EERSTE.plusMonths(pager.currentPage.toLong())
            Tekst("${m.maand.hoofd()} ${m.year}", 16, dikte = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            RondeKnop(Iconen.left, "Vorige maand", maat = 36.dp, vul = Color.Transparent) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
            RondeKnop(Iconen.right, "Volgende maand", maat = 36.dp, vul = Color.Transparent) { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
            DG.forEach { Tekst(it, 12, p.stil, FontWeight.Medium, Modifier.weight(1f), uitlijnen = TextAlign.Center, vast = true) }
        }
        HorizontalPager(pager, Modifier.fillMaxWidth(), beyondViewportPageCount = 1) { n ->
            val maand = EERSTE.plusMonths(n.toLong())
            val begin = maand.weekBegin
            Column(Modifier.fillMaxWidth()) {
                for (w in 0L until 6L) Row(Modifier.fillMaxWidth().height(42.dp)) {
                    for (k in 0L until 7L) {
                        val d = begin.plusDays(w * 7 + k)
                        if (d.month != maand.month) { Spacer(Modifier.weight(1f)); continue }
                        val aan = d == gekozen
                        val nu = d == vandaag
                        Column(
                            Modifier.weight(1f).fillMaxHeight().druk(schaal = .88f) { kies(d) }
                                .clearAndSetSemantics { contentDescription = "${d.dag} ${d.dayOfMonth} ${d.maand}"; selected = aan; onClick { kies(d); true } },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(32.dp).background(if (aan) (if (nu) p.accent else p.inkt) else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                                Tekst("${d.dayOfMonth}", 16, if (aan) (if (nu) Color.White else p.opInkt) else if (nu) p.accentInkt else p.tekst, if (aan || nu) FontWeight.Bold else FontWeight.Medium, letters = Letters.groot, vast = true)
                            }
                            Row(Modifier.padding(top = 2.dp).height(5.dp), horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                                stippen(d).forEach { Box(Modifier.size(5.dp).background(it, CircleShape)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- Tijd ----------

private val RIJ = 40.dp

/** Houdt de rest van het scherm stil als je aan een wiel draait. */
private object Vast : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Wiel(waarden: List<Int>, gekozen: Int, label: String, modifier: Modifier, kies: (Int) -> Unit) {
    val p = LocalPalet.current
    val rondes = 200
    val n = waarden.size
    val begin = remember { n * (rondes / 2) + waarden.indexOf(gekozen).coerceAtLeast(0) }
    val lijst = rememberLazyListState(begin)
    val tril = rememberTril()
    val scope = rememberCoroutineScope()
    val nuKies by rememberUpdatedState(kies)
    val nuGekozen by rememberUpdatedState(gekozen)
    val midden by remember { derivedStateOf { lijst.firstVisibleItemIndex + if (lijst.firstVisibleItemScrollOffset > (lijst.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1) / 2) 1 else 0 } }
    LaunchedEffect(lijst) {
        var eerste = true
        snapshotFlow { midden }.collect { m ->
            if (eerste) { eerste = false; return@collect }
            tril(Tril.Tik)
            waarden[m % n].let { if (it != nuGekozen) nuKies(it) }
        }
    }
    // Van buitenaf gewijzigd (een duur gekozen, een blok verschoven): meedraaien.
    LaunchedEffect(gekozen) {
        if (!lijst.isScrollInProgress && waarden[midden % n] != gekozen) {
            val i = waarden.indexOf(gekozen)
            if (i >= 0) lijst.scrollToItem(midden - midden % n + i)
        }
    }
    LazyColumn(
        modifier.height(RIJ * 5).nestedScroll(Vast).clearAndSetSemantics { contentDescription = "$label $gekozen" }, lijst,
        contentPadding = PaddingValues(vertical = RIJ * 2), flingBehavior = rememberSnapFlingBehavior(lijst), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(n * rondes) { i ->
            val ver = abs(i - midden)
            Box(Modifier.fillMaxWidth().height(RIJ).druk(schaal = .92f) { scope.launch { lijst.animateScrollToItem(i) } }.graphicsLayer { alpha = when (ver) { 0 -> 1f; 1 -> .5f; else -> .22f } }, contentAlignment = Alignment.Center) {
                Tekst("%02d".format(waarden[i % n]), 24, p.tekst, if (ver == 0) FontWeight.SemiBold else FontWeight.Normal, letters = Letters.groot, vast = true, tabel = true)
            }
        }
    }
}

/** Twee wielen, uren en minuten per vijf. */
@Composable
fun Tijdkiezer(tijd: LocalTime, modifier: Modifier = Modifier, kies: (LocalTime) -> Unit) {
    val p = LocalPalet.current
    val nu by rememberUpdatedState(tijd)
    val minuten = remember { ((0..55 step 5) + tijd.minute).distinct().sorted() }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.width(190.dp).height(RIJ).background(p.chip, RoundedCornerShape(12.dp)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wiel((0..23).toList(), tijd.hour, "Uur", Modifier.width(80.dp)) { kies(nu.withHour(it)) }
            Tekst(":", 24, dikte = FontWeight.SemiBold, letters = Letters.groot, vast = true)
            Wiel(minuten, tijd.minute, "Minuten", Modifier.width(80.dp)) { kies(nu.withMinute(it)) }
        }
    }
}
