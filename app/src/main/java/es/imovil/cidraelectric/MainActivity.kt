package es.imovil.cidraelectric

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SearchView
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.setupActionBarWithNavController
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModel
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModelFactory
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var puntosViewModel: PuntosViewModel
    private var searchMenuItem: MenuItem? = null
    private var mapaMenuItem: MenuItem? = null
    private var refreshMenuItem: MenuItem? = null
    private var ocultarBuscador = false
    private val esTablet by lazy { resources.getBoolean(R.bool.is_tablet) }
    private var destinoActualId: Int = 0
    // Evita que los listeners reaccionen a cambios programáticos del SearchView
    private var colapsoProgramatico = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        val app = application as CidraElectricApp
        puntosViewModel = ViewModelProvider(
            this,
            PuntosViewModelFactory(app.puntosRepository, app.preferenciasUsuario, app.networkMonitor),
        )[PuntosViewModel::class.java]

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)

        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController
        val appBarConfiguration = AppBarConfiguration(navController.graph)
        setupActionBarWithNavController(navController, appBarConfiguration)

        navController.addOnDestinationChangedListener(destinoListener)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private val destinoListener = NavController.OnDestinationChangedListener { _, destination, _ ->
        destinoActualId = destination.id
        val esDetalle = destination.id == R.id.detallePuntoFragment
        val esAcercaDe = destination.id == R.id.acercaDeFragment
        ocultarBuscador = esDetalle || esAcercaDe

        mapaMenuItem?.isVisible = esTablet && destination.id == R.id.listaPuntosFragment
        refreshMenuItem?.isVisible = destination.id == R.id.listaPuntosFragment ||
            destination.id == R.id.mapaPuntosFragment

        val item = searchMenuItem ?: return@OnDestinationChangedListener

        if (ocultarBuscador) {
            if (item.isActionViewExpanded) {
                colapsoProgramatico = true
                item.collapseActionView()
                colapsoProgramatico = false
            }
            item.isVisible = false
        } else {
            item.isVisible = true
            val query = puntosViewModel.busquedaActual()
            if (query.isNotEmpty()) {
                colapsoProgramatico = true
                item.expandActionView()
                (item.actionView as? SearchView)?.setQuery(query, false)
                colapsoProgramatico = false
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        val searchItem = menu.findItem(R.id.action_search)
        searchMenuItem = searchItem
        searchItem.isVisible = !ocultarBuscador

        mapaMenuItem = menu.findItem(R.id.action_mapa).also { item ->
            item.isVisible = esTablet && destinoActualId == R.id.listaPuntosFragment
        }

        refreshMenuItem = menu.findItem(R.id.action_refresh).also { item ->
            item.isVisible = destinoActualId == R.id.listaPuntosFragment ||
                destinoActualId == R.id.mapaPuntosFragment
        }
        val view = searchItem.actionView as SearchView
        view.queryHint = getString(R.string.mapa_busqueda_hint)
        view.maxWidth = Int.MAX_VALUE

        val query = puntosViewModel.busquedaActual()
        if (query.isNotEmpty() && !ocultarBuscador) {
            searchItem.expandActionView()
            view.setQuery(query, false)
        }

        view.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                if (colapsoProgramatico) return true
                puntosViewModel.actualizarBusqueda(query)
                return true
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                if (colapsoProgramatico) return true
                puntosViewModel.actualizarBusqueda(newText)
                return true
            }
        })

        view.setOnCloseListener {
            if (!colapsoProgramatico) {
                puntosViewModel.actualizarBusqueda("")
            }
            false
        }

        // Restaura el texto si llega después de inflar el menú (DataStore es async)
        puntosViewModel.busquedaTexto.observe(this) { texto ->
            if (texto.isNullOrEmpty() || ocultarBuscador) return@observe
            val actual = view.query?.toString().orEmpty()
            if (actual == texto) return@observe
            colapsoProgramatico = true
            searchItem.expandActionView()
            view.setQuery(texto, false)
            view.clearFocus()
            colapsoProgramatico = false
        }

        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_idioma -> {
                mostrarDialogoIdioma()
                true
            }
            R.id.action_tema -> {
                mostrarDialogoTema()
                true
            }
            R.id.action_acerca_de -> {
                navegarAAcercaDe()
                true
            }
            R.id.action_mapa -> {
                navegarAlMapa()
                true
            }
            R.id.action_refresh -> {
                puntosViewModel.refreshPuntos()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun mostrarDialogoTema() {
        val etiquetas = arrayOf(
            getString(R.string.tema_opcion_sistema),
            getString(R.string.tema_opcion_claro),
            getString(R.string.tema_opcion_oscuro),
        )
        val modos = intArrayOf(
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
            AppCompatDelegate.MODE_NIGHT_NO,
            AppCompatDelegate.MODE_NIGHT_YES,
        )
        val modoActual = AppCompatDelegate.getDefaultNightMode()
        val indiceMarcado = modos.indexOf(modoActual).let { if (it < 0) 0 else it }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.tema_dialog_titulo)
            .setSingleChoiceItems(etiquetas, indiceMarcado) { dialog, indice ->
                val modoElegido = modos[indice]
                AppCompatDelegate.setDefaultNightMode(modoElegido)
                val prefs = (application as CidraElectricApp).preferenciasUsuario
                lifecycleScope.launch { prefs.setTema(modoElegido) }
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun navegarAAcercaDe() {
        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController
        if (navController.currentDestination?.id != R.id.acercaDeFragment) {
            navController.navigate(R.id.acercaDeFragment)
        }
    }

    private fun navegarAlMapa() {
        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController
        val actionId = R.id.action_listaPuntosFragment_to_mapaPuntosFragment
        if (navController.currentDestination?.getAction(actionId) != null) {
            navController.navigate(actionId)
        } else {
            navController.navigate(R.id.mapaPuntosFragment)
        }
    }

    private fun mostrarDialogoIdioma() {
        val etiquetas = arrayOf(
            getString(R.string.idioma_opcion_sistema),
            getString(R.string.idioma_opcion_es),
            getString(R.string.idioma_opcion_en),
        )
        val tags = arrayOf("", "es", "en")

        val seleccionActual = AppCompatDelegate.getApplicationLocales()
        val tagActual = if (seleccionActual.isEmpty) "" else seleccionActual[0]?.language.orEmpty()
        val indiceMarcado = tags.indexOf(tagActual).coerceAtLeast(0)

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.idioma_dialog_titulo)
            .setSingleChoiceItems(etiquetas, indiceMarcado) { dialog, indice ->
                val tagElegido = tags[indice]
                val locales = if (tagElegido.isEmpty()) {
                    LocaleListCompat.getEmptyLocaleList()
                } else {
                    LocaleListCompat.forLanguageTags(tagElegido)
                }
                AppCompatDelegate.setApplicationLocales(locales)
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onSupportNavigateUp(): Boolean {
        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController
        return navController.navigateUp() || super.onSupportNavigateUp()
    }
}
