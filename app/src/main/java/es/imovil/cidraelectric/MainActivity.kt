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
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.setupActionBarWithNavController
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModel
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModelFactory

class MainActivity : AppCompatActivity() {

    private lateinit var puntosViewModel: PuntosViewModel
    private var searchMenuItem: MenuItem? = null
    private var ocultarBuscador = false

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
            PuntosViewModelFactory(app.puntosRepository, app.preferenciasUsuario),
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
        val esDetalle = destination.id == R.id.detallePuntoFragment
        ocultarBuscador = esDetalle
        val item = searchMenuItem ?: return@OnDestinationChangedListener

        if (esDetalle) {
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
            else -> super.onOptionsItemSelected(item)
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
