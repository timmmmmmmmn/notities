package nl.timvanbergen.notities

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.timvanbergen.notities.ui.*
import kotlin.math.roundToInt

/** PDF bekijken: slepen, knijpen om in te zoomen en dubbeltikken. */
@Composable
fun Pdfscherm(stand: Notitiestand, info: PdfInfo) {
    val p = LocalPalet.current
    val menu = LocalMenu.current
    val context = LocalContext.current
    val sluit = { stand.pdf = null }
    BackHandler { sluit() }
    Column(Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))) {
        Row(Modifier.fillMaxWidth().padding(12.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            RondeKnop(Iconen.back, "Terug naar je notities", maat = 42.dp, klik = sluit)
            Column(Modifier.weight(1f)) {
                Tekst(info.naam, 16, dikte = FontWeight.SemiBold, regels = 1)
                Tekst("${info.hoogtes.size} ${if (info.hoogtes.size == 1) "pagina" else "pagina's"} · knijp om in te zoomen", 13, p.stil, regels = 1)
            }
            Box(
                Modifier.menuKnop { plek ->
                    menu.open(plek) {
                        listOf(
                            Rij("notitie", "Notitie maken van de tekst", icoon = Iconen.note) { if (stand.ik == null) stand.meldingen.toon("Log eerst in om er een notitie van te maken") else stand.pdfNaarNotitie(info) },
                            Rij("deel", "Delen", icoon = Iconen.share) { Pdf.share(context, info.id) },
                            Rij("ander", "Openen met een andere app", icoon = Iconen.pdf) { Pdf.openWith(context, info.id) },
                        )
                    }
                }.size(42.dp).background(p.chip, CircleShape).semantics { contentDescription = "Opties" },
                contentAlignment = Alignment.Center,
            ) { Icoon(Iconen.more, 21.dp, p.tekst, 2f) }
        }
        key(info.id) { Paginas(info) }
    }
}

@Composable
private fun Paginas(info: PdfInfo) {
    val lijst = remember { LazyListState() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var links by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val breedte = constraints.maxWidth
        fun schuif(d: Offset) {
            links = (links - d.x).coerceIn(0f, breedte * (zoom - 1f))
            lijst.dispatchRawDelta(-d.y)
        }
        /** Zoomt om het punt [om], dat onder de vingers blijft staan. */
        fun naar(nieuw: Float, om: Offset) {
            val z = nieuw.coerceIn(1f, 5f)
            val f = z / zoom
            if (f == 1f) return
            zoom = z
            links = ((links + om.x) * f - om.x).coerceIn(0f, breedte * (z - 1f))
            lijst.requestScrollToItem(lijst.firstVisibleItemIndex, ((lijst.firstVisibleItemScrollOffset + om.y) * f - om.y).roundToInt().coerceAtLeast(0))
        }
        LazyColumn(
            Modifier.fillMaxSize().vervaag(lijst).pointerInput(info.id) {
                var uitrol: Job? = null
                var vorigeTik = 0L
                var vorigePlek = Offset.Zero
                awaitEachGesture {
                    val eerste = awaitFirstDown(requireUnconsumed = false)
                    uitrol?.cancel()
                    val snelheid = VelocityTracker()
                    var weg = Offset.Zero
                    var sleept = false
                    var geknepen = false
                    var laatste = eerste.uptimeMillis
                    while (true) {
                        val e = awaitPointerEvent()
                        laatste = e.changes[0].uptimeMillis
                        val z = e.calculateZoom()
                        val pan = e.calculatePan()
                        weg += pan
                        if (e.changes.count { it.pressed } > 1) { geknepen = true; sleept = true; snelheid.resetTracking() }
                        else e.changes.firstOrNull { it.pressed }?.let { snelheid.addPosition(it.uptimeMillis, it.position) }
                        if (!sleept && weg.getDistance() > viewConfiguration.touchSlop) sleept = true
                        if (sleept) {
                            if (z != 1f) naar(zoom * z, e.calculateCentroid())
                            schuif(pan)
                            e.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                        if (e.changes.none { it.pressed }) break
                    }
                    if (!sleept) {
                        if (laatste - vorigeTik < 320 && (eerste.position - vorigePlek).getDistance() < 60.dp.toPx()) {
                            naar(if (zoom > 1.2f) 1f else 2.4f, eerste.position)
                            vorigeTik = 0
                        } else { vorigeTik = laatste; vorigePlek = eerste.position }
                    } else if (!geknepen) {
                        val v = snelheid.calculateVelocity()
                        uitrol = scope.launch {
                            coroutineScope {
                                launch { var na = 0f; AnimationState(0f, v.y).animateDecay(splineBasedDecay(this@pointerInput)) { schuif(Offset(0f, value - na)); na = value } }
                                launch { var na = 0f; AnimationState(0f, v.x).animateDecay(splineBasedDecay(this@pointerInput)) { schuif(Offset(value - na, 0f)); na = value } }
                            }
                        }
                    }
                }
            },
            lijst,
            contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp),
            userScrollEnabled = false,
        ) {
            items(info.hoogtes.size) { i ->
                val b = (breedte * zoom)
                val scherpte = if (zoom > 1.6f) 2 else 1
                val plaatje by produceState<Bitmap?>(null, i, scherpte, breedte) { value = withContext(Dispatchers.IO) { Pdf.pagina(info.id, i, (breedte * scherpte).coerceAtMost(2600)) } ?: value }
                val d = androidx.compose.ui.platform.LocalDensity.current
                Box(
                    Modifier.offset { IntOffset(-links.roundToInt(), 0) }.wrapContentWidth(Alignment.Start, unbounded = true)
                        .requiredSize(with(d) { b.toDp() }, with(d) { (b * info.hoogtes[i]).toDp() } + 10.dp).padding(horizontal = 8.dp, vertical = 5.dp).background(Color.White, RoundedCornerShape(4.dp)),
                ) { plaatje?.let { Image(it.asImageBitmap(), "Pagina ${i + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
            }
        }
    }
}
