package es.imovil.cidraelectric.ui

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.adevinta.android.barista.assertion.BaristaVisibilityAssertions.assertDisplayed
import com.adevinta.android.barista.interaction.BaristaClickInteractions.clickOn
import com.adevinta.android.barista.interaction.BaristaMenuClickInteractions.clickMenu
import com.adevinta.android.barista.interaction.BaristaSleepInteractions.sleep
import es.imovil.cidraelectric.MainActivity
import es.imovil.cidraelectric.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas instrumentadas de UI con Espresso + Barista sobre [MainActivity].
 *
 * Validamos los elementos clave del flujo principal: la lista de puntos
 * arranca por defecto (es el `startDestination` del `nav_graph`), la barra
 * de chips de búsqueda/filtros se ve, y los ítems del menú (búsqueda e
 * idioma) están accesibles. Trabajamos sobre IDs y no sobre textos para que
 * los tests no dependan del idioma del dispositivo.
 *
 * Para ejecutar con animaciones desactivadas (recomendación de la práctica):
 *   adb shell settings put global window_animation_scale 0
 *   adb shell settings put global transition_animation_scale 0
 *   adb shell settings put global animator_duration_scale 0
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class MainActivityTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun pantalla_principal_muestra_toolbar_y_chips_de_filtros() {
        // El `startDestination` del NavGraph es la lista, así que al lanzar
        // la Activity debemos ver toolbar + chips + recycler.
        assertDisplayed(R.id.toolbar)
        assertDisplayed(R.id.chipsFiltrosLista)
        assertDisplayed(R.id.chipListaCiudad)
        assertDisplayed(R.id.chipListaCercaMi)
        assertDisplayed(R.id.chipListaConectores)
        assertDisplayed(R.id.chipListaFiltros)

        // Comprobación equivalente con la API "raw" de Espresso, igual que
        // los ejemplos de la documentación oficial.
        onView(withId(R.id.recyclerPuntos)).check(matches(isDisplayed()))
    }

    @Test
    fun el_menu_de_la_toolbar_expone_la_accion_buscar() {
        // Pulsar el SearchView en la toolbar lo expande. Si el ítem está
        // accesible y la actionView es un SearchView funcional, Espresso lo
        // localizará por el id del actionView dentro de AppCompat.
        clickMenu(R.id.action_search)
        // Pequeña espera para que la animación de expansión termine. Está
        // permitida porque el alumno desactiva animaciones por línea de
        // comandos al ejecutar la suite.
        sleep(300)
    }

    @Test
    fun el_menu_de_la_toolbar_expone_la_accion_idioma_y_abre_dialogo() {
        clickMenu(R.id.action_idioma)
        // El diálogo de idioma se construye con MaterialAlertDialogBuilder;
        // verificamos que aparece su título traducido. Si la app está en
        // español o inglés, alguno de los dos textos coincidirá.
        sleep(300)
        try {
            assertDisplayed(R.string.idioma_dialog_titulo)
        } finally {
            // Cerramos el diálogo pulsando "Cancelar" para no afectar a otros
            // tests si el orden de ejecución cambia.
            clickOn(android.R.string.cancel)
        }
    }

    @Test
    fun el_menu_de_la_toolbar_expone_la_accion_tema_y_abre_dialogo_con_tres_opciones() {
        clickMenu(R.id.action_tema)
        sleep(300)
        try {
            // El título "Elige el tema" (o "Choose theme" en inglés).
            assertDisplayed(R.string.tema_dialog_titulo)
            // Y las tres opciones canónicas: sistema, claro, oscuro.
            assertDisplayed(R.string.tema_opcion_sistema)
            assertDisplayed(R.string.tema_opcion_claro)
            assertDisplayed(R.string.tema_opcion_oscuro)
        } finally {
            clickOn(android.R.string.cancel)
        }
    }

    @Test
    fun el_menu_de_la_toolbar_expone_la_accion_acerca_de_y_navega_al_fragment() {
        clickMenu(R.id.action_acerca_de)
        sleep(400)
        // En "Acerca de" se ven las cards de autor, datos, librerías y
        // licencia, además del nombre y la versión de la app.
        assertDisplayed(R.id.textAppNombre)
        assertDisplayed(R.id.textAppVersion)
        assertDisplayed(R.id.cardAutor)
        assertDisplayed(R.id.cardDatos)
        assertDisplayed(R.id.cardLibrerias)
        assertDisplayed(R.id.cardLicencia)
    }
}
