package nl.timvanbergen.notities

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import nl.timvanbergen.notities.ui.*

/** Eén notitie op het scherm. [smal]: over de hele breedte, met een terugknop. */
@Composable
fun Editor(stand: Notitiestand, id: String, smal: Boolean) {
    // Tijdens het wegschuiven kan de notitie al weg zijn; dan blijft de laatste versie nog even staan.
    var vorige by remember { mutableStateOf<Notitie?>(null) }
    val n = stand.notities[id]?.takeIf { !it.gewist } ?: vorige ?: return
    SideEffect { vorige = n }
    val p = LocalPalet.current
    val d = notitieduo(n.kleur) ?: Duo(p.bg, p.bg)
    val ka by animateColorAsState(d.a, label = "kleur a")
    val kb by animateColorAsState(d.b, label = "kleur b")
    val leest = !n.lijst && (id in stand.lezen || n.alleenLezen)
    val sys = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val veld = remember { Tekstveld() }
    Column(
        Modifier.fillMaxSize().background(p.bg).hemel(ka, kb, 420.dp, p.donker).clickable(remember { MutableInteractionSource() }, null) {}
            .windowInsetsPadding(sys.only((if (smal) WindowInsetsSides.Horizontal else WindowInsetsSides.End) + WindowInsetsSides.Top)).imePadding(),
    ) {
        Bovenbalk(stand, n, smal)
        Strook(stand, n)
        Box(Modifier.weight(1f)) {
            if (n.lijst) Lijstinhoud(stand, n, veld) else Tekstinhoud(stand, n, leest, veld)
            if (!n.lijst && !n.alleenLezen) Opmaakbalk(leest, Modifier.align(Alignment.BottomCenter), { stand.leesstand(id, !leest); if (leest) stand.scherpOp = Notitiestand.Scherp.Eind }) { veld.maakOp(it) }
        }
    }
}

@Composable
private fun Bovenbalk(stand: Notitiestand, n: Notitie, smal: Boolean) {
    val p = LocalPalet.current
    val focus = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (smal) RondeKnop(Iconen.back, "Terug", maat = 44.dp) { focus.clearFocus(); stand.sluitNotitie() }
        Spacer(Modifier.weight(1f))
        if (n.weg == null) {
            val om = n.herinner
            val laat = om != null && om < stand.nu
            val vul = if (om == null) p.chip else if (laat) p.accent else p.accentZacht
            val kleur = if (om == null) p.tekst else if (laat) Color.White else p.accentInkt
            Row(
                Modifier.druk(schaal = .94f) { focus.clearFocus(); stand.blad = Blad.Herinnering(n.id) }.background(vul, CircleShape).height(44.dp).padding(horizontal = 12.dp)
                    .semantics { contentDescription = if (om == null) "Herinnering zetten" else "Herinnering ${straks(om)}" },
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                Icoon(Iconen.bell, 20.dp, kleur, 2f)
                if (om != null) Tekst(straks(om), 13, kleur, FontWeight.SemiBold, regels = 1, modifier = Modifier.widthIn(max = 150.dp))
            }
            RondeKnop(Iconen.pin, if (n.vast) "Losmaken" else "Vastpinnen", maat = 44.dp, vul = if (n.vast) p.accentZacht else p.chip, kleur = if (n.vast) p.accentInkt else p.tekst) { stand.vast(n) }
        }
        RondeKnop(Iconen.more, "Opties", maat = 44.dp) { focus.clearFocus(); stand.blad = Blad.Opties(n.id) }
    }
}

/** Wanneer hij is bewerkt en hoe lang hij is. */
fun overNotitie(n: Notitie): String {
    val over = if (n.lijst) items(n.tekst).filter { it.tekst.isNotBlank() }.let { i -> "${i.count { it.klaar }} van ${i.size} klaar" }
    else woorden(n.tekst).let { w -> "$w ${if (w == 1) "woord" else "woorden"}" + if (w > 200) " · ${(w + 219) / 220} min lezen" else "" }
    return (if (n.bewerkt == n.gemaakt) "Gemaakt " else "Bewerkt ") + wanneer(n.bewerkt, true) + " · " + over
}

/** Waarom deze notitie anders is: prullenbak, archief of alleen meelezen. */
@Composable
private fun Strook(stand: Notitiestand, n: Notitie) {
    val p = LocalPalet.current
    if (n.weg == null && n.archief == null && !n.alleenLezen) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().background(p.vlak, RoundedCornerShape(20.dp)).padding(16.dp), Arrangement.spacedBy(10.dp)) {
        when {
            n.weg != null -> {
                Tekst("Deze notitie staat in de prullenbak.", 15)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Knop("Terugzetten", Soort.Zacht, klein = true) { stand.zetTerug(n) }
                    ZekerKnop("Definitief verwijderen", klein = true, vraag = "Nog een keer tikken") { stand.definitief(n) }
                }
            }
            n.alleenLezen -> {
                Tekst("Gedeeld door ${n.eigenaar}. Je kunt meelezen, maar niet bewerken.", 15)
                Knop("Kopie maken", Soort.Zacht, klein = true) { stand.kopie(n) }
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Tekst("Gearchiveerd.", 15, modifier = Modifier.weight(1f))
                Knop("Terug naar notities", Soort.Zacht, klein = true) { stand.archiveer(n, false) }
            }
        }
    }
}

/** De tekst van de notitie met cursor; de opmaakbalk werkt hierop. */
private class Tekstveld {
    var waarde by mutableStateOf(TextFieldValue(""))
    val scherp = FocusRequester()
    var opslaan: (String) -> Unit = {}

    fun zet(v: TextFieldValue) { val anders = v.text != waarde.text; waarde = v; if (anders) opslaan(v.text) }

    fun maakOp(soort: Opmaak) {
        val b = opmaken(waarde.text, waarde.selection.min, waarde.selection.max, soort)
        zet(TextFieldValue(b.tekst, TextRange(b.van, b.tot)))
        runCatching { scherp.requestFocus() }
    }
}

/** Titel en labels, boven tekst en lijst hetzelfde. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hoofd(stand: Notitiestand, n: Notitie, verder: () -> Unit) {
    val p = LocalPalet.current
    val focus = LocalFocusManager.current
    val scherp = remember { FocusRequester() }
    LaunchedEffect(stand.scherpOp) {
        if (stand.scherpOp == Notitiestand.Scherp.Titel) { runCatching { scherp.requestFocus() }; stand.scherpOp = null }
    }
    var veld by remember { mutableStateOf(TextFieldValue(n.titel, TextRange(n.titel.length))) }
    // Op een ander apparaat veranderd.
    if (veld.text != n.titel) veld = veld.copy(n.titel, TextRange(veld.selection.end.coerceAtMost(n.titel.length)), null)
    BasicTextField(
        veld, { v ->
            // Enter op een los toetsenbord.
            if (v.text.length == veld.text.length + 1 && v.text.getOrNull(v.selection.end - 1) == '\n') { verder(); return@BasicTextField }
            val t = v.text.replace('\n', ' ')
            if (t.length <= 300) { veld = if (t == v.text) v else v.copy(t); if (t != n.titel) stand.wijzig(n.id, true) { it.copy(titel = t) } }
        },
        Modifier.fillMaxWidth().focusRequester(scherp).semantics { contentDescription = "Titel" },
        readOnly = n.alleenLezen,
        textStyle = stijl(32, dikte = FontWeight.Bold, letters = Letters.groot, regel = 1.18f),
        cursorBrush = SolidColor(p.accent),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions { verder() },
        decorationBox = { binnen -> Box { if (n.titel.isEmpty()) Tekst("Titel", 32, p.stil.copy(alpha = .7f), FontWeight.Bold, letters = Letters.groot, regel = 1.18f); binnen() } },
    )
    if (n.weg == null) FlowRow(Modifier.padding(top = 10.dp, bottom = 16.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
        fun labels() { focus.clearFocus(); stand.blad = Blad.Labels(n.id) }
        if (n.vanAnder) Labeltje("Van ${n.eigenaar}", Iconen.person, p.accentZacht, p.accentInkt, true)
        else if (n.gedeeld > 0) Labeltje("Gedeeld met ${n.gedeeld}", Iconen.person, p.accentZacht, p.accentInkt, true, Modifier.druk { focus.clearFocus(); stand.blad = Blad.Delen(n.id) })
        n.labels.forEach { Labeltje(it, Iconen.tag, groot = true, modifier = Modifier.druk { labels() }) }
        Labeltje("Label", Iconen.plus, p.chip, p.stil, true, Modifier.druk { labels() })
        // Nog leeg: dan kun je er hier een lijst van maken, of weer gewone tekst.
        if (!n.alleenLezen && items(n.tekst).all { it.tekst.isBlank() })
            Labeltje(if (n.lijst) "Maak er tekst van" else "Maak er een lijst van", if (n.lijst) Iconen.pencil else Iconen.checkbox, p.chip, p.stil, true, Modifier.druk { stand.omzetten(n) })
    } else Spacer(Modifier.height(14.dp))
}

/** Regels worden op een breed scherm niet onleesbaar lang. */
private fun Modifier.kolom() = widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = 22.dp)

@Composable
private fun Tekstinhoud(stand: Notitiestand, n: Notitie, leest: Boolean, veld: Tekstveld) {
    val p = LocalPalet.current
    if (veld.waarde.text != n.tekst) veld.waarde = TextFieldValue(n.tekst, TextRange(veld.waarde.selection.end.coerceAtMost(n.tekst.length)))
    SideEffect { veld.opslaan = { t -> stand.wijzig(n.id, true) { it.copy(tekst = t) } } }
    val scroll = rememberScrollState()
    LaunchedEffect(stand.scherpOp, leest) {
        if (stand.scherpOp == Notitiestand.Scherp.Eind && !leest) {
            veld.waarde = veld.waarde.copy(selection = TextRange(veld.waarde.text.length))
            runCatching { veld.scherp.requestFocus() }
            stand.scherpOp = null
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hoogte = maxHeight
        Column(Modifier.fillMaxSize().vervaag(scroll, onder = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 72.dp).verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.kolom().padding(top = 8.dp)) {
                Hoofd(stand, n) {
                    if (leest) stand.leesstand(n.id, false)
                    veld.waarde = veld.waarde.copy(selection = TextRange(0))
                    runCatching { veld.scherp.requestFocus() }
                }
                val onder = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 84.dp
                if (leest) Leesweergave(n.tekst, Modifier.padding(bottom = onder), if (n.alleenLezen) null else { i, aan ->
                    stand.wijzig(n.id, true) { nu ->
                        val r = nu.tekst.split('\n').toMutableList()
                        if (i in r.indices) r[i] = r[i].replaceFirst(Regex("\\[( |x|X)]"), if (aan) "[x]" else "[ ]")
                        nu.copy(tekst = r.joinToString("\n"))
                    }
                })
                else BasicTextField(
                    veld.waarde, { v ->
                        val oud = veld.waarde
                        // Precies één nieuwe regel erbij getypt: opsommingen en nummering gaan door.
                        val door = if (v.text.length == oud.text.length + 1 && v.selection.collapsed && oud.selection.collapsed && v.selection.end == oud.selection.end + 1) regelDoor(v.text, v.selection.end) else null
                        veld.zet(if (door != null) TextFieldValue(door.tekst, TextRange(door.van, door.tot)) else v)
                    },
                    // Ook onder de tekst tikken zet de cursor erin; de opmaakbalk mag niets bedekken.
                    Modifier.fillMaxWidth().focusRequester(veld.scherp).semantics { contentDescription = "Notitie" },
                    textStyle = stijl(18, regel = 1.6f),
                    cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                    decorationBox = { binnen ->
                        Box(Modifier.heightIn(min = hoogte * .7f).padding(bottom = onder)) {
                            if (n.tekst.isEmpty()) Tekst("Begin met typen…", 18, p.stil.copy(alpha = .8f), regel = 1.6f)
                            binnen()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun Opmaakbalk(leest: Boolean, modifier: Modifier, wissel: () -> Unit, maakOp: (Opmaak) -> Unit) {
    val p = LocalPalet.current
    val onder = (WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() - WindowInsets.ime.asPaddingValues().calculateBottomPadding()).coerceAtLeast(0.dp)
    Row(modifier.padding(start = 12.dp, end = 12.dp, bottom = onder + 10.dp).widthIn(max = 460.dp).height(54.dp).glasplaat(p.donker).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(!leest, Modifier.weight(1f, false)) {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                listOf(Opmaak.Vet to Iconen.bold, Opmaak.Schuin to Iconen.italic, Opmaak.Kop to Iconen.heading, Opmaak.Punt to Iconen.bullet, Opmaak.Vakje to Iconen.checkbox, Opmaak.Citaat to Iconen.quote, Opmaak.Link to Iconen.link).forEach { (o, icoon) ->
                    // Zonder focus te pakken, zodat het toetsenbord open blijft.
                    Box(Modifier.focusProperties { canFocus = false }.druk(schaal = .88f) { maakOp(o) }.size(42.dp).semantics { contentDescription = o.label }, contentAlignment = Alignment.Center) { Icoon(icoon, 19.dp, p.tekst2, 2f) }
                }
            }
        }
        Row(
            Modifier.druk(schaal = .95f, klik = wissel).background(if (leest) p.accent else p.chip, CircleShape).fillMaxHeight().padding(horizontal = 14.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            val k = if (leest) Color.White else p.tekst2
            Icoon(if (leest) Iconen.pencil else Iconen.eye, 18.dp, k, 2f)
            Tekst(if (leest) "Bewerken" else "Lezen", 14, k, FontWeight.SemiBold, regels = 1)
        }
    }
}

// ---------- Lijst ----------

@Composable
fun Vinkvak(aan: Boolean, modifier: Modifier = Modifier, maat: androidx.compose.ui.unit.Dp = 23.dp) {
    val p = LocalPalet.current
    val vul by animateColorAsState(if (aan) p.accent else Color.Transparent, label = "vak")
    val s by animateFloatAsState(if (aan) 1f else 0f, spring(.55f, 700f), label = "vink")
    Box(modifier.size(maat).background(vul, CircleShape).border(2.dp, if (aan) p.accent else p.stil.copy(alpha = .6f), CircleShape), contentAlignment = Alignment.Center) {
        if (s > .01f) Icoon(Iconen.check, maat * .62f, Color.White, 3.4f, Modifier.graphicsLayer { scaleX = s; scaleY = s })
    }
}

/** Een item op het scherm, met een vast nummer zodat het bij verschuiven hetzelfde veld blijft. */
private class Lijstregel(val nr: Long, val klaar: Boolean, val veld: TextFieldValue) {
    fun met(klaar: Boolean = this.klaar, veld: TextFieldValue = this.veld) = Lijstregel(nr, klaar, veld)
}

private class Lijstregels {
    private var teller = 0L
    var regels by mutableStateOf<List<Lijstregel>>(emptyList())
    /** Dit veld krijgt de cursor zodra het er staat. */
    var scherpOp by mutableStateOf<Long?>(null)

    fun nieuw(tekst: String, klaar: Boolean = false, cursor: Int = 0) = Lijstregel(teller++, klaar, TextFieldValue(tekst, TextRange(cursor)))
    fun tekst() = regels.map { Item(it.klaar, it.veld.text) }.alsTekst()

    fun lees(tekst: String) {
        val nieuw = items(tekst)
        // Wat gelijk bleef houdt zijn nummer (en dus de cursor).
        regels = nieuw.mapIndexed { i, it ->
            val al = regels.getOrNull(i)
            if (al != null && (al.veld.text == it.tekst || nieuw.size == regels.size)) al.met(it.klaar, if (al.veld.text == it.tekst) al.veld else TextFieldValue(it.tekst, TextRange(al.veld.selection.end.coerceAtMost(it.tekst.length))))
            else nieuw(it.tekst, it.klaar, it.tekst.length)
        }
    }
}

@Composable
private fun Lijstinhoud(stand: Notitiestand, n: Notitie, titelveld: Tekstveld) {
    val p = LocalPalet.current
    val tril = rememberTril()
    val focus = LocalFocusManager.current
    val l = remember { Lijstregels() }
    var klaarOpen by remember { mutableStateOf(true) }
    val vast = n.alleenLezen
    if (l.tekst() != n.tekst && !(n.tekst.isEmpty() && l.regels.isEmpty())) l.lees(n.tekst)

    fun zet(regels: List<Lijstregel>) {
        val voor = l.tekst()
        l.regels = regels
        val na = l.tekst()
        if (na != voor) stand.wijzig(n.id, true) { it.copy(tekst = na) }
    }
    fun erbij() {
        val r = l.nieuw("")
        val na = l.regels.indexOfLast { !it.klaar } + 1
        zet(l.regels.toMutableList().apply { add(na, r) })
        l.scherpOp = r.nr
    }
    fun typ(r: Lijstregel, v: TextFieldValue) {
        val i = l.regels.indexOfFirst { it.nr == r.nr }
        if (i < 0) return
        val lijst = l.regels.toMutableList()
        val delen = v.text.split('\n')
        lijst[i] = r.met(veld = if (delen.size == 1) v else TextFieldValue(delen[0], TextRange(delen[0].length)))
        if (delen.size > 1) {
            // Enter splitst het item; geplakte regels worden losse items.
            val rest = delen.drop(1).let { d -> if (d.size == 1) d else d.filter { it.isNotBlank() } }.map { l.nieuw(it, cursor = if (delen.size == 2) 0 else it.length) }
            lijst.addAll(i + 1, rest)
            l.scherpOp = rest.lastOrNull()?.nr
        }
        zet(lijst)
    }
    /** Backspace aan het begin: plakt aan het vorige item vast. */
    fun terug(r: Lijstregel): Boolean {
        val zelfde = l.regels.filter { it.klaar == r.klaar }
        val vorige = zelfde.getOrNull(zelfde.indexOfFirst { it.nr == r.nr } - 1)
        if (vorige == null && r.veld.text.isNotEmpty()) return false
        val lijst = l.regels.filter { it.nr != r.nr }.toMutableList()
        if (vorige != null) {
            val i = lijst.indexOfFirst { it.nr == vorige.nr }
            lijst[i] = vorige.met(veld = TextFieldValue(vorige.veld.text + r.veld.text, TextRange(vorige.veld.text.length)))
            l.scherpOp = vorige.nr
        } else stand.scherpOp = Notitiestand.Scherp.Titel
        zet(lijst)
        return true
    }

    val open = l.regels.filter { !it.klaar }
    val klaar = l.regels.filter { it.klaar }
    val echt = l.regels.filter { it.veld.text.isNotBlank() }
    val regel = @Composable { r: Lijstregel, m: Modifier ->
        val scherp = remember { FocusRequester() }
        var heeftFocus by remember { mutableStateOf(false) }
        LaunchedEffect(l.scherpOp) { if (l.scherpOp == r.nr) { runCatching { scherp.requestFocus() }; l.scherpOp = null } }
        Row(m.kolom(), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.druk(!vast, .85f) {
                    tril(Tril.Bevestig)
                    zet(l.regels.map { if (it.nr == r.nr) it.met(klaar = !r.klaar) else it })
                    if (!r.klaar && l.regels.all { it.klaar || it.veld.text.isBlank() }) stand.meldingen.toon("Alles afgevinkt!")
                }.padding(top = 9.dp, bottom = 9.dp, end = 12.dp).semantics { role = Role.Checkbox; contentDescription = "Afvinken: ${r.veld.text}"; stateDescription = if (r.klaar) "klaar" else "open" },
            ) { Vinkvak(r.klaar) }
            BasicTextField(
                r.veld, { typ(r, it) },
                Modifier.weight(1f).padding(vertical = 7.dp).focusRequester(scherp).onFocusChanged { heeftFocus = it.isFocused }
                    .onPreviewKeyEvent { it.type == KeyEventType.KeyDown && it.key == Key.Backspace && r.veld.selection.collapsed && r.veld.selection.start == 0 && terug(r) }
                    .semantics { contentDescription = "Item" },
                readOnly = vast,
                textStyle = stijl(18, if (r.klaar) p.stil else p.tekst, regel = 1.5f, streep = if (r.klaar) TextDecoration.LineThrough else null),
                cursorBrush = SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
            )
            if (heeftFocus && !vast) Box(
                Modifier.druk(schaal = .85f) { focus.clearFocus(); zet(l.regels.filter { it.nr != r.nr }) }.size(40.dp).semantics { contentDescription = "Item verwijderen" },
                contentAlignment = Alignment.Center,
            ) { Icoon(Iconen.close, 17.dp, p.stil, 2.2f) }
        }
    }
    val rol = rememberLazyListState()
    LazyColumn(
        Modifier.fillMaxSize().vervaag(rol, onder = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 28.dp), rol, horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(top = 8.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 60.dp),
    ) {
        item("hoofd") {
            Column(Modifier.kolom()) {
                Hoofd(stand, n) { open.firstOrNull()?.let { l.scherpOp = it.nr } ?: erbij() }
                if (echt.isNotEmpty()) Voortgang(echt.count { it.klaar } / echt.size.toFloat(), Modifier.padding(bottom = 12.dp))
            }
        }
        items(open, key = { it.nr }) { regel(it, Modifier.animateItem()) }
        if (!vast) item("erbij") {
            Row(Modifier.animateItem().kolom().druk(schaal = .98f) { erbij() }.heightIn(min = 46.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Box(Modifier.size(23.dp), contentAlignment = Alignment.Center) { Icoon(Iconen.plus, 20.dp, p.stil, 2f) }
                Tekst("Item toevoegen", 17, p.stil)
            }
        }
        if (klaar.isNotEmpty()) {
            item("klaar") {
                val hoek by animateFloatAsState(if (klaarOpen) 0f else -90f, label = "hoek")
                Row(Modifier.animateItem().kolom().druk(schaal = .98f) { klaarOpen = !klaarOpen }.padding(top = 14.dp).heightIn(min = 42.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Icoon(Iconen.down, 17.dp, p.stil, 2.2f, Modifier.graphicsLayer { rotationZ = hoek })
                    Tekst("${klaar.size} afgevinkt", 15, p.stil, FontWeight.SemiBold)
                }
            }
            if (klaarOpen) items(klaar, key = { it.nr }) { regel(it, Modifier.animateItem()) }
        }
    }
}
