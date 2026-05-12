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
    /**
     * `true` cuando el dispositivo cumple el qualifier `sw600dp` (tablet).
     * Lo cacheamos aquí porque tanto el listener de destino como el inflado
     * del menú lo consultan, y queremos un único punto de verdad.
     */
    private val esTablet by lazy { resources.getBoolean(R.bool.is_tablet) }
    private var destinoActualId: Int = 0

    /**
     * Activo mientras [destinoListener] colapsa o expande el SearchView de forma programática.
     * Sirve para que los listeners del SearchView no interpreten esos cambios como una acción
     * del usuario (lo que borraría la búsqueda guardada en el ViewModel al entrar al detalle).
     */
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

    /**
     * Oculta el SearchView de la toolbar cuando estamos en el detalle, donde no aplica.
     * Al volver al destino lista o mapa restaura el texto que tuviese el ViewModel,
     * para que la búsqueda persista atravesando el detalle.
     */
    private val destinoListener = NavController.OnDestinationChangedListener { _, destination, _ ->
        destinoActualId = destination.id
        val esDetalle = destination.id == R.id.detallePuntoFragment
        val esAcercaDe = destination.id == R.id.acercaDeFragment
        // El buscador solo tiene sentido en lista y mapa, no en el detalle de
        // un punto concreto ni en la pantalla "Acerca de".
        ocultarBuscador = esDetalle || esAcercaDe

        // En tablet ponemos "Mapa" como icono de la toolbar (solo cuando
        // estamos en la lista). En móvil el acceso al mapa sigue siendo el
        // FAB del fragment de lista, así que la acción del menú permanece
        // invisible.
        mapaMenuItem?.isVisible = esTablet && destination.id == R.id.listaPuntosFragment

        // "Refresh" sólo tiene sentido en pantallas que muestran datos de
        // red (la lista y el mapa). En el detalle y en "Acerca de" no hay
        // nada que recargar.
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
            val queryGuardada = puntosViewModel.busquedaActual()
            if (queryGuardada.isNotEmpty()) {
                colapsoProgramatico = true
                item.expandActionView()
                (item.actionView as? SearchView)?.setQuery(queryGuardada, false)
                colapsoProgramatico = false
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        val searchItem = menu.findItem(R.id.action_search)
        searchMenuItem = searchItem
        searchItem.isVisible = !ocultarBuscador

        // La acción "Mapa" solo tiene sentido en tablet y solo desde la lista.
        // El destino puede cambiar antes/después de inflar el menú, así que
        // recalculamos visibilidad aquí (cuando se infla por primera vez) y
        // también en el listener de destino.
        mapaMenuItem = menu.findItem(R.id.action_mapa).also { item ->
            item.isVisible = esTablet && destinoActualId == R.id.listaPuntosFragment
        }

        // Visibilidad inicial de "Refresh": misma lógica que en
        // `destinoListener` (sólo en pantallas con datos de red).
        refreshMenuItem = menu.findItem(R.id.action_refresh).also { item ->
            item.isVisible = destinoActualId == R.id.listaPuntosFragment ||
                destinoActualId == R.id.mapaPuntosFragment
        }
        val view = searchItem.actionView as SearchView
        view.queryHint = getString(R.string.mapa_busqueda_hint)
        view.maxWidth = Int.MAX_VALUE

        val queryGuardada = puntosViewModel.busquedaActual()
        if (queryGuardada.isNotEmpty() && !ocultarBuscador) {
            searchItem.expandActionView()
            view.setQuery(queryGuardada, false)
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

        // La restauración de la query persistida en DataStore es asíncrona
        // (suspend), así que es muy probable que `busquedaActual()` aún
        // estuviera vacío cuando inflamos el menú. Observamos el LiveData
        // para terminar de aplicar el valor restaurado en cuanto llegue.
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

    /**
     * Diálogo de selección única con las tres opciones canónicas de tema
     * (sistema / claro / oscuro). Persistimos la elección en DataStore para
     * que sobreviva a process death y aplicamos `setDefaultNightMode`, que
     * recrea automáticamente la Activity actual para repintarla.
     *
     * No usamos AppCompat-autoStore para el tema porque, a diferencia del
     * idioma, AppCompat no persiste el night mode entre procesos: lo hacemos
     * nosotros con `PreferenciasUsuario` y lo reaplicamos en
     * `CidraElectricApp.onCreate`.
     */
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

    /**
     * Navega a la pantalla "Acerca de". Como es un destino accesible desde
     * cualquier pantalla (no solo desde la lista), no usamos action y
     * navegamos por id directamente.
     */
    private fun navegarAAcercaDe() {
        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController
        if (navController.currentDestination?.id != R.id.acercaDeFragment) {
            navController.navigate(R.id.acercaDeFragment)
        }
    }

    /**
     * Navega al mapa desde la acción de la toolbar (solo se invoca en tablet).
     * Reutilizamos la acción definida en `nav_graph.xml` para que el back
     * stack se gestione igual que cuando se pulsa el FAB en móvil.
     */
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

    /**
     * Muestra un diálogo de selección única con los idiomas soportados (es/en)
     * más la opción "predeterminado del sistema".
     *
     * Aplicamos el cambio con [AppCompatDelegate.setApplicationLocales], que es
     * la API recomendada para "per-app language" desde AppCompat 1.6:
     * - En API 33+ delega en la API nativa de Android, así que el ajuste
     *   queda sincronizado con *Settings → Apps → CidraElectric → Idioma*.
     * - En API 26-32 AppCompat lo persiste por su cuenta y reaplica el Locale
     *   recreando las Activities. No necesitamos tocar nuestro DataStore.
     */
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
