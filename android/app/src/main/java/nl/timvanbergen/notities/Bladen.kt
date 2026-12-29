package nl.timvanbergen.notities

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import nl.timvanbergen.notities.ui.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Alles wat van onderen inschuift. */
@Composable
fun Bladen(stand: Notitiestand, bijwerken: () -> Unit) {
    var laatste by remember { mutableStateOf<Blad?>(null) }
    val nu = stand.blad
    LaunchedEffect(nu) { if (nu != null) laatste = nu }
    val sluit = { stand.blad = null }
    val b = nu ?: laatste
    val id = when (b) { is Blad.Herinnering -> b.id; is Blad.Labels -> b.id; is Blad.Versies -> b.id; is Blad.Delen -> b.id; is Blad.Opties -> b.id; else -> null }
    val gloed = stand.notities[id]?.let { notitieduo(it.kleur) } ?: Duo(Color(0xFFE5383B), Color(0xFFFF8A3D))
    Paneel(nu != null, sluit, gloed = gloed) {
        if (b == null) return@Paneel
        key(b) {
            when (b) {
                is Blad.Herinnering -> stand.notities[b.id]?.let { Herinnerblad(stand, it, sluit) }
                is Blad.Labels -> stand.notities[b.id]?.let { Labelblad(stand, it, sluit) }
                is Blad.Versies -> stand.notities[b.id]?.let { Versieblad(stand, it, sluit) }
                is Blad.Delen -> Deelblad(stand, b.id, sluit)
                is Blad.Opties -> stand.notities[b.id]?.let { Optieblad(stand, it, sluit) }
                Blad.Menu -> Menublad(stand, bijwerken, sluit)
                Blad.LabelsBeheren -> Labelbeheer(stand, sluit)
                Blad.Instellingen -> Instellingen(stand, sluit)
            }
        }
    }
}

@Composable
private fun Bladkop(titel: String, sluit: () -> Unit) = Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Tekst(titel, 26, dikte = FontWeight.Bold, letters = Letters.groot, modifier = Modifier.weight(1f), regels = 1)
    RondeKnop(Iconen.close, "Sluiten", klik = sluit)
}

@Composable
private fun Uitleg(tekst: String) = Tekst(tekst, 15, LocalPalet.current.stil, modifier = Modifier.padding(horizontal = 6.dp))

// ---------- Archief, prullenbak, thema en account ----------

@Composable
private fun Menublad(stand: Notitiestand, bijwerken: () -> Unit, sluit: () -> Unit) {
    val p = LocalPalet.current
    val context = LocalContext.current
    val ik = stand.ik ?: return
    val alle = stand.notities.values
    Row(Modifier.padding(start = 4.dp, bottom = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Naamrondje(ik.naam, 52)
        Column(Modifier.weight(1f)) {
            Tekst(ik.naam, 22, dikte = FontWeight.Bold, letters = Letters.groot, regels = 1, regel = 1.2f)
            Tekst(stand.staat(), 14, p.stil, regels = 1)
        }
        RondeKnop(Iconen.sync, "Nu synchroniseren", maat = 44.dp) { stand.stuur() }
    }
    fun ga(o: Overzicht) { sluit(); stand.kies(o) }
    fun over(o: Overzicht, icoon: String, n: Int) = Rij(o.name, o.titel, if (n == 0) null else "$n", icoon) { ga(o) }
    Rijen(listOf(
        Rij("dag", "Dagnotitie van vandaag", icoon = Iconen.calendar) { sluit(); stand.dagnotitie() },
        streepRij(),
        over(Overzicht.Gedeeld, Iconen.person, alle.count { it.leeft && (it.vanAnder || it.gedeeld > 0) }),
        over(Overzicht.Archief, Iconen.archive, alle.count { it.leeft && it.archief != null }),
        over(Overzicht.Prullenbak, Iconen.trash, alle.count { !it.gewist && it.weg != null }),
        Rij("labels", "Labels", if (stand.labels.isEmpty()) null else "${stand.labels.size}", Iconen.tag) { stand.blad = Blad.LabelsBeheren },
    ))
    Segmenten(listOf(Optie("systeem", "Systeem"), Optie("licht", "Licht"), Optie("donker", "Donker")), stand.thema) { stand.zetThema(it) }
    Rijen(listOf(
        Rij("instellingen", if (ik.beheerder) "Account en gebruikers" else "Account", icoon = Iconen.gear) { stand.blad = Blad.Instellingen },
        Rij("alles", "Alles versturen als tekst", icoon = Iconen.share) { sluit(); deelAlles(context, stand) },
        Rij("update", "App bijwerken", BuildConfig.VERSION_NAME, Iconen.download) { sluit(); bijwerken() },
        Rij("code", "Broncode", "GitHub", Iconen.code) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BRONCODE))) } },
    ))
}

/** Regels bij elkaar in vlakken; een [streepRij] begint een nieuw vlak. */
@Composable
private fun Rijen(rijen: List<Rij>) {
    val p = LocalPalet.current
    val groepen = rijen.fold(mutableListOf(mutableListOf<Rij>())) { g, r -> if (r.streep) g.add(mutableListOf()) else g.last().add(r); g }.filter { it.isNotEmpty() }
    groepen.forEach { g ->
        Kaart(Modifier.fillMaxWidth()) {
            Column {
                g.forEachIndexed { i, r ->
                    if (i > 0) Box(Modifier.padding(start = 54.dp).fillMaxWidth().height(1.dp).background(p.lijn))
                    val kleur = if (r.gevaar) p.gevaar else p.tekst
                    Row(
                        Modifier.fillMaxWidth().druk(!r.uit, .985f) { r.doe() }.heightIn(min = 52.dp).padding(16.dp, 10.dp),
                        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                    ) {
                        Icoon(r.icoon ?: Iconen.note, 22.dp, if (r.gevaar) p.gevaar else p.stil, 2f)
                        Tekst(r.titel, 17, kleur, modifier = Modifier.weight(1f))
                        r.sub?.let { Tekst(it, 15, p.stil, regels = 1, modifier = Modifier.widthIn(max = 150.dp)) }
                    }
                }
            }
        }
    }
}

/** Alles voor één notitie: eerst de kleuren, dan wat je ermee kunt doen. */
@Composable
private fun Optieblad(stand: Notitiestand, n: Notitie, sluit: () -> Unit) {
    val p = LocalPalet.current
    val context = LocalContext.current
    Column(Modifier.padding(start = 6.dp, end = 6.dp)) {
        Tekst(n.naam, 24, dikte = FontWeight.Bold, letters = Letters.groot, regels = 2, regel = 1.2f)
        Tekst(overNotitie(n), 14, p.stil)
    }
    if (n.weg == null) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween) {
        Notitiekleuren.forEach { k ->
            val aan = k.id == n.kleur
            val vul = notitieduo(k.id)?.let { vol(it, false) } ?: SolidColor(p.vlak)
            Box(
                Modifier.druk(schaal = .85f) { stand.wijzig(n.id) { it.copy(kleur = k.id) } }.size(38.dp)
                    .then(if (aan) Modifier.border(2.5.dp, p.tekst, CircleShape).padding(5.dp) else Modifier).background(vul, CircleShape)
                    .semantics { contentDescription = k.naam; selected = aan },
                contentAlignment = Alignment.Center,
            ) { if (k.id.isEmpty()) Icoon(Iconen.close, 15.dp, p.stil, 2.2f) }
        }
    }
    // Wat een ander blad opent vervangt dit blad; de rest sluit het.
    Rijen(notitieopties(stand, n.id, context).map { r -> if (r.streep) r else Rij(r.id, r.titel, r.sub, r.icoon, gevaar = r.gevaar, uit = r.uit) { val voor = stand.blad; r.doe(); if (stand.blad === voor) sluit() } })
}

@Composable
private fun Pil(tekst: String, aan: Boolean, klik: () -> Unit) {
    val p = LocalPalet.current
    Box(Modifier.druk(schaal = .94f, klik = klik).height(36.dp).background(if (aan) p.accentZacht else p.chip, RoundedCornerShape(10.dp)).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
        Tekst(tekst, 16, if (aan) p.accentInkt else p.tekst, if (aan) FontWeight.SemiBold else FontWeight.Medium, regels = 1, tabel = true)
    }
}

// ---------- Herinnering ----------

@Composable
private fun Herinnerblad(stand: Notitiestand, n: Notitie, sluit: () -> Unit) {
    val p = LocalPalet.current
    fun zet(om: LocalDateTime?) { stand.herinner(n.id, om?.ms()); sluit() }
    Bladkop("Herinnering", sluit)
    Uitleg(n.herinner?.let { "Nu ingesteld op ${straks(it)}." } ?: "Je telefoon geeft een melding op het gekozen moment.")
    val nu = LocalDateTime.now()
    val vandaag = nu.toLocalDate()
    val keuzes = buildList {
        add(Triple("Over een uur", nu.plusHours(1).toLocalTime().uur(), nu.plusHours(1)))
        if (nu.hour < 17) add(Triple("Vanavond", "18:00", vandaag.atTime(18, 0)))
        add(Triple("Morgenochtend", "09:00", vandaag.plusDays(1).atTime(9, 0)))
        add(Triple("Morgenavond", "18:00", vandaag.plusDays(1).atTime(18, 0)))
        add(Triple("Zaterdag", "10:00", komende(DayOfWeek.SATURDAY).atTime(10, 0)))
        add(Triple("Volgende week", "maandag 09:00", komende(DayOfWeek.MONDAY).atTime(9, 0)))
    }
    BoxWithConstraints {
        val kolommen = if (maxWidth > 480.dp) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            keuzes.chunked(kolommen).forEach { rij ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rij.forEach { (titel, sub, om) ->
                        Column(Modifier.weight(1f).druk { zet(om) }.background(p.vlak, RoundedCornerShape(18.dp)).padding(16.dp, 12.dp)) {
                            Tekst(titel, 16, dikte = FontWeight.SemiBold, regels = 1)
                            Tekst(sub, 14, p.stil, regels = 1)
                        }
                    }
                    repeat(kolommen - rij.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    var dag by remember { mutableStateOf(n.herinner?.let { moment(it).toLocalDate() } ?: LocalDate.now().plusDays(1)) }
    var tijd by remember { mutableStateOf(n.herinner?.let { moment(it).toLocalTime().withSecond(0).withNano(0) } ?: LocalTime.of(9, 0)) }
    var prik by remember { mutableIntStateOf(0) }
    Kaart(Modifier.fillMaxWidth()) {
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 16.dp, end = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Tekst("Zelf kiezen", 17, modifier = Modifier.weight(1f))
                Pil(dagkort(dag), prik == 1) { prik = if (prik == 1) 0 else 1 }
                Pil(tijd.uur(), prik == 2) { prik = if (prik == 2) 0 else 2 }
            }
            AnimatedVisibility(prik == 1) { Maandkiezer(dag, vandaag, Modifier.padding(horizontal = 8.dp).padding(bottom = 6.dp), kopregel = true) { dag = it; prik = 0 } }
            AnimatedVisibility(prik == 2) { Tijdkiezer(tijd, Modifier.padding(bottom = 10.dp)) { tijd = it } }
        }
    }
    Knop("Zet op ${dagkort(dag).replaceFirstChar { it.lowercase() }}, ${tijd.uur()}", Soort.Vol, Modifier.fillMaxWidth(), icoon = Iconen.bell) { zet(dag.atTime(tijd)) }
    if (n.herinner != null) Knop("Herinnering weghalen", Soort.Gevaar, Modifier.fillMaxWidth()) { zet(null) }
}

// ---------- Labels ----------

@Composable
private fun Labelblad(stand: Notitiestand, n: Notitie, sluit: () -> Unit) {
    var nieuw by remember { mutableStateOf("") }
    // Labels die je hier uitzet blijven staan zolang het paneel open is.
    val alle = remember { mutableStateListOf<String>().apply { addAll((stand.labels + n.labels).distinct().sortedWith(OP_NAAM)) } }
    Bladkop("Labels", sluit)
    if (alle.isEmpty()) Uitleg("Nog geen labels. Maak hieronder je eerste.")
    Column {
        alle.forEach { l ->
            val aan = l in n.labels
            Row(
                Modifier.fillMaxWidth().druk(schaal = .985f) { stand.wijzig(n.id) { it.copy(labels = if (aan) it.labels - l else it.labels + l) } }.heightIn(min = 48.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Vinkvak(aan)
                Tekst(l, 17, modifier = Modifier.weight(1f))
            }
        }
    }
    fun erbij() {
        val l = nieuw.trim().take(40)
        if (l.isEmpty()) return
        if (l !in alle) alle += l
        if (l !in n.labels) stand.wijzig(n.id) { it.copy(labels = it.labels + l) }
        nieuw = ""
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Veld(nieuw, { nieuw = it }, Modifier.weight(1f), hint = "Nieuw label, bijv. School", max = 40, actie = ImeAction.Done, opActie = { erbij() })
        Knop("Toevoegen", Soort.Vol, aan = nieuw.isNotBlank()) { erbij() }
    }
}

@Composable
private fun Labelbeheer(stand: Notitiestand, sluit: () -> Unit) {
    val p = LocalPalet.current
    Bladkop("Labels beheren", sluit)
    if (stand.labels.isEmpty()) return Uitleg("Je hebt nog geen labels. Geef een notitie een label met de knop “Label” onder de titel.")
    stand.labels.forEach { l ->
        key(l) {
            var naam by remember { mutableStateOf(l) }
            fun hernoem() { val n = naam.trim().take(40); if (n.isNotEmpty() && n != l) stand.hernoemLabel(l, n) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Veld(naam, { naam = it }, Modifier.weight(1f), max = 40, actie = ImeAction.Done, opActie = { hernoem() }, label = "Label $l")
                if (naam.trim() != l && naam.isNotBlank()) Knop("Opslaan", Soort.Zacht, klein = true) { hernoem() }
                else Tekst("${stand.notities.values.count { it.leeft && l in it.labels }}", 14, p.stil)
                RondeKnop(Iconen.trash, "Label $l verwijderen", kleur = p.gevaar) { stand.hernoemLabel(l, null) }
            }
        }
    }
    Uitleg("Pas een naam aan om het label overal te hernoemen. Verwijderen haalt alleen het label weg, niet de notities.")
}

// ---------- Eerdere versies ----------

private class Versie(val titel: String, val tekst: String, val lijst: Boolean, val om: Long)

@Composable
private fun Versieblad(stand: Notitiestand, n: Notitie, sluit: () -> Unit) {
    val p = LocalPalet.current
    var versies by remember { mutableStateOf<List<Versie>?>(null) }
    var fout by remember { mutableStateOf<String?>(null) }
    var kijk by remember { mutableStateOf<Versie?>(null) }
    LaunchedEffect(n.id) {
        if (n.rev == 0L) { fout = "Deze notitie is nog niet online opgeslagen, dus er zijn nog geen eerdere versies."; return@LaunchedEffect }
        try {
            versies = Server.rij("notes/${Server.codeer(n.id)}/versions").map { Versie(it.tekst("title"), it.tekst("body"), it.tekst("kind") == "lijst", it.optLong("saved_at")) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            fout = if (e is ServerFout) e.message else "Eerdere versies zijn alleen online te bekijken."
        }
    }
    Bladkop("Eerdere versies", sluit)
    val v = kijk
    when {
        fout != null -> Uitleg(fout!!)
        versies == null -> Draaier()
        v != null -> {
            Uitleg("Versie van ${wanneer(v.om, true)}")
            SelectionContainer(Modifier.fillMaxWidth().background(p.vlak, RoundedCornerShape(20.dp)).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (v.titel.isNotEmpty()) Tekst(v.titel, 21, dikte = FontWeight.Bold, letters = Letters.groot)
                    Tekst(leesbaar(v.lijst, v.tekst), 16)
                }
            }
            if (!n.alleenLezen) Knop("Deze versie terugzetten", Soort.Vol, Modifier.fillMaxWidth()) {
                stand.wijzig(n.id, true) { it.copy(titel = v.titel, tekst = v.tekst, lijst = v.lijst) }
                sluit()
                stand.meldingen.toon("Eerdere versie teruggezet")
            }
            Knop("Terug", modifier = Modifier.fillMaxWidth()) { kijk = null }
        }
        versies!!.isEmpty() -> Uitleg("Nog geen eerdere versies. Die ontstaan vanzelf als je een notitie later weer aanpast.")
        else -> {
            Uitleg("Werk je later weer aan een notitie, dan wordt de vorige tekst bewaard (hooguit één per kwartier, de laatste 50).")
            Column {
                versies!!.forEach { w ->
                    Row(Modifier.fillMaxWidth().druk(schaal = .985f) { kijk = w }.padding(vertical = 9.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Tekst(wanneer(w.om, true), 16, dikte = FontWeight.SemiBold)
                            Tekst("${w.titel.ifEmpty { "(geen titel)" }} · ${kaal(w.tekst.take(300)).replace(Regex("\\[[ x]] "), "").replace('\n', ' ')}", 14, p.stil, regels = 1)
                        }
                        Icoon(Iconen.next, 17.dp, p.stil, 2f)
                    }
                }
            }
        }
    }
}

// ---------- Delen met andere gebruikers ----------

private class Mens(val id: Long, val gebruiker: String, val naam: String, val schrijven: Boolean)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Deelblad(stand: Notitiestand, id: String, sluit: () -> Unit) {
    val p = LocalPalet.current
    val scope = rememberCoroutineScope()
    var met by remember { mutableStateOf<List<Mens>?>(null) }
    var mensen by remember { mutableStateOf<List<Mens>>(emptyList()) }
    var fout by remember { mutableStateOf<String?>(null) }
    var wie by remember { mutableStateOf("") }
    var schrijven by remember { mutableStateOf(true) }
    val pad = "notes/${Server.codeer(id)}/shares"
    fun mens(o: org.json.JSONObject) = Mens(o.optLong("user_id"), o.tekst("username"), o.tekst("full_name"), o.opt("can_write") == true)
    suspend fun laad() = coroutineScope {
        val a = async { Server.rij(pad).map(::mens) }
        val b = async { Server.rij("people").map(::mens) }
        mensen = b.await()
        met = a.await()
    }
    fun doe(na: String? = null, wat: suspend () -> Unit) {
        scope.launch {
            try { wat(); laad(); stand.stuur(); if (na != null) stand.meldingen.toon(na) } catch (e: Exception) {
                if (e is CancellationException) throw e
                stand.meldingen.toon(if (e is ServerFout) e.message!! else "Delen kan alleen als je online bent.")
            }
        }
    }
    LaunchedEffect(id) {
        val n = stand.notities[id]
        if (n == null || n.rev == 0L || n.vuil > 0) stand.wisselUit()
        if ((stand.notities[id]?.rev ?: 0) == 0L) { fout = "Deze notitie moet eerst online opgeslagen zijn. Probeer het opnieuw als je verbinding hebt."; return@LaunchedEffect }
        try { laad() } catch (e: Exception) {
            if (e is CancellationException) throw e
            fout = if (e is ServerFout) e.message else "Delen kan alleen als je online bent."
        }
    }
    Bladkop("Delen met", sluit)
    if (fout != null) return Uitleg(fout!!)
    val nu = met ?: return Draaier()
    Uitleg("Wie je toevoegt, ziet deze notitie bij zijn eigen notities. Labels, kleur en vastpinnen houdt ieder voor zich.")
    if (nu.isEmpty()) Tekst("Nog met niemand gedeeld.", 16)
    nu.forEach { m ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Tekst(m.naam, 16, dikte = FontWeight.SemiBold, regels = 1)
                Tekst("@${m.gebruiker}", 14, p.stil, regels = 1)
            }
            Knop(if (m.schrijven) "Mag bewerken" else "Alleen lezen", Soort.Zacht, klein = true) { doe { Server.vraag(pad, "POST", json("username" to m.gebruiker, "can_write" to !m.schrijven)) } }
            RondeKnop(Iconen.close, "Niet meer delen met ${m.naam}", maat = 36.dp) { doe("Niet meer gedeeld") { Server.vraag("$pad/${m.id}", "DELETE") } }
        }
    }
    MetKop("Iemand toevoegen") {
        val vrij = mensen.filter { m -> nu.none { it.gebruiker == m.gebruiker } }
        if (vrij.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            vrij.forEach { m -> Labeltje(m.naam, Iconen.person, if (wie == m.gebruiker) p.accentZacht else p.chip, if (wie == m.gebruiker) p.accentInkt else p.tekst2, true, Modifier.druk { wie = m.gebruiker }) }
        }
        Veld(wie, { wie = it }, hint = "Gebruikersnaam", hoofdletters = KeyboardCapitalization.None, corrigeer = false)
    }
    Schakelaar("Mag bewerken", schrijven) { schrijven = it }
    Knop("Delen", Soort.Vol, Modifier.fillMaxWidth(), aan = wie.isNotBlank()) {
        val naam = wie.trim()
        doe("Gedeeld met $naam") { Server.vraag(pad, "POST", json("username" to naam, "can_write" to schrijven)); wie = "" }
    }
}

// ---------- Instellingen ----------

@Composable
private fun Groep(titel: String, inhoud: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalet.current
    Column(Modifier.fillMaxWidth().background(p.vlak, RoundedCornerShape(22.dp)).padding(18.dp), Arrangement.spacedBy(12.dp)) {
        Tekst(titel, 18, dikte = FontWeight.Bold)
        inhoud()
    }
}

@Composable
private fun Instellingen(stand: Notitiestand, sluit: () -> Unit) {
    val p = LocalPalet.current
    val ik = stand.ik ?: return
    Bladkop("Account", sluit)
    Groep("Jouw notities") {
        val cijfers = remember(stand.notities.size) {
            val n = stand.notities.values.filter { it.leeft }
            listOf(
                n.size to "notities",
                n.sumOf { woorden(it.tekst.replace(Regex("\\[[ x]]"), "")) + woorden(it.titel) } to "woorden",
                n.filter { it.lijst }.sumOf { l -> items(l.tekst).count { it.klaar } } to "afgevinkt",
                stand.labels.size to "labels",
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            cijfers.forEach { (n, naam) ->
                Column(Modifier.weight(1f).background(p.chip, RoundedCornerShape(14.dp)).padding(10.dp)) {
                    Tekst(java.text.NumberFormat.getIntegerInstance(NL).format(n), 21, dikte = FontWeight.Bold, letters = Letters.groot, regels = 1)
                    Tekst(naam, 12, p.stil, regels = 1)
                }
            }
        }
    }
    val scope = rememberCoroutineScope()
    Groep("Account") {
        var naam by remember { mutableStateOf(ik.naam) }
        var email by remember { mutableStateOf(ik.email) }
        var fout by remember { mutableStateOf<String?>(null) }
        Uitleg("Ingelogd als ${ik.gebruiker}")
        MetKop("Naam") { Veld(naam, { naam = it }, hoofdletters = KeyboardCapitalization.Words, max = 100, label = "Naam") }
        MetKop("E-mailadres") { Veld(email, { email = it }, soort = KeyboardType.Email, corrigeer = false, max = 200, label = "E-mailadres") }
        FoutVak(fout)
        Knop("Opslaan", aan = naam.trim() != ik.naam || email.trim() != ik.email) {
            scope.launch {
                try {
                    Server.vraag("me", "PATCH", json("full_name" to naam.trim(), "email" to email.trim()))
                    stand.zetIk(Ik(ik.id, ik.gebruiker, naam.trim(), email.trim().lowercase(), ik.beheerder))
                    fout = null
                    stand.meldingen.toon("Opgeslagen")
                } catch (e: Exception) { if (e is CancellationException) throw e; fout = e.uitleg() }
            }
        }
    }
    Groep("Wachtwoord wijzigen") {
        var oud by remember { mutableStateOf("") }
        var nieuw by remember { mutableStateOf("") }
        var fout by remember { mutableStateOf<String?>(null) }
        MetKop("Huidig wachtwoord") { Veld(oud, { oud = it }, wachtwoord = true, actie = ImeAction.Next, label = "Huidig wachtwoord") }
        MetKop("Nieuw wachtwoord") { Veld(nieuw, { nieuw = it }, wachtwoord = true, actie = ImeAction.Done, label = "Nieuw wachtwoord"); if (nieuw.isNotEmpty()) Sterkte(nieuw) }
        FoutVak(fout)
        Knop("Wachtwoord wijzigen", aan = oud.isNotEmpty() && nieuw.length >= 10) {
            scope.launch {
                try {
                    Server.vraag("me/password", "POST", json("current" to oud, "password" to nieuw))
                    oud = ""; nieuw = ""; fout = null
                    stand.meldingen.toon("Wachtwoord gewijzigd")
                } catch (e: Exception) { if (e is CancellationException) throw e; fout = e.uitleg() }
            }
        }
    }
    if (ik.beheerder) Groep("Gebruikers") { Gebruikers(stand, ik) }
    ZekerKnop("Uitloggen", Modifier.fillMaxWidth(), vraag = if (stand.wachtenden > 0) "Niet alles is online opgeslagen. Toch uitloggen?" else "Zeker weten?") { stand.logUit() }
}

private class Gebruiker(val id: Long, val naam: String, val gebruiker: String, val email: String, val status: String, val beheerder: Boolean, val notities: Int)

@Composable
private fun Gebruikers(stand: Notitiestand, ik: Ik) {
    val p = LocalPalet.current
    val menu = LocalMenu.current
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    var lijst by remember { mutableStateOf<List<Gebruiker>?>(null) }
    var fout by remember { mutableStateOf<String?>(null) }
    suspend fun laad() {
        try {
            lijst = Server.rij("admin/users").map { o -> Gebruiker(o.getLong("id"), o.tekst("full_name"), o.tekst("username"), o.tekst("email"), o.tekst("status"), o.opt("is_admin").let { it == true || it == 1 }, o.optInt("notes")) }
            fout = null
        } catch (e: Exception) { if (e is CancellationException) throw e; fout = if (e is ServerFout) e.message else "Gebruikers zijn alleen online te beheren." }
    }
    fun doe(wat: suspend () -> Unit) {
        scope.launch { try { wat(); laad() } catch (e: Exception) { if (e is CancellationException) throw e; stand.meldingen.toon(e.uitleg()) } }
    }
    LaunchedEffect(Unit) { laad() }
    if (fout != null) return Uitleg(fout!!)
    if (lijst == null) return Draaier()
    lijst!!.forEach { u ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tekst(u.naam, 16, dikte = FontWeight.SemiBold, regels = 1, modifier = Modifier.weight(1f, false))
                    val merk = when { u.status == "pending" -> "Wacht"; u.status == "disabled" -> "Uit"; u.beheerder -> "Beheerder"; else -> null }
                    if (merk != null) Labeltje(merk, vul = p.accentZacht, kleur = p.accentInkt)
                }
                Tekst("${u.gebruiker} · ${u.email} · ${u.notities} notities", 13, p.stil, regels = 2)
            }
            if (u.id != ik.id) Box(
                Modifier.menuKnop { plek ->
                    menu.open(plek) {
                        listOfNotNull(
                            if (u.status != "active") Rij("aan", if (u.status == "pending") "Goedkeuren" else "Weer inschakelen", icoon = Iconen.check) { doe { Server.vraag("admin/users/${u.id}", "PATCH", json("status" to "active")) } }
                            else Rij("uit", "Uitschakelen", icoon = Iconen.close) { doe { Server.vraag("admin/users/${u.id}", "PATCH", json("status" to "disabled")) } },
                            Rij("ww", "Nieuw wachtwoord maken", icoon = Iconen.pencil) {
                                doe {
                                    val ww = Server.obj("admin/users/${u.id}/reset-password", "POST").tekst("password")
                                    stand.meldingen.toon("Nieuw wachtwoord voor ${u.gebruiker}: $ww", "Kopiëren") { context.kopieer(ww, stand.meldingen) }
                                }
                            },
                            streepRij(),
                            Rij("weg", "Account verwijderen", "Ook alle notities", Iconen.trash, gevaar = true) {
                                stand.meldingen.toon("Account van ${u.naam} met alle notities verwijderen?", "Verwijderen") { doe { Server.vraag("admin/users/${u.id}", "DELETE") } }
                            },
                        )
                    }
                }.size(38.dp).background(p.chip, CircleShape).semantics { contentDescription = "Acties voor ${u.naam}" },
                contentAlignment = Alignment.Center,
            ) { Icoon(Iconen.more, 19.dp, p.tekst, 2f) }
        }
    }
}
