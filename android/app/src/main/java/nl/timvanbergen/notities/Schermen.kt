package nl.timvanbergen.notities

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import nl.timvanbergen.notities.ui.*

const val BRONCODE = "https://github.com/timmmmmmmmn/notities"

@Composable
fun Hoofdscherm(stand: Notitiestand, bijwerken: () -> Unit) {
    val p = LocalPalet.current
    val rooster = rememberLazyStaggeredGridState()
    BoxWithConstraints(Modifier.fillMaxSize().background(p.bg)) {
        // Genoeg ruimte (tablet, uitgeklapt, liggend): de lijst links, de notitie rechts.
        val breed = maxWidth >= 720.dp
        val lijstbreedte = (maxWidth * .4f).coerceIn(340.dp, 440.dp)
        BackHandler(stand.overzicht != Overzicht.Notities) { stand.kies(Overzicht.Notities) }
        BackHandler(stand.label != null) { stand.label = null }
        BackHandler(stand.zoek.isNotEmpty()) { stand.zoek = "" }
        BackHandler(stand.openId != null) { stand.sluitNotitie() }

        val lijst = @Composable { m: Modifier ->
            Box(m) {
                Lijst(stand, rooster, breed)
                Navigatie(stand, rooster, bijwerken, Modifier.align(Alignment.BottomCenter))
            }
        }
        if (breed) Row(Modifier.fillMaxSize()) {
            lijst(Modifier.width(lijstbreedte).fillMaxHeight())
            Box(Modifier.width(1.dp).fillMaxHeight().background(p.lijn))
            AnimatedContent(stand.openId, Modifier.weight(1f).fillMaxHeight(), transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) }, label = "notitie") { id ->
                if (id == null) Leeg(stand) else key(id) { Editor(stand, id, smal = false) }
            }
        } else {
            lijst(Modifier.fillMaxSize())
            AnimatedContent(
                stand.openId, Modifier.fillMaxSize(),
                transitionSpec = {
                    val t = tween<androidx.compose.ui.unit.IntOffset>(260, easing = FastOutSlowInEasing)
                    if (targetState != null) (slideInHorizontally(t) { it / 4 } + fadeIn(tween(200))) togetherWith fadeOut(tween(200))
                    else fadeIn(tween(1)) togetherWith (slideOutHorizontally(t) { it / 4 } + fadeOut(tween(180)))
                }, label = "notitie",
            ) { id -> if (id != null) Editor(stand, id, smal = true) else Spacer(Modifier) }
        }
    }
}

@Composable
private fun Leeg(stand: Notitiestand) {
    val p = LocalPalet.current
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).background(p.accentZacht, RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) { Icoon(Iconen.note, 32.dp, p.accentInkt) }
        Tekst("Kies een notitie, of begin een nieuwe.", 17, p.stil, uitlijnen = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Knop("Nieuwe notitie", Soort.Vol) { stand.nieuw(false) }
            Knop("Nieuwe lijst") { stand.nieuw(true) }
        }
    }
}

// ---------- Navigatie ----------

@Composable
private fun Navigatie(stand: Notitiestand, rooster: LazyStaggeredGridState, bijwerken: () -> Unit, modifier: Modifier) {
    val menu = LocalMenu.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    Balk(
        listOf(Tab("notities", "Notities", Iconen.note), Tab("lijsten", "Lijsten", Iconen.list), Tab("gepland", "Gepland", Iconen.bell), Tab("meer", "Meer", Iconen.more)),
        when (stand.overzicht) { Overzicht.Notities -> "notities"; Overzicht.Lijsten -> "lijsten"; Overzicht.Gepland -> "gepland"; else -> "meer" },
        if (stand.overzicht == Overzicht.Lijsten) "Nieuwe lijst" else "Nieuwe notitie",
        { id, plek ->
            focus.clearFocus()
            val naar = when (id) { "notities" -> Overzicht.Notities; "lijsten" -> Overzicht.Lijsten; "gepland" -> Overzicht.Gepland; else -> null }
            when {
                naar == null -> menu.open(plek) { meer(stand, context, bijwerken) }
                // Nog een tik op hetzelfde tabblad: naar boven.
                naar == stand.overzicht -> scope.launch { rooster.animateScrollToItem(0) }
                else -> { stand.kies(naar); scope.launch { rooster.scrollToItem(0) } }
            }
        },
        { focus.clearFocus(); stand.nieuw() },
        modifier,
    )
}

private fun meer(stand: Notitiestand, context: Context, bijwerken: () -> Unit): List<Rij> {
    fun aantal(n: Int) = if (n == 0) "Leeg" else "$n ${if (n == 1) "notitie" else "notities"}"
    val alle = stand.notities.values
    fun over(o: Overzicht, icoon: String, n: Int) = Rij(o.name, o.titel, aantal(n), icoon) { stand.kies(o) }
    return listOf(
        Rij("dag", "Dagnotitie van vandaag", icoon = Iconen.calendar) { stand.dagnotitie() },
        Rij("lijst", "Nieuwe lijst", icoon = Iconen.list) { stand.nieuw(true) },
        streepRij(),
        over(Overzicht.Gedeeld, Iconen.person, alle.count { it.leeft && (it.vanAnder || it.gedeeld > 0) }),
        over(Overzicht.Archief, Iconen.archive, alle.count { it.leeft && it.archief != null }),
        over(Overzicht.Prullenbak, Iconen.trash, alle.count { !it.gewist && it.weg != null }),
        Rij("labels", "Labels beheren", icoon = Iconen.tag) { stand.blad = Blad.LabelsBeheren },
        streepRij(),
        Rij("sync", "Nu synchroniseren", stand.staat(), Iconen.sync) { stand.stuur() },
        Rij("alles", "Alles delen als tekst", "Markdown", Iconen.download) { deelAlles(context, stand) },
        Rij("instellingen", "Instellingen", stand.ik?.naam, Iconen.person) { stand.blad = Blad.Instellingen },
        Rij("update", "Zoeken naar updates", "Versie ${BuildConfig.VERSION_NAME}", Iconen.sync) { bijwerken() },
        Rij("code", "Broncode", "GitHub", Iconen.code) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BRONCODE))) } },
    )
}

// ---------- Overzicht ----------

@Composable
private fun Lijst(stand: Notitiestand, rooster: LazyStaggeredGridState, breed: Boolean) {
    val p = LocalPalet.current
    val notities = stand.zichtbaar
    val zoek = stand.zoek.trim()
    val sys = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    LaunchedEffect(zoek, stand.label, stand.volgorde) { rooster.scrollToItem(0) }
    Box(Modifier.fillMaxSize().windowInsetsPadding(sys.only(if (breed) WindowInsetsSides.Start else WindowInsetsSides.Horizontal))) {
        val boven = sys.asPaddingValues().calculateTopPadding()
        LazyVerticalStaggeredGrid(
            if (stand.kaarten) StaggeredGridCells.Adaptive(158.dp) else StaggeredGridCells.Adaptive(if (breed) 300.dp else 340.dp),
            Modifier.fillMaxSize().imePadding(),
            state = rooster,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = boven, bottom = balkRuimte()),
            verticalItemSpacing = if (stand.kaarten) 10.dp else 6.dp,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val vol = StaggeredGridItemSpan.FullLine
            item("kop", span = vol) { Kop(stand) }
            item("zoek", span = vol) { Zoekveld(stand) }
            if (stand.labels.isNotEmpty() && stand.overzicht != Overzicht.Prullenbak) item("labels", span = vol) { Labelrij(stand) }
            if (stand.overzicht == Overzicht.Prullenbak || stand.overzicht == Overzicht.Archief) item("uitleg", span = vol) { Uitleg(stand, notities.isNotEmpty()) }

            fun groep(titel: String?, lijst: List<Notitie>) {
                if (lijst.isEmpty()) return
                if (titel != null) item("kop-$titel", span = vol) { Kopje(titel, Modifier.animateItem().padding(start = 2.dp, top = 8.dp)) }
                items(lijst, key = { it.id }) { n ->
                    val m = Modifier.animateItem()
                    if (stand.kaarten) Kaart(stand, n, zoek, breed, m) else Regel(stand, n, zoek, breed, m)
                }
            }
            when {
                notities.isEmpty() -> item("leeg", span = vol) { Niets(stand, zoek) }
                stand.overzicht == Overzicht.Gepland -> {
                    groep("Verlopen", notities.filter { (it.herinner ?: Long.MAX_VALUE) < stand.nu })
                    groep("Gepland", notities.filter { (it.herinner ?: Long.MAX_VALUE) >= stand.nu })
                }
                stand.overzicht != Overzicht.Prullenbak && stand.overzicht != Overzicht.Archief && notities.any { it.vast } && notities.any { !it.vast } -> {
                    groep("Vastgepind", notities.filter { it.vast })
                    groep("Overige", notities.filter { !it.vast })
                }
                else -> groep(null, notities)
            }
        }
        // De lijst schuift onder de statusbalk weg.
        Box(Modifier.fillMaxWidth().height(boven + 10.dp).background(Brush.verticalGradient(.6f to p.bg, 1f to p.bg.copy(alpha = 0f))))
    }
}

@Composable
private fun Kop(stand: Notitiestand) {
    val p = LocalPalet.current
    val menu = LocalMenu.current
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            stand.label?.takeIf { stand.overzicht == Overzicht.Notities } ?: stand.overzicht.titel, Modifier.weight(1f),
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) }, label = "titel",
        ) { Tekst(it, 38, letters = Letters.groot, regels = 1, regel = 1.15f) }
        val stip by animateColorAsState(if (!stand.online) p.stil.copy(alpha = .5f) else if (stand.mislukt) p.waarschuwing else if (stand.bezig || stand.wachtenden > 0) p.accent.copy(alpha = .55f) else p.ok, label = "stip")
        Box(
            Modifier.druk(schaal = .9f) { stand.meldingen.toon(stand.staat()); stand.stuur() }.size(36.dp).semantics { contentDescription = stand.staat() },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(9.dp).background(stip, CircleShape)) }
        Box(
            Modifier.menuKnop(label = "Weergave en sorteren") { plek ->
                menu.open(plek) {
                    listOf(
                        kopRij("Weergave"),
                        Rij("kaarten", "Kaarten", icoon = Iconen.grid, vink = stand.kaarten) { stand.zetKaarten(true) },
                        Rij("rijen", "Lijst", icoon = Iconen.rows, vink = !stand.kaarten) { stand.zetKaarten(false) },
                        kopRij("Sorteren"),
                    ) + Volgorde.entries.map { v -> Rij(v.id, v.titel, vink = stand.volgorde == v) { stand.zetVolgorde(v) } }
                }
            }.size(42.dp).background(p.chip, CircleShape).semantics { contentDescription = "Weergave en sorteren" },
            contentAlignment = Alignment.Center,
        ) { Icoon(Iconen.sort, 20.dp, p.tekst2, 2f) }
    }
}

@Composable
private fun Zoekveld(stand: Notitiestand) {
    val p = LocalPalet.current
    val focus = LocalFocusManager.current
    var bezig by remember { mutableStateOf(false) }
    // Opent er een notitie (ook via Delen of een melding), dan hoort het toetsenbord niet meer bij het zoeken.
    LaunchedEffect(stand.openId) { if (stand.openId != null && bezig) focus.clearFocus() }
    // Het veld houdt zijn eigen tekst bij en de lijst volgt een tel later. Anders wacht elke letter op het
    // opnieuw indelen van alle kaarten, en valt er bij snel typen wel eens een weg.
    var tekst by remember { mutableStateOf(TextFieldValue(stand.zoek, TextRange(stand.zoek.length))) }
    var gemeld by remember { mutableStateOf(stand.zoek) }
    // Van buitenaf gewist (terugknop, uitloggen)?
    LaunchedEffect(stand.zoek) { if (stand.zoek != gemeld) { gemeld = stand.zoek; tekst = TextFieldValue(stand.zoek, TextRange(stand.zoek.length)) } }
    LaunchedEffect(tekst.text) { if (tekst.text != stand.zoek) { delay(90); gemeld = tekst.text; stand.zoek = tekst.text } }
    BasicTextField(
        tekst, { tekst = it },
        Modifier.fillMaxWidth().onFocusChanged { bezig = it.isFocused }.semantics { contentDescription = "Zoeken in notities" },
        singleLine = true,
        textStyle = stijl(16),
        cursorBrush = SolidColor(p.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions { focus.clearFocus() },
        decorationBox = { binnen ->
            Row(
                Modifier.background(p.vlak, RoundedCornerShape(16.dp)).border(1.dp, p.lijn, RoundedCornerShape(16.dp)).heightIn(min = 48.dp).padding(start = 14.dp, end = 4.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                Icoon(Iconen.search, 19.dp, p.stil, 2f)
                Box(Modifier.weight(1f)) {
                    if (tekst.text.isEmpty()) Tekst("Zoeken in je notities", 16, p.stil, regels = 1)
                    binnen()
                }
                if (tekst.text.isNotEmpty()) Box(Modifier.druk(schaal = .9f) { tekst = TextFieldValue(""); gemeld = ""; stand.zoek = "" }.size(40.dp).semantics { contentDescription = "Zoeken wissen" }, contentAlignment = Alignment.Center) { Icoon(Iconen.close, 17.dp, p.stil, 2.2f) }
            }
        },
    )
}

@Composable
private fun Labelrij(stand: Notitiestand) {
    val p = LocalPalet.current
    // Verdwenen label (weggehaald of hernoemd op een ander toestel): weer alles tonen.
    LaunchedEffect(stand.labels) { if (stand.label != null && stand.label !in stand.labels) stand.label = null }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
        (listOf<String?>(null) + stand.labels).forEach { l ->
            val aan = stand.label == l
            val vul by animateColorAsState(if (aan) p.tekst else p.chip, label = "chip")
            Row(
                Modifier.druk(schaal = .95f) { stand.label = if (aan) null else l }.background(vul, CircleShape).heightIn(min = 36.dp).padding(horizontal = 14.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                val kleur = if (aan) p.bg else p.tekst2
                if (l != null) Icoon(Iconen.tag, 15.dp, kleur, 2f)
                Tekst(l ?: "Alles", 14, kleur, FontWeight.SemiBold, regels = 1)
            }
        }
    }
}

@Composable
private fun Uitleg(stand: Notitiestand, gevuld: Boolean) {
    val p = LocalPalet.current
    Column(Modifier.fillMaxWidth().background(p.chip, RoundedCornerShape(16.dp)).padding(14.dp), Arrangement.spacedBy(10.dp)) {
        val prullenbak = stand.overzicht == Overzicht.Prullenbak
        Tekst(if (prullenbak) "Notities hier worden na $PRULLENBAK_DAGEN dagen definitief verwijderd." else "Gearchiveerde notities staan niet in je overzicht, maar je vindt ze wel met zoeken.", 14, p.tekst2)
        if (prullenbak && gevuld) ZekerKnop("Prullenbak legen", klein = true, vraag = "Zeker weten? Tik nog een keer") { stand.leegPrullenbak() }
    }
}

@Composable
private fun Niets(stand: Notitiestand, zoek: String) {
    val p = LocalPalet.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 56.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        Icoon(when (stand.overzicht) { Overzicht.Gepland -> Iconen.bell; Overzicht.Prullenbak -> Iconen.trash; Overzicht.Lijsten -> Iconen.list; else -> if (zoek.isEmpty()) Iconen.note else Iconen.search }, 38.dp, p.stil.copy(alpha = .6f), 1.4f)
        Tekst(
            when {
                zoek.isNotEmpty() -> "Niets gevonden voor “$zoek”."
                stand.label != null -> "Nog niets met het label “${stand.label}”."
                else -> when (stand.overzicht) {
                    Overzicht.Prullenbak -> "De prullenbak is leeg."
                    Overzicht.Archief -> "Nog niets gearchiveerd."
                    Overzicht.Gepland -> "Geen herinneringen. Tik in een notitie op het belletje om er een te zetten."
                    Overzicht.Lijsten -> "Nog geen lijsten. Maak er een met de plusknop."
                    Overzicht.Gedeeld -> "Nog niets gedeeld. Open een notitie en kies in het menu “Delen met…”."
                    Overzicht.Notities -> "Nog geen notities. Maak je eerste met de plusknop."
                }
            }, 16, p.stil, uitlijnen = TextAlign.Center,
        )
    }
}

/** De gezochte tekst krijgt een kleurtje. */
@Composable
private fun oplichten(tekst: String, zoek: String): AnnotatedString {
    val i = if (zoek.isEmpty()) -1 else plat(tekst).indexOf(plat(zoek))
    if (i < 0 || i >= tekst.length) return AnnotatedString(tekst)
    val p = LocalPalet.current
    return buildAnnotatedString {
        append(tekst)
        addStyle(SpanStyle(background = p.accent.copy(alpha = .22f), color = p.accentInkt), i, (i + zoek.length).coerceAtMost(tekst.length))
    }
}

/** Tik opent de notitie, lang indrukken geeft het menu, dat uit de kaart groeit. */
@Composable
private fun Modifier.notitieKnop(stand: Notitiestand, n: Notitie): Modifier {
    val menu = LocalMenu.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var plek by remember { mutableStateOf(Rect.Zero) }
    return onGloballyPositioned { plek = it.boundsInWindow() }.druk(schaal = .975f, lang = { focus.clearFocus(); val van = plek; menu.open(van) { notitiemenu(stand, n.id, context, menu, van) } }) {
        focus.clearFocus()
        stand.openNotitie(n.id)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Kaart(stand: Notitiestand, n: Notitie, zoek: String, breed: Boolean, modifier: Modifier) {
    val p = LocalPalet.current
    val aan = breed && n.id == stand.openId
    val vul by animateColorAsState(p.papier(n.kleur), label = "papier")
    val rand by animateColorAsState(if (aan) p.accent else p.lijn, label = "rand")
    val vorm = RoundedCornerShape(20.dp)
    Column(
        modifier.fillMaxWidth().notitieKnop(stand, n).background(vul, vorm).border(if (aan) 2.dp else 1.dp, rand, vorm).padding(14.dp, 12.dp, 14.dp, 13.dp),
        Arrangement.spacedBy(5.dp),
    ) {
        val regels = remember(n.tekst, n.lijst) { if (n.lijst) items(n.tekst).filter { it.tekst.isNotBlank() } else emptyList() }
        val tekst = remember(n.tekst, n.lijst, zoek) {
            val q = plat(zoek)
            // Zoeken in de tekst zonder opmaaktekens, zodat je die ook niet in het fragment ziet.
            val schoon = if (q.isEmpty() || plat(n.titel).contains(q)) "" else (if (n.lijst) n.tekst.replace(Regex("\\[[ x]] "), "") else kaal(n.tekst)).trim()
            val i = if (schoon.isEmpty()) -1 else plat(schoon).indexOf(q)
            if (i >= 0) (if (i > 40) "…" else "") + schoon.drop((i - 40).coerceAtLeast(0)).take(160)
            else if (n.lijst) null else kaal(n.tekst.take(1200)).trim().take(600)
        }
        val leeg = tekst.isNullOrEmpty() && regels.isEmpty()
        val pin = n.vast && stand.overzicht != Overzicht.Archief
        val metTitel = n.titel.isNotBlank() || n.lijst || leeg
        Row {
            if (metTitel) BasicText(oplichten(n.naam, zoek), Modifier.weight(1f), stijl(19, if (n.titel.isBlank()) p.stil else p.tekst, letters = Letters.groot, regel = 1.25f), maxLines = 4, overflow = TextOverflow.Ellipsis)
            else BasicText(oplichten(tekst.orEmpty(), zoek), Modifier.weight(1f), stijl(15, p.tekst2, regel = 1.42f), maxLines = 9, overflow = TextOverflow.Ellipsis)
            if (pin) Icoon(Iconen.pin, 16.dp, p.accent, 2f, Modifier.padding(start = 6.dp, top = 3.dp))
        }
        if (metTitel && !tekst.isNullOrEmpty()) BasicText(oplichten(tekst, zoek), Modifier, stijl(15, p.tekst2, regel = 1.42f), maxLines = 8, overflow = TextOverflow.Ellipsis)
        else if (n.lijst && tekst == null) {
            val toon = (regels.filter { !it.klaar } + regels.filter { it.klaar }).take(7)
            toon.forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val k = if (r.klaar) p.stil.copy(alpha = .7f) else p.tekst2
                    Box(Modifier.padding(top = 5.dp).size(11.dp).border(1.5.dp, k, RoundedCornerShape(3.5.dp)).background(if (r.klaar) k else Color.Transparent, RoundedCornerShape(3.5.dp)))
                    Tekst(r.tekst, 15, k, regels = 2, streep = if (r.klaar) TextDecoration.LineThrough else null)
                }
            }
            if (regels.size > toon.size) Tekst("+ ${regels.size - toon.size} meer", 13, p.stil)
            if (regels.isEmpty()) Tekst("Lege lijst", 13, p.stil)
            else if (regels.any { it.klaar }) Voortgang(regels.count { it.klaar } / regels.size.toFloat(), Modifier.padding(top = 4.dp))
        }
        val archief = n.archief != null && stand.overzicht != Overzicht.Archief
        if (n.herinner != null || n.vanAnder || n.gedeeld > 0 || n.labels.isNotEmpty() || archief) FlowRow(
            Modifier.padding(top = 4.dp), Arrangement.spacedBy(5.dp), Arrangement.spacedBy(5.dp),
        ) {
            Herinnerlabel(stand, n)
            if (n.vanAnder) Labeltje("Van ${n.eigenaar.orEmpty().substringBefore(' ')}", Iconen.person, p.accentZacht, p.accentInkt)
            else if (n.gedeeld > 0) Labeltje("Gedeeld", Iconen.person, p.accentZacht, p.accentInkt)
            n.labels.forEach { Labeltje(it) }
            if (archief) Labeltje("Archief", Iconen.archive)
        }
    }
}

@Composable
private fun Herinnerlabel(stand: Notitiestand, n: Notitie) {
    val p = LocalPalet.current
    val om = n.herinner ?: return
    val laat = om < stand.nu
    Labeltje(straks(om), Iconen.bell, if (laat) p.accent else p.accentZacht, if (laat) p.opInkt else p.accentInkt)
}

@Composable
fun Labeltje(tekst: String, icoon: String? = null, vul: Color = LocalPalet.current.chip, kleur: Color = LocalPalet.current.tekst2, groot: Boolean = false, modifier: Modifier = Modifier) = Row(
    modifier.background(vul, CircleShape).padding(horizontal = if (groot) 11.dp else 8.dp, vertical = if (groot) 6.dp else 2.dp),
    Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    if (icoon != null) Icoon(icoon, if (groot) 14.dp else 12.dp, kleur, 2.2f)
    Tekst(tekst, if (groot) 14 else 12, kleur, FontWeight.SemiBold, regels = 1)
}

@Composable
fun Voortgang(deel: Float, modifier: Modifier = Modifier) {
    val p = LocalPalet.current
    val d by androidx.compose.animation.core.animateFloatAsState(deel, tween(300), label = "voortgang")
    Box(modifier.fillMaxWidth().height(4.dp).background(p.chip, CircleShape)) { Box(Modifier.fillMaxWidth(d.coerceIn(0f, 1f)).fillMaxHeight().background(p.accent, CircleShape)) }
}

@Composable
private fun Regel(stand: Notitiestand, n: Notitie, zoek: String, breed: Boolean, modifier: Modifier) {
    val p = LocalPalet.current
    val vorm = RoundedCornerShape(16.dp)
    val aan = breed && n.id == stand.openId
    Row(
        modifier.fillMaxWidth().notitieKnop(stand, n).background(if (n.kleur.isEmpty()) p.vlak else p.papier(n.kleur), vorm).border(if (aan) 2.dp else 1.dp, if (aan) p.accent else p.lijn, vorm).padding(14.dp, 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
            BasicText(oplichten(n.naam, zoek), Modifier, stijl(16, dikte = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val voor = remember(n.tekst, n.lijst) { n.voorproef() }
            BasicText(oplichten(voor, zoek), Modifier, stijl(14, p.stil), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (n.vast && stand.overzicht != Overzicht.Archief) Icoon(Iconen.pin, 15.dp, p.accent, 2f)
        if (stand.overzicht == Overzicht.Gepland) Herinnerlabel(stand, n)
        else Tekst(wanneer(if (stand.overzicht == Overzicht.Prullenbak) n.weg ?: n.bewerkt else n.bewerkt), 13, p.stil, regels = 1)
    }
}

// ---------- Menu van een notitie ----------

fun notitiemenu(stand: Notitiestand, id: String, context: Context, menu: Menu, plek: Rect): List<Rij> {
    val n = stand.notities[id] ?: return emptyList()
    val open = stand.openId == id
    if (n.weg != null) return listOf(
        Rij("terug", "Terugzetten", icoon = Iconen.history) { stand.zetTerug(n) },
        Rij("wis", "Definitief verwijderen", icoon = Iconen.trash, gevaar = true) {
            stand.meldingen.toon("“${n.naam.take(40)}” definitief verwijderen?", "Verwijderen") { stand.definitief(n) }
        },
    )
    val klaar = open && n.lijst && !n.alleenLezen && items(n.tekst).any { it.klaar }
    return listOfNotNull(
        if (open) null else Rij("vast", if (n.vast) "Losmaken" else "Vastpinnen", icoon = Iconen.pin) { stand.vast(n) },
        Rij("kleur", "Kleur", notitiekleur(n.kleur).naam, Iconen.palette) {
            menu.open(plek) { Notitiekleuren.map { k -> Rij("k-${k.id}", k.naam, kleur = k.vol, vink = stand.notities[id]?.kleur == k.id) { stand.wijzig(id) { it.copy(kleur = k.id) } } } }
        },
        Rij("labels", "Labels", n.labels.joinToString(", ").ifEmpty { "Geen" }, Iconen.tag) { stand.blad = Blad.Labels(id) },
        Rij("bel", if (n.herinner != null) "Herinnering wijzigen" else "Herinnering", n.herinner?.let { straks(it) }, Iconen.bell) { stand.blad = Blad.Herinnering(id) },
        if (n.vanAnder) Rij("van", "Gedeeld door ${n.eigenaar}", if (n.magSchrijven) "Jullie kunnen allebei bewerken" else "Alleen lezen", Iconen.person, uit = true)
        else Rij("met", "Delen met…", if (n.gedeeld > 0) "Gedeeld met ${n.gedeeld}" else null, Iconen.person) { stand.blad = Blad.Delen(id) },
        streepRij(),
        if (open && !n.alleenLezen) Rij("om", if (n.lijst) "Omzetten naar tekst" else "Omzetten naar lijst", icoon = if (n.lijst) Iconen.pencil else Iconen.list) { stand.omzetten(stand.notities[id] ?: n) } else null,
        if (klaar) Rij("open", "Alles weer openzetten", icoon = Iconen.check) { stand.wijzig(id, true) { it.copy(tekst = items(it.tekst).map { i -> i.copy(klaar = false) }.alsTekst()) } } else null,
        if (klaar) Rij("wissen", "Afgevinkte items wissen", icoon = Iconen.trash) {
            val voor = stand.notities[id]?.tekst ?: return@Rij
            stand.wijzig(id, true) { it.copy(tekst = items(it.tekst).filter { i -> !i.klaar }.alsTekst()) }
            stand.meldingen.toon("Afgevinkte items gewist", "Ongedaan maken") { stand.wijzig(id, true) { it.copy(tekst = voor) } }
        } else null,
        Rij("kopie", "Kopie maken", icoon = Iconen.copy) { stand.kopie(stand.notities[id] ?: n) },
        Rij("deel", "Delen", icoon = Iconen.share) { deel(context, n.naam, (stand.notities[id] ?: n).deeltekst()) },
        Rij("versies", "Eerdere versies", icoon = Iconen.history) { stand.blad = Blad.Versies(id) },
        streepRij(),
        Rij("archief", if (n.archief != null) "Terug naar notities" else "Archiveren", icoon = Iconen.archive) { stand.archiveer(n, n.archief == null) },
        Rij("weg", if (n.vanAnder) "Weghalen uit mijn notities" else "Naar prullenbak", icoon = Iconen.trash, gevaar = true) { stand.naarPrullenbak(stand.notities[id] ?: n) },
    )
}
