package nl.timvanbergen.notities

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.text.Collator
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

const val PRULLENBAK_DAGEN = 30
const val DAG_MS = 86_400_000L

/** Eén notitie of lijst. Een wijziging is altijd een nieuwe kopie, zie Notitiestand.wijzig. */
data class Notitie(
    val id: String,
    val titel: String = "",
    val tekst: String = "",
    val lijst: Boolean = false,
    val vast: Boolean = false,
    val labels: List<String> = emptyList(),
    val kleur: String = "",
    val archief: Long? = null,
    val herinner: Long? = null,
    val weg: Long? = null,
    val gewist: Boolean = false,
    val gemaakt: Long = 0,
    val bewerkt: Long = 0,
    /** Versie op de server; 0 = nog nooit verstuurd. */
    val rev: Long = 0,
    /** Aantal wijzigingen sinds de laatste keer versturen. */
    val vuil: Int = 0,
    val eigenaar: String? = null,
    val magSchrijven: Boolean = true,
    val gedeeld: Int = 0,
) {
    val leeft get() = !gewist && weg == null
    /** Gedeeld door iemand anders. */
    val vanAnder get() = eigenaar != null
    val alleenLezen get() = weg != null || (vanAnder && !magSchrijven)
    val naam get() = titel.trim().ifEmpty { if (lijst) "Lijst zonder titel" else "Notitie zonder titel" }

    fun json(): JSONObject = veranderd().put("rev", rev).put("dirty", vuil)
        .put("owner_name", eigenaar ?: JSONObject.NULL).put("can_write", magSchrijven).put("shared_count", gedeeld)

    /** Zoals de server een wijziging wil hebben. */
    fun veranderd(): JSONObject = json(
        "id" to id, "base_rev" to rev, "title" to titel, "body" to tekst, "kind" to if (lijst) "lijst" else "tekst", "pinned" to vast,
        "labels" to JSONArray(labels), "color" to kleur, "archived_at" to archief, "remind_at" to herinner, "deleted_at" to weg,
        "purged" to gewist, "created_at" to gemaakt, "updated_at" to bewerkt,
    )

    companion object {
        fun nieuwId(): String = Base64.encodeToString(ByteArray(15).also { SecureRandom().nextBytes(it) }, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        private fun JSONObject.tijd(naam: String): Long? = if (isNull(naam)) null else optLong(naam).takeIf { it > 0 }
        private fun JSONObject.ja(naam: String, anders: Boolean = false): Boolean = when (val v = opt(naam)) {
            is Boolean -> v
            is Number -> v.toInt() != 0
            else -> anders
        }

        fun van(o: JSONObject) = Notitie(
            id = o.getString("id"),
            titel = o.tekst("title"),
            tekst = o.tekst("body"),
            lijst = o.tekst("kind") == "lijst",
            vast = o.ja("pinned"),
            labels = o.optJSONArray("labels")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList(),
            kleur = o.tekst("color"),
            archief = o.tijd("archived_at"),
            herinner = o.tijd("remind_at"),
            weg = o.tijd("deleted_at"),
            gewist = o.ja("purged"),
            gemaakt = o.optLong("created_at"),
            bewerkt = o.optLong("updated_at"),
            rev = o.optLong("rev"),
            vuil = o.optInt("dirty"),
            eigenaar = o.tekst("owner_name").ifEmpty { null },
            magSchrijven = o.ja("can_write", true),
            gedeeld = o.optInt("shared_count"),
        )
    }
}

// ---------- Lijsten: elke regel is "[ ] tekst" of "[x] tekst" ----------

data class Item(val klaar: Boolean, val tekst: String)

private val ITEM = Regex("^\\[( |x)] ?(.*)$")

fun items(tekst: String): List<Item> = if (tekst.isEmpty()) emptyList() else tekst.split('\n').map { regel ->
    ITEM.find(regel)?.let { Item(it.groupValues[1] == "x", it.groupValues[2]) } ?: Item(false, regel)
}

fun List<Item>.alsTekst() = joinToString("\n") { "[${if (it.klaar) "x" else " "}] ${it.tekst.replace('\n', ' ')}" }

/** Tekst wordt een lijst: elke regel een item, zonder de tekens die er al voor stonden. */
fun naarLijst(tekst: String): String = tekst.split('\n').filter { it.isNotBlank() }.map { r ->
    Item(
        Regex("^\\s*(?:[-*]\\s+)?\\[[xX]]").containsMatchIn(r),
        r.replace(Regex("^\\s*([-*•]|\\d+[.)])\\s+"), "").replace(Regex("^\\s*\\[[ xX]]\\s?"), ""),
    )
}.alsTekst()

// ---------- Tekst ----------

private val ACCENTEN = Regex("\\p{Mn}+")

/** Zonder accenten en hoofdletters, om in te zoeken. */
fun plat(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(ACCENTEN, "").lowercase()

private val KAAL = listOf(
    Regex("(?m)^\\s*(?:[-*]\\s+)?\\[[ xX]]\\s*$") to "",
    Regex("(?m)^\\s*(?:[-*]\\s+)?\\[ ]\\s?") to "☐ ",
    Regex("(?m)^\\s*(?:[-*]\\s+)?\\[[xX]]\\s?") to "☑ ",
    Regex("(?m)^[ \\t]*[-*]\\s+") to "• ",
    Regex("(?m)^#{1,3}\\s+") to "",
    Regex("\\*\\*([^*]+)\\*\\*") to "$1",
    Regex("(^|\\s)[*_]([^*_\\n]+)[*_]") to "$1$2",
    Regex("\\[([^]]+)]\\([^)]+\\)") to "$1",
    Regex("(?m)^>\\s?") to "",
    Regex("`") to "",
)

/** Platte tekst voor kaartjes: zonder opmaaktekens. */
fun kaal(s: String): String = KAAL.fold(s) { t, (r, door) -> r.replace(t, door) }

fun Notitie.voorproef(): String {
    if (lijst) {
        val i = items(tekst).filter { it.tekst.isNotBlank() }
        if (i.isEmpty()) return "Lege lijst"
        return "${i.count { it.klaar }}/${i.size} · ${i.filter { !it.klaar }.joinToString(", ") { it.tekst.trim() }.ifEmpty { "alles afgevinkt" }}"
    }
    return kaal(tekst.take(2000)).split('\n').map { it.trim() }.filter { it.isNotEmpty() }.take(3).joinToString(" · ").ifEmpty { "Geen tekst" }
}

/** Zoals je hem met iemand deelt. */
fun Notitie.deeltekst(): String = listOf(titel, leesbaar(lijst, tekst)).filter { it.isNotEmpty() }.joinToString("\n\n")

fun leesbaar(lijst: Boolean, tekst: String) = if (lijst) items(tekst).joinToString("\n") { "${if (it.klaar) "☑" else "☐"} ${it.tekst}" } else tekst

val OP_NAAM: Comparator<String> = Collator.getInstance(java.util.Locale.forLanguageTag("nl-NL")).let { c -> Comparator { a, b -> c.compare(a, b) } }

fun woorden(s: String): Int {
    var n = 0
    var in_ = false
    for (c in s) { if (c.isWhitespace()) in_ = false else if (!in_) { in_ = true; n++ } }
    return n
}

// ---------- Tijd ----------

private val MND = listOf("jan", "feb", "mrt", "apr", "mei", "jun", "jul", "aug", "sep", "okt", "nov", "dec")
val MAANDEN = listOf("januari", "februari", "maart", "april", "mei", "juni", "juli", "augustus", "september", "oktober", "november", "december")
val DAGEN = listOf("maandag", "dinsdag", "woensdag", "donderdag", "vrijdag", "zaterdag", "zondag")

fun moment(t: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(t), ZoneId.systemDefault())
fun LocalDateTime.ms(): Long = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
fun LocalTime.uur() = "%02d:%02d".format(hour, minute)

/** Wanneer iets is bewerkt: "14:05", "gisteren", "3 nov". */
fun wanneer(t: Long, lang: Boolean = false): String {
    val m = moment(t)
    val d = m.toLocalDate()
    val nu = LocalDate.now()
    val u = m.toLocalTime().uur()
    if (d >= nu) return if (lang) "vandaag $u" else u
    if (d == nu.minusDays(1)) return if (lang) "gisteren $u" else "gisteren"
    val datum = "${d.dayOfMonth} ${MND[d.monthValue - 1]}" + if (d.year != nu.year) " ${d.year}" else ""
    return if (lang) "$datum $u" else datum
}

/** Voor herinneringen, ook vooruit: "morgen 09:00", "vr 14 nov 18:00". */
fun straks(t: Long): String {
    val m = moment(t)
    val d = m.toLocalDate()
    val nu = LocalDate.now()
    val u = m.toLocalTime().uur()
    val dag = DAGEN[d.dayOfWeek.value - 1]
    return when {
        d == nu -> "vandaag $u"
        d == nu.plusDays(1) -> "morgen $u"
        d == nu.minusDays(1) -> "gisteren $u"
        d > nu && d < nu.plusDays(6) -> "$dag $u"
        else -> "${dag.take(2)} ${d.dayOfMonth} ${MND[d.monthValue - 1]}${if (d.year != nu.year) " ${d.year}" else ""} $u"
    }
}

fun komende(dag: DayOfWeek): LocalDate = LocalDate.now().with(java.time.temporal.TemporalAdjusters.next(dag))

// ---------- Tekst bewerken ----------

/** Nieuwe tekst met de cursor of selectie. */
class Bewerking(val tekst: String, val van: Int, val tot: Int = van)

private val MERK = Regex("^(\\s*)([-*•]|\\d+[.)]|\\[[ x]]|[-*] \\[[ x]])\\s")

/**
 * Net op Enter gedrukt op [pos] (net na de nieuwe regel)? Dan gaat een opsomming, nummering of
 * afvinklijst door op de volgende regel; op een leeg punt stopt hij juist.
 */
fun regelDoor(tekst: String, pos: Int): Bewerking? {
    val eind = pos - 1
    if (eind < 0 || tekst[eind] != '\n') return null
    val begin = tekst.lastIndexOf('\n', eind - 1) + 1
    if (begin > eind) return null
    val regel = tekst.substring(begin, eind)
    val m = MERK.find(regel) ?: return null
    if (regel.trim() == m.value.trim()) return Bewerking(tekst.removeRange(begin, pos), begin)
    var merk = m.groupValues[2]
    Regex("^\\d+").find(merk)?.let { merk = "${(it.value.toLongOrNull() ?: 0) + 1}${merk.last()}" }
    val erbij = "${m.groupValues[1]}${merk.replace("[x]", "[ ]")} "
    return Bewerking(tekst.substring(0, pos) + erbij + tekst.substring(pos), pos + erbij.length)
}

enum class Opmaak(val label: String) { Vet("Vet"), Schuin("Schuin"), Kop("Kop"), Punt("Opsomming"), Vakje("Afvinkvakje"), Citaat("Citaat"), Link("Link") }

fun opmaken(tekst: String, van: Int, tot: Int, soort: Opmaak): Bewerking {
    val keuze = tekst.substring(van, tot)
    fun om(merk: String, anders: String): Bewerking {
        val t = keuze.ifEmpty { anders }
        return Bewerking(tekst.replaceRange(van, tot, "$merk$t$merk"), van + merk.length, van + merk.length + t.length)
    }
    fun voor(merk: String): Bewerking {
        val begin = if (van == 0) 0 else tekst.lastIndexOf('\n', van - 1) + 1
        val eind = tekst.indexOf('\n', tot).let { if (it < 0) tekst.length else it }
        val regels = tekst.substring(begin, eind).split('\n')
        val al = regels.all { it.startsWith(merk) }
        val nieuw = regels.joinToString("\n") { if (al) it.substring(merk.length) else merk + it }
        return Bewerking(tekst.replaceRange(begin, eind, nieuw), begin + nieuw.length)
    }
    return when (soort) {
        Opmaak.Vet -> om("**", "vet")
        Opmaak.Schuin -> om("*", "schuin")
        Opmaak.Kop -> voor("## ")
        Opmaak.Punt -> voor("- ")
        Opmaak.Vakje -> voor("[ ] ")
        Opmaak.Citaat -> voor("> ")
        Opmaak.Link -> {
            val t = keuze.ifEmpty { "linktekst" }
            val bij = van + t.length + 3
            Bewerking(tekst.replaceRange(van, tot, "[$t](https://)"), bij, bij + 8)
        }
    }
}
