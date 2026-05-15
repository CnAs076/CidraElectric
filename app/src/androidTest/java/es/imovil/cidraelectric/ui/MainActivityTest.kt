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

@RunWith(AndroidJUnit4::class)
@LargeTest
class MainActivityTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun testPantallaPrincipalMuestraElementos() {
        assertDisplayed(R.id.toolbar)
        assertDisplayed(R.id.chipsFiltrosLista)
        assertDisplayed(R.id.chipListaCiudad)
        assertDisplayed(R.id.chipListaCercaMi)
        assertDisplayed(R.id.chipListaConectores)
        assertDisplayed(R.id.chipListaFiltros)

        onView(withId(R.id.recyclerPuntos)).check(matches(isDisplayed()))
    }

    @Test
    fun testMenuBuscar() {
        clickMenu(R.id.action_search)
        sleep(300)
    }

    @Test
    fun testMenuIdioma() {
        clickMenu(R.id.action_idioma)
        sleep(300)
        try {
            assertDisplayed(R.string.idioma_dialog_titulo)
        } finally {
            clickOn(android.R.string.cancel)
        }
    }

    @Test
    fun testMenuTema() {
        clickMenu(R.id.action_tema)
        sleep(300)
        try {
            assertDisplayed(R.string.tema_dialog_titulo)
            assertDisplayed(R.string.tema_opcion_sistema)
            assertDisplayed(R.string.tema_opcion_claro)
            assertDisplayed(R.string.tema_opcion_oscuro)
        } finally {
            clickOn(android.R.string.cancel)
        }
    }

    @Test
    fun testMenuAcercaDe() {
        clickMenu(R.id.action_acerca_de)
        sleep(400)
        assertDisplayed(R.id.textAppNombre)
        assertDisplayed(R.id.textAppVersion)
        assertDisplayed(R.id.cardAutor)
        assertDisplayed(R.id.cardDatos)
        assertDisplayed(R.id.cardLibrerias)
        assertDisplayed(R.id.cardLicencia)
    }
}
