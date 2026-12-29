package nl.timvanbergen.notities

import android.app.Application
import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.timvanbergen.notities.ui.Meldingen
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime

enum class Beeld { Laden, Inloggen, Notities }

enum class Overzicht(val titel: String) {
    Notities("Notities"), Lijsten("Lijsten"), Gepland("Herinneringen"), Gedeeld("Gedeeld"), Archief("Archief"), Prullenbak("Prullenbak")
}

enum class Volgorde(val id: String, val titel: String) { Bewerkt("bewerkt", "Laatst bewerkt"), Gemaakt("gemaakt", "Laatst gemaakt"), Titel("titel", "Titel (A–Z)") }

/** Wat er in het paneel van onderen staat. */
sealed class Blad {
    class Herinnering(val id: String) : Blad()
    class Labels(val id: String) : Blad()
    class Versies(val id: String) : Blad()
    class Delen(val id: String) : Blad()
    /** Alles wat je met een notitie kunt doen, met de kleuren bovenaan. */
    class Opties(val id: String) : Blad()
    /** Archief, prullenbak, thema en account: achter je naam rechtsboven. */
    data object Menu : Blad()
    data object LabelsBeheren : Blad()
    data object Instellingen : Blad()
}

class Ik(val id: Long, val gebruiker: String, val naam: String, val email: String, val beheerder: Boolean) {
    fun json() = json("id" to id, "username" to gebruiker, "full_name" to naam, "email" to email, "is_admin" to beheerder)

    companion object {
        fun van(o: JSONObject) = Ik(o.getLong("id"), o.tekst("username"), o.tekst("full_name"), o.tekst("email"), o.opt("is_admin").let { it == true || it == 1 })
    }
}

/**
 * Alle notities en wat er op het scherm staat. Alles staat ook op het toestel zelf, zodat je zonder
 * internet kunt schrijven; wijzigingen gaan op de achtergrond naar de server. Alleen op de hoofddraad.
 */
class Notitiestand(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("notities", Context.MODE_PRIVATE)
    val meldingen = Meldingen()

    var beeld by mutableStateOf(Beeld.Laden)
        private set
    var ik by mutableStateOf<Ik?>(null)
        private set
    val notities = mutableStateMapOf<String, Notitie>()
    private var cursor = 0L

    var overzicht by mutableStateOf(Overzicht.Notities)
        private set
    var label by mutableStateOf<String?>(null)
    var zoek by mutableStateOf("")
    var kaarten by mutableStateOf(true)
        private set
    var volgorde by mutableStateOf(Volgorde.Bewerkt)
        private set
    var thema by mutableStateOf("systeem")
        private set
    var openId by mutableStateOf<String?>(null)
        private set
    /** Net gemaakt: het titelveld (of de tekst) krijgt meteen het toetsenbord. */
    var scherpOp by mutableStateOf<Scherp?>(null)
    var blad by mutableStateOf<Blad?>(null)
    var pdf by mutableStateOf<PdfInfo?>(null)
    /** Notities in de leesweergave. */
    var lezen by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Gaat omhoog als er toestemming voor meldingen nodig is; MainActivity stelt de vraag. */
    var wilMelden by mutableIntStateOf(0)
        private set
    /** Tikt elke 15 seconden, voor "verlopen" en "vandaag". */
    var nu by mutableLongStateOf(System.currentTimeMillis())
        private set

    enum class Scherp { Titel, Eind }

    val open: Notitie? get() = openId?.let { notities[it] }
    private var straks: (() -> Unit)? = null

    // ---------- Begin ----------

    fun begin() {
        if (beeld != Beeld.Laden) return
        val context = getApplication<Application>()
        Verhuizing.ruimOp(context)
        viewModelScope.launch {
            thema = prefs.getString("thema", "systeem")!!
            val verhuizen = Verhuizing.nodig(context)
            // Ook als de oude opslag nu niet te lezen is, verhuist de inlog mee; de notities proberen we dan later weer.
            Sessie.cookie(context)
            if (verhuizen) Verhuizing.lees(context)?.let { if (neemOver(it)) Verhuizing.klaar(context) }
            leesVoorkeuren()
            ik = prefs.getString("ik", null)?.let { runCatching { Ik.van(JSONObject(it)) }.getOrNull() }
            if (Sessie.cookie(context) == null) { beeld = Beeld.Inloggen; return@launch }
            ik?.let { leesBestand(it.id); toon() }
            try {
                haalIk()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e is ServerFout && e.status == 401) uitgelogd()
                else if (ik == null) beeld = Beeld.Inloggen
                else { online = false; plan(30_000) }
            }
        }
        viewModelScope.launch { while (true) { delay(15_000); nu = System.currentTimeMillis() } }
    }

    private suspend fun haalIk() {
        val nieuw = Ik.van(Server.obj("me"))
        val ander = ik?.id != nieuw.id
        zetIk(nieuw)
        if (ander || beeld != Beeld.Notities) { leesBestand(nieuw.id); toon() } else stuur()
    }

    fun zetIk(nieuw: Ik) { ik = nieuw; prefs.edit().putString("ik", nieuw.json().toString()).apply() }

    private fun toon() {
        beeld = Beeld.Notities
        // Een lege notitie waarin de app werd afgesloten.
        notities.values.filter { it.rev == 0L && it.titel.isBlank() && it.tekst.isBlank() && it.herinner == null }.forEach { notities.remove(it.id) }
        leegOudePrullenbak()
        planHerinneringen()
        stuur()
        straks?.let { straks = null; it() }
    }

    fun zodraKlaar(doe: () -> Unit) { if (beeld == Beeld.Notities) doe() else straks = doe }

    suspend fun ingelogd() = haalIk()

    /** Wat de webversie van deze app bewaarde. Onverstuurde notities mogen nooit verloren gaan. */
    private suspend fun neemOver(oud: JSONObject): Boolean = runCatching {
        fun waarde(k: String) = oud.tekst(k).trim('"')
        prefs.edit().apply {
            waarde("theme").takeIf { it in listOf("systeem", "licht", "donker") }?.let { putString("thema", it); thema = it }
            waarde("notities:layout").takeIf { it.isNotEmpty() }?.let { putString("weergave", it) }
            waarde("notities:sort").takeIf { it.isNotEmpty() }?.let { putString("volgorde", it) }
        }.commit()
        val me = oud.tekst("notities:me")
        if (me.isNotEmpty() && me != "null") {
            val o = JSONObject(me)
            if (!prefs.contains("ik")) prefs.edit().putString("ik", Ik.van(o).json().toString()).commit()
        }
        for (sleutel in oud.keys()) {
            val id = sleutel.removePrefix("notities:").takeIf { it != sleutel }?.toLongOrNull() ?: continue
            val data = JSONObject(oud.getString(sleutel))
            withContext(schrijver) {
                val bestand = bestand(id)
                val hier = lees(bestand)
                val samen = LinkedHashMap<String, Notitie>()
                hier?.second?.forEach { samen[it.id] = it }
                data.optJSONArray("notes").objecten().map { Notitie.van(it) }.forEach { n ->
                    val al = samen[n.id]
                    if (hier == null || (n.vuil > 0 && (al == null || al.vuil == 0))) samen[n.id] = n
                }
                schrijf(bestand, hier?.first ?: data.optLong("cursor"), samen.values)
            }
        }
        true
    }.getOrElse { if (it is CancellationException) throw it; false }

    private fun leesVoorkeuren() {
        kaarten = prefs.getString("weergave", "kaarten") != "lijst"
        volgorde = Volgorde.entries.firstOrNull { it.id == prefs.getString("volgorde", null) } ?: Volgorde.Bewerkt
    }

    fun zetThema(t: String) { thema = t; prefs.edit().putString("thema", t).apply() }
    fun zetKaarten(aan: Boolean) { kaarten = aan; prefs.edit().putString("weergave", if (aan) "kaarten" else "lijst").apply() }
    fun zetVolgorde(v: Volgorde) { volgorde = v; prefs.edit().putString("volgorde", v.id).apply() }

    val wachtenden: Int by derivedStateOf { notities.values.count { it.vuil > 0 } }

    fun logUit() {
        viewModelScope.launch {
            runCatching { Server.vraag("logout", "POST") }
            ik?.id?.let { id -> withContext(schrijver) { bestand(id).delete() } }
            uitgelogd()
        }
    }

    /** Terug naar inloggen. Het bestand met notities blijft staan (behalve na zelf uitloggen): er kan nog iets onverstuurds in zitten. */
    private fun uitgelogd() {
        val context = getApplication<Application>()
        bewaarTaak?.cancel()
        syncTaak?.cancel()
        Sessie.bewaar(context, null)
        prefs.edit().remove("ik").apply()
        ik = null
        notities.clear()
        cursor = 0
        openId = null; blad = null; zoek = ""; label = null; overzicht = Overzicht.Notities; lezen = emptySet()
        beeld = Beeld.Inloggen
        Thread { Herinneringen.replace(context, "[]") }.start()
    }

    // ---------- Opslag op het toestel ----------

    @OptIn(ExperimentalCoroutinesApi::class)
    private val schrijver = Dispatchers.IO.limitedParallelism(1)
    private var bewaarTaak: Job? = null

    private fun bestand(id: Long) = File(getApplication<Application>().filesDir, "notities-$id.json")

    private fun lees(f: File): Pair<Long, List<Notitie>>? = runCatching {
        val o = JSONObject(AtomicFile(f).readFully().decodeToString())
        o.optLong("cursor") to o.getJSONArray("notes").objecten().map { Notitie.van(it) }
    }.getOrNull()

    private fun schrijf(f: File, cursor: Long, alle: Collection<Notitie>) {
        val a = AtomicFile(f)
        val uit = a.startWrite()
        try {
            uit.write(json("cursor" to cursor, "notes" to JSONArray(alle.map { it.json() })).toString().toByteArray())
            a.finishWrite(uit)
        } catch (e: Exception) {
            a.failWrite(uit)
            throw e
        }
    }

    private suspend fun leesBestand(id: Long) {
        val data = withContext(schrijver) { lees(bestand(id)) }
        notities.clear()
        data?.second?.forEach { notities[it.id] = it }
        cursor = data?.first ?: 0
    }

    fun bewaar(meteen: Boolean = false) {
        val id = ik?.id ?: return
        if (beeld != Beeld.Notities) return
        bewaarTaak?.cancel()
        bewaarTaak = viewModelScope.launch {
            if (!meteen) delay(300)
            schrijfNu(id)
        }
    }

    private suspend fun schrijfNu(id: Long) {
        val alle = notities.values.toList()
        val tot = cursor
        withContext(schrijver) { runCatching { schrijf(bestand(id), tot, alle) } }
    }

    // ---------- Wijzigen ----------

    /** Elke wijziging: bewaren, als "nog niet verstuurd" merken en straks synchroniseren. */
    fun wijzig(id: String, tijd: Boolean = false, hoe: (Notitie) -> Notitie) {
        val oud = notities[id] ?: return
        val nieuw = hoe(oud)
        zet(nieuw.copy(vuil = oud.vuil + 1, bewerkt = if (tijd) System.currentTimeMillis() else nieuw.bewerkt))
        if (oud.herinner != nieuw.herinner || ((oud.herinner != null) && (oud.titel != nieuw.titel || oud.leeft != nieuw.leeft || oud.archief != nieuw.archief))) planHerinneringen()
    }

    private fun zet(n: Notitie) {
        notities[n.id] = n
        bewaar()
        plan(1200)
    }

    fun nieuw(lijst: Boolean = overzicht == Overzicht.Lijsten, titel: String = "", tekst: String = "", labels: List<String>? = null): String {
        if (overzicht != Overzicht.Notities && overzicht != Overzicht.Lijsten) overzicht = Overzicht.Notities
        sluitNotitie()
        val t = System.currentTimeMillis()
        val inhoud = titel.isNotEmpty() || tekst.isNotEmpty()
        val n = Notitie(Notitie.nieuwId(), titel, if (lijst) naarLijst(tekst) else tekst, lijst, labels = labels ?: listOfNotNull(label), gemaakt = t, bewerkt = t, vuil = if (inhoud) 1 else 0)
        // Een lege notitie bewaren of versturen we pas als er iets in staat.
        if (inhoud) zet(n) else notities[n.id] = n
        zoek = ""
        openId = n.id
        scherpOp = if (titel.isEmpty()) Scherp.Titel else null
        return n.id
    }

    fun openNotitie(id: String) {
        if (id == openId || id !in notities) return
        sluitNotitie()
        scherpOp = null
        openId = id
    }

    fun sluitNotitie() {
        val id = openId ?: return
        openId = null
        // Lege notitie verlaten? Dan hoeft hij niet te blijven bestaan.
        val n = notities[id] ?: return
        if (n.weg == null && !n.vanAnder && n.titel.isBlank() && n.herinner == null && items(n.tekst).all { it.tekst.isBlank() } && n.tekst.replace(Regex("\\[[ x]]"), "").isBlank()) wis(n)
    }

    /** Definitief weg. */
    fun wis(n: Notitie) {
        if (n.rev == 0L) {
            notities.remove(n.id) // nooit verstuurd: alleen hier weghalen
            bewaar()
        } else wijzig(n.id, tijd = true) { it.copy(gewist = true, titel = "", tekst = "", labels = emptyList(), herinner = null) }
        if (n.herinner != null) planHerinneringen()
    }

    private fun leegOudePrullenbak() {
        val grens = System.currentTimeMillis() - PRULLENBAK_DAGEN * DAG_MS
        notities.values.filter { !it.gewist && it.weg != null && it.weg < grens }.forEach { wis(it) }
    }

    fun leegPrullenbak() {
        notities.values.filter { !it.gewist && it.weg != null }.forEach { if (it.id == openId) openId = null; wis(it) }
        meldingen.toon("Prullenbak geleegd")
    }

    fun naarPrullenbak(n: Notitie) {
        if (n.id == openId) sluitNotitie()
        if (n.vanAnder) {
            wis(n)
            meldingen.toon("Weggehaald uit je notities (blijft bij ${n.eigenaar.orEmpty().substringBefore(' ')})")
            return
        }
        if (n.id !in notities) return // was leeg en is al weg
        wijzig(n.id) { it.copy(weg = System.currentTimeMillis(), vast = false) }
        meldingen.toon("Naar de prullenbak", "Ongedaan maken") { wijzig(n.id) { it.copy(weg = null, vast = n.vast) } }
    }

    fun archiveer(n: Notitie, aan: Boolean) {
        if (aan && n.id == openId) sluitNotitie()
        if (n.id !in notities) return
        wijzig(n.id) { it.copy(archief = if (aan) System.currentTimeMillis() else null, vast = if (aan) false else it.vast) }
        if (aan) meldingen.toon("Gearchiveerd", "Ongedaan maken") { wijzig(n.id) { it.copy(archief = null, vast = n.vast) } }
        else meldingen.toon("Terug in je notities")
    }

    fun zetTerug(n: Notitie) {
        wijzig(n.id) { it.copy(weg = null) }
        overzicht = if (n.archief != null) Overzicht.Archief else Overzicht.Notities
        openNotitie(n.id)
        meldingen.toon("Teruggezet")
    }

    fun definitief(n: Notitie) {
        if (n.id == openId) openId = null
        wis(n)
        meldingen.toon("Definitief verwijderd")
    }

    fun vast(n: Notitie) {
        wijzig(n.id) { it.copy(vast = !n.vast) }
        meldingen.toon(if (n.vast) "Losgemaakt" else "Vastgepind")
    }

    fun omzetten(n: Notitie) = wijzig(n.id, tijd = true) { it.copy(lijst = !n.lijst, tekst = if (n.lijst) items(it.tekst).alsTekst() else naarLijst(it.tekst)) }

    fun kopie(n: Notitie) {
        val t = System.currentTimeMillis()
        val k = n.copy(
            id = Notitie.nieuwId(), titel = if (n.titel.isEmpty()) "" else "${n.titel} (kopie)", vast = false, herinner = null, weg = null, archief = null,
            gemaakt = t, bewerkt = t, rev = 0, vuil = 1, eigenaar = null, magSchrijven = true, gedeeld = 0,
        )
        if (overzicht != Overzicht.Lijsten) overzicht = Overzicht.Notities
        zet(k)
        openNotitie(k.id)
        meldingen.toon("Kopie gemaakt")
    }

    /** Een item afvinken, ook vanaf de kaart in het overzicht. */
    fun vink(id: String, nr: Int) = wijzig(id, tijd = true) { n ->
        n.copy(tekst = items(n.tekst).mapIndexed { i, it -> if (i == nr) it.copy(klaar = !it.klaar) else it }.alsTekst())
    }

    fun leesstand(id: String, aan: Boolean) { lezen = if (aan) lezen + id else lezen - id }

    fun dagnotitie() {
        val nu = LocalDateTime.now()
        val dag = DAGEN[nu.dayOfWeek.value - 1].replaceFirstChar { it.uppercase() }
        val titel = "$dag ${nu.dayOfMonth} ${MAANDEN[nu.monthValue - 1]} ${nu.year}"
        val uur = "${nu.toLocalTime().uur()} "
        val al = notities.values.firstOrNull { it.leeft && it.titel == titel && "Dagboek" in it.labels }
        if (al == null) nieuw(false, titel, uur, listOf("Dagboek"))
        else {
            overzicht = if (al.archief != null) Overzicht.Archief else Overzicht.Notities
            openNotitie(al.id)
            wijzig(al.id, tijd = true) { it.copy(tekst = "${it.tekst.trimEnd()}\n\n$uur") }
        }
        openId?.let { leesstand(it, false) }
        scherpOp = Scherp.Eind
    }

    fun pdfNaarNotitie(info: PdfInfo) {
        viewModelScope.launch {
            val tekst = withContext(Dispatchers.IO) { Pdf.text(info.id) }.replace(Regex("[ \\t]+\\n"), "\n").replace(Regex("\\n{3,}"), "\n\n").trim()
            pdf = null
            val naam = info.naam.replace(Regex("(?i)\\.pdf$"), "")
            nieuw(false, naam, tekst.ifEmpty { "Uit de PDF “${info.naam}”. De tekst kon niet worden uitgelezen; tik hier om je eigen aantekeningen te schrijven." }, listOf("PDF"))
            meldingen.toon(if (tekst.isEmpty()) "Notitie gemaakt" else "Notitie gemaakt met de tekst uit de PDF")
        }
    }

    fun alsMarkdown(): String = notities.values.filter { it.leeft }.sortedByDescending { it.bewerkt }.joinToString("\n\n---\n\n") { n ->
        val over = listOfNotNull(n.labels.takeIf { it.isNotEmpty() }?.let { "Labels: ${it.joinToString(", ")}" }, "Bewerkt: ${wanneer(n.bewerkt, true)}").joinToString(" · ")
        val tekst = if (n.lijst) items(n.tekst).joinToString("\n") { "- [${if (it.klaar) "x" else " "}] ${it.tekst}" } else n.tekst
        "# ${n.naam}\n\n_${over}_\n\n$tekst"
    }

    // ---------- Overzicht ----------

    fun kies(o: Overzicht) {
        overzicht = o
        if (o == Overzicht.Prullenbak) label = null
        sluitNotitie()
    }

    val labels: List<String> by derivedStateOf { notities.values.filter { it.leeft }.flatMap { it.labels }.distinct().sortedWith(OP_NAAM) }

    val zichtbaar: List<Notitie> by derivedStateOf {
        val q = plat(zoek.trim())
        val o = overzicht
        val l = label
        val op: Comparator<Notitie> = when (volgorde) {
            Volgorde.Bewerkt -> compareByDescending { it.bewerkt }
            Volgorde.Gemaakt -> compareByDescending { it.gemaakt }
            Volgorde.Titel -> Comparator { a, b -> OP_NAAM.compare(a.titel, b.titel) }
        }
        notities.values.filter { n ->
            when (o) {
                Overzicht.Prullenbak -> !n.gewist && n.weg != null
                Overzicht.Archief -> n.leeft && n.archief != null
                Overzicht.Gepland -> n.leeft && n.herinner != null
                Overzicht.Lijsten -> n.leeft && n.archief == null && n.lijst
                Overzicht.Gedeeld -> n.leeft && (n.vanAnder || n.gedeeld > 0)
                Overzicht.Notities -> n.leeft && (n.archief == null || q.isNotEmpty())
            } && (l == null || l in n.labels) && (q.isEmpty() || plat("${n.titel}\n${n.tekst}\n${n.labels.joinToString(" ")}").contains(q))
        }.sortedWith(
            when (o) {
                Overzicht.Prullenbak -> compareByDescending { it.weg }
                Overzicht.Gepland -> compareBy { it.herinner }
                Overzicht.Archief -> op
                else -> compareByDescending<Notitie> { it.vast }.then(op)
            }
        )
    }

    /** Vanuit een melding: de notitie openen, in het overzicht waar hij in staat. */
    fun volg(id: String) {
        val n = notities[id] ?: return
        blad = null
        pdf = null
        overzicht = if (n.weg != null) Overzicht.Prullenbak else if (n.archief != null) Overzicht.Archief else if (overzicht == Overzicht.Gepland) overzicht else Overzicht.Notities
        openNotitie(id)
    }

    // ---------- Labels ----------

    fun hernoemLabel(oud: String, nieuw: String?) {
        if (label == oud) label = nieuw
        notities.values.filter { !it.gewist && oud in it.labels }.forEach { n ->
            wijzig(n.id) { it.copy(labels = it.labels.mapNotNull { l -> if (l == oud) nieuw else l }.distinct()) }
        }
        meldingen.toon(if (nieuw == null) "Label “$oud” verwijderd" else "Hernoemd naar “$nieuw”")
    }

    // ---------- Herinneringen ----------

    fun herinner(id: String, om: Long?) {
        wijzig(id) { it.copy(herinner = om) }
        nu = System.currentTimeMillis()
        meldingen.toon(if (om == null) "Herinnering weggehaald" else "Herinnering ${straks(om)}")
        if (om != null) wilMelden++
    }

    private var planTaak: Job? = null
    private fun planHerinneringen() {
        planTaak?.cancel()
        planTaak = viewModelScope.launch {
            delay(400)
            val nu = System.currentTimeMillis()
            val lijst = notities.values.filter { it.leeft && it.archief == null && it.herinner != null && it.herinner > nu - 60_000 }
                .map { json("id" to it.id, "at" to it.herinner, "title" to it.naam, "text" to it.voorproef()) }
            withContext(Dispatchers.IO) { Herinneringen.replace(getApplication(), JSONArray(lijst).toString()) }
            if (lijst.isNotEmpty()) wilMelden++
        }
    }

    // ---------- Synchroniseren ----------

    var online by mutableStateOf(true)
        private set
    var mislukt by mutableStateOf(false)
        private set
    var bezig by mutableStateOf(false)
        private set
    private var nogEens = false
    private var syncTaak: Job? = null

    fun staat(): String = when {
        !online -> if (wachtenden > 0) "Offline · $wachtenden nog niet online opgeslagen" else "Offline · alles staat op dit toestel"
        mislukt -> "Synchroniseren mislukt, nieuwe poging volgt"
        bezig || wachtenden > 0 -> "Synchroniseren…"
        else -> "Alles is gesynchroniseerd"
    }

    private fun plan(ms: Long) {
        syncTaak?.cancel()
        syncTaak = viewModelScope.launch { delay(ms); stuur() }
    }

    fun stuur() {
        if (ik == null || beeld != Beeld.Notities) return
        // Los van syncTaak: typen tijdens het versturen mag het versturen niet afbreken.
        viewModelScope.launch { wisselUit() }
    }

    suspend fun wisselUit() {
        val wie = ik?.id ?: return
        if (bezig) { nogEens = true; return }
        bezig = true
        nogEens = false
        try {
            var meer = true
            while (meer) {
                val vuil = notities.values.filter { it.vuil > 0 }.take(100)
                val r = Server.obj("sync", "POST", json("since" to cursor, "changes" to JSONArray(vuil.map { it.veranderd() })))
                if (ik?.id != wie) return // ondertussen uitgelogd
                val nieuw = withContext(Dispatchers.Default) { r.optJSONArray("notes").objecten().map { Notitie.van(it) } }
                for (v in vuil) notities[v.id]?.let { if (it.vuil == v.vuil) notities[v.id] = it.copy(vuil = 0) }
                if ((r.optJSONArray("conflicts")?.length() ?: 0) > 0) meldingen.toon("Een notitie was ook op een ander apparaat gewijzigd. Je versie staat ernaast als kopie.")
                neemAan(nieuw)
                cursor = r.optLong("cursor", cursor)
                meer = r.optBoolean("more") || (vuil.size == 100 && notities.values.any { it.vuil > 0 })
            }
            mislukt = false
            online = true
            bewaar(meteen = true)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (e is ServerFout && e.status == 401) {
                bewaarTaak?.cancel()
                schrijfNu(wie)
                uitgelogd()
                return
            }
            if (e is ServerFout) { mislukt = true; online = true } else online = false
            plan(if (online) 15_000 else 30_000)
        } finally {
            bezig = false
            if (nogEens && ik != null) plan(300)
        }
    }

    private fun neemAan(lijst: List<Notitie>) {
        var klok = false
        for (s in lijst) {
            val hier = notities[s.id]
            if (hier?.herinner != null || s.herinner != null) klok = true
            if (hier != null && hier.vuil > 0) notities[s.id] = hier.copy(rev = s.rev) // tijdens het versturen verder getypt: dat gaat de volgende keer mee
            else if (s.gewist) { notities.remove(s.id); if (openId == s.id) openId = null }
            else notities[s.id] = s.copy(vuil = 0)
        }
        if (klok) planHerinneringen()
    }
}
