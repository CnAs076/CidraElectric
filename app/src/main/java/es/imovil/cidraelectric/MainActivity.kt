package es.imovil.cidraelectric

import android.os.Bundle
import android.view.Menu
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.setupActionBarWithNavController
import com.google.android.material.appbar.MaterialToolbar
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModel
import es.imovil.cidraelectric.ui.viewmodel.PuntosViewModelFactory

class MainActivity : AppCompatActivity() {

    private lateinit var puntosViewModel: PuntosViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        puntosViewModel = ViewModelProvider(
            this,
            PuntosViewModelFactory((application as CidraElectricApp).puntosRepository),
        )[PuntosViewModel::class.java]

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)

        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController
        val appBarConfiguration = AppBarConfiguration(navController.graph)
        setupActionBarWithNavController(navController, appBarConfiguration)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        val searchItem = menu.findItem(R.id.action_search)
        val view = searchItem.actionView as SearchView
        view.queryHint = getString(R.string.mapa_busqueda_hint)
        view.maxWidth = Int.MAX_VALUE

        val queryGuardada = puntosViewModel.busquedaActual()
        if (queryGuardada.isNotEmpty()) {
            searchItem.expandActionView()
            view.setQuery(queryGuardada, false)
        }

        view.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                puntosViewModel.actualizarBusqueda(query)
                return true
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                puntosViewModel.actualizarBusqueda(newText)
                return true
            }
        })

        view.setOnCloseListener {
            puntosViewModel.actualizarBusqueda("")
            false
        }

        return true
    }

    override fun onSupportNavigateUp(): Boolean {
        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController
        return navController.navigateUp() || super.onSupportNavigateUp()
    }
}
