package nl.timvanbergen.notities

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.timvanbergen.notities.ui.LocalMenu
import nl.timvanbergen.notities.ui.LocalPalet
import nl.timvanbergen.notities.ui.MeldingLaag
import nl.timvanbergen.notities.ui.Menu
import nl.timvanbergen.notities.ui.MenuLaag
import nl.timvanbergen.notities.ui.Thema
import nl.timvanbergen.notities.ui.balkRuimte

/** Het enige venster van de app. Alles wat je ziet is Compose; wat het laat zien staat in [Notitiestand]. */
class MainActivity : ComponentActivity() {
    private val stand: Notitiestand by viewModels()

    // Toestemming voor meldingen (Android 13+).
    private val vraagMeldingen = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Server.start(this)

        // Tekenen tot onder status- en navigatiebalk.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false

        stand.begin()
        val eigen = window.decorView as ViewGroup
        setContent {
            val donker = when (stand.thema) { "licht" -> false; "donker" -> true; else -> isSystemInDarkTheme() }
            Thema(donker) {
                val p = LocalPalet.current
                CompositionLocalProvider(LocalMenu provides menu) {
                    val lichteIconen = donker || (stand.beeld == Beeld.Inloggen && stand.pdf == null)
                    LaunchedEffect(donker, lichteIconen) {
                        WindowCompat.getInsetsController(window, eigen).apply { isAppearanceLightStatusBars = !lichteIconen; isAppearanceLightNavigationBars = !lichteIconen }
                        window.setBackgroundDrawable(ColorDrawable(p.bg.toArgb()))
                        menu.donker = donker
                        menu.ververs()
                        // Wisselt de telefoon zelf van thema, dan zet Android de kleur van de klok daarna nog een keer terug.
                        delay(300)
                        WindowCompat.getInsetsController(window, eigen).apply { isAppearanceLightStatusBars = !isAppearanceLightStatusBars; isAppearanceLightStatusBars = !lichteIconen; isAppearanceLightNavigationBars = !lichteIconen }
                    }
                    Box(Modifier.fillMaxSize().background(p.bg)) {
                        when (stand.beeld) {
                            Beeld.Laden -> Unit
                            Beeld.Inloggen -> Inloggen(stand)
                            Beeld.Notities -> Hoofdscherm(stand, ::zoekUpdate)
                        }
                        stand.pdf?.let { Pdfscherm(stand, it) }
                        if (stand.beeld == Beeld.Notities) Bladen(stand, ::zoekUpdate)
                        MeldingLaag(stand.meldingen, balkRuimte())
                        MenuLaag(menu)
                    }
                }
            }
        }

        // Synchroniseren zolang de app in beeld is.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { stand.stuur(); delay(20_000) } }
        }
        // Zodra er een herinnering staat: eenmalig vragen of we meldingen mogen tonen.
        lifecycleScope.launch {
            snapshotFlow { stand.wilMelden }.drop(1).collect {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    vraagMeldingen.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        Herinneringen.channel(this)
        if (savedInstanceState == null) volg(intent)
        Updater.justUpdated(this)?.let { stand.meldingen.toon("Bijgewerkt naar versie $it") }
        Updater.checkQuietly(this)
    }

    private fun zoekUpdate() = Updater.check(this, manual = true)

    private val menu by lazy { Menu(window.decorView as ViewGroup) }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action != Intent.ACTION_MAIN) menu.sluit()
        volg(intent)
    }

    /** Vanuit een melding, een snelkoppeling, "Delen" in een andere app of een PDF. */
    private fun volg(intent: Intent?) {
        intent ?: return
        val uri = intent.data
        val notitie = intent.getStringExtra(Herinneringen.EXTRA_NOTE)
        when {
            notitie != null -> stand.zodraKlaar { stand.volg(notitie) }
            intent.action == Intent.ACTION_VIEW && uri != null -> lifecycleScope.launch {
                val info = withContext(Dispatchers.IO) { Pdf.open(applicationContext, uri) }
                if (info == null) stand.meldingen.toon("Deze PDF kon niet worden geopend") else { stand.blad = null; stand.pdf = info }
            }
            intent.action == ACTION_NEW -> stand.zodraKlaar {
                stand.blad = null
                stand.pdf = null
                when (intent.getStringExtra("kind")) { "dag" -> stand.dagnotitie(); "lijst" -> stand.nieuw(true); else -> stand.nieuw(false) }
            }
            intent.action == Intent.ACTION_SEND -> {
                val tekst = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
                val titel = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
                stand.zodraKlaar { stand.blad = null; stand.pdf = null; stand.nieuw(false, titel.replace('\n', ' ').take(300), tekst) }
            }
        }
    }

    /** Update is gedownload: zeggen dat hij erin gaat zodra je de app wegzet. */
    fun updateReady(name: String) = stand.meldingen.toon("Versie $name staat klaar en wordt geïnstalleerd zodra je de app sluit")

    override fun onResume() {
        super.onResume()
        inFront = true
        Updater.resume(this)
        Updater.checkQuietly(this)
    }

    override fun onPause() {
        super.onPause()
        inFront = false
    }

    override fun onStop() {
        super.onStop()
        stand.bewaar(meteen = true)
        stand.stuur()
        // Pas installeren als de app weg is: dan wordt niemand midden in een notitie onderbroken.
        Updater.installIfReady(this)
    }

    companion object {
        const val ACTION_NEW = "nl.timvanbergen.notities.NIEUW"
        @Volatile var inFront = false
    }
}
