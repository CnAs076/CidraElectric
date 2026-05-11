package es.imovil.cidraelectric.ui

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.adevinta.android.barista.assertion.BaristaVisibilityAssertions.assertDisplayed
import com.adevinta.android.barista.assertion.BaristaVisibilityAssertions.assertNotDisplayed
import com.adevinta.android.barista.interaction.BaristaClickInteractions.clickBack
import com.adevinta.android.barista.interaction.BaristaClickInteractions.clickOn
import com.adevinta.android.barista.interaction.BaristaListInteractions.clickListItem
import com.adevinta.android.barista.interaction.BaristaSleepInteractions.sleep
import es.imovil.cidraelectric.MainActivity
import es.imovil.cidraelectric.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas instrumentadas de UI sobre los flujos principales del
 * `ListaPuntosFragment`. Siguen el patrón
 * `ActivityScenarioRule` + Espresso/Barista del material de Informática Móvil
 * (Universidad de Oviedo): la regla lanza la `MainActivity` antes de cada
 * test y la cierra después, y cada `@Test` simula una interacción de usuario
 * con [BaristaClickInteractions], [BaristaListInteractions] y aserciones de
 * visibilidad de Barista junto a `onView` puro de Espresso.
 *
 * Para que las pruebas pasen de forma fiable hay que desactivar las
 * animaciones del dispositivo/emulador antes de ejecutarlas:
 *   adb shell settings put global window_animation_scale 0
 *   adb shell settings put global transition_animation_scale 0
 *   adb shell settings put global animator_duration_scale 0
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class ListaPuntosUiTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    // ------------------------------------------------------------------
    // Bottom sheets: estas pruebas no dependen de que la red haya devuelto
    // datos, así que son las más rápidas y deterministas de la suite.
    // ------------------------------------------------------------------

    @Test
    fun pulsar_el_chip_de_filtros_abre_el_bottom_sheet_y_muestra_sus_controles() {
        clickOn(R.id.chipListaFiltros)
        // Pequeña espera para que termine la animación de aparición del
        // BottomSheet (permitida porque desactivamos las animaciones del
        // sistema antes de ejecutar la suite).
        sleep(300)
        assertDisplayed(R.id.tituloFiltros)
        assertDisplayed(R.id.switchCargaRapida)
        assertDisplayed(R.id.switchSoloOperativos)
        assertDisplayed(R.id.switchSoloFavoritos)
        // Cerramos pulsando el botón "Hecho" para no dejar el sheet abierto
        // y contaminar el siguiente test si cambia el orden de ejecución.
        clickOn(R.id.buttonCerrarFiltros)
    }

    @Test
    fun pulsar_el_chip_de_conectores_abre_el_bottom_sheet_y_muestra_la_lista() {
        clickOn(R.id.chipListaConectores)
        sleep(300)
        assertDisplayed(R.id.tituloConectores)
        assertDisplayed(R.id.recyclerConectores)
        // Verificación equivalente con Espresso "raw" (mismo patrón que el
        // material de la asignatura).
        onView(withId(R.id.buttonCerrarConectores)).check(matches(isDisplayed()))
        clickOn(R.id.buttonCerrarConectores)
    }

    // ------------------------------------------------------------------
    // Navegación lista → detalle. Sí depende de la carga remota de puntos,
    // así que damos margen a Retrofit. En un proyecto productivo
    // sustituiríamos esta espera por un IdlingResource enchufado al
    // Repository, pero a nivel didáctico `sleep()` es suficiente.
    // ------------------------------------------------------------------

    @Test
    fun pulsar_un_punto_de_la_lista_abre_el_fragment_de_detalle() {
        sleep(2500)
        // clickListItem es el helper exacto que recomienda Barista para
        // RecyclerView (ver "hoja de ayuda" del material).
        clickListItem(R.id.recyclerPuntos, 0)
        sleep(400)
        // En el destino "Detalle" sí debe verse la cabecera con el título
        // y la sección técnica con el botón "Mostrar ubicación".
        assertDisplayed(R.id.textTitulo)
        assertDisplayed(R.id.textSeccionTecnica)
        assertDisplayed(R.id.buttonMostrarUbicacion)
        // Y por contrapartida, los chips de la lista ya no.
        assertNotDisplayed(R.id.chipListaFiltros)
        // Volvemos a la lista usando el back físico (clickBack del cheat sheet).
        clickBack()
    }

    // ------------------------------------------------------------------
    // FAB → mapa.
    // ------------------------------------------------------------------

    @Test
    fun pulsar_el_FAB_navega_al_destino_mapa() {
        clickOn(R.id.fabMapa)
        sleep(400)
        // El mapa reemplaza a la lista: ya no debe estar el RecyclerView ni
        // los chips de la lista. Comprobamos negativamente para no depender
        // de IDs específicos del fragment de mapa.
        assertNotDisplayed(R.id.recyclerPuntos)
        assertNotDisplayed(R.id.chipListaFiltros)
        clickBack()
    }
}
