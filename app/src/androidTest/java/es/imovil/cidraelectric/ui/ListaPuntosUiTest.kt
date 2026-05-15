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

@RunWith(AndroidJUnit4::class)
@LargeTest
class ListaPuntosUiTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun testAbrirBottomSheetFiltros() {
        clickOn(R.id.chipListaFiltros)
        sleep(300)
        assertDisplayed(R.id.tituloFiltros)
        assertDisplayed(R.id.switchCargaRapida)
        assertDisplayed(R.id.switchSoloOperativos)
        assertDisplayed(R.id.switchSoloFavoritos)
        clickOn(R.id.buttonCerrarFiltros)
    }

    @Test
    fun testAbrirBottomSheetConectores() {
        clickOn(R.id.chipListaConectores)
        sleep(300)
        assertDisplayed(R.id.tituloConectores)
        assertDisplayed(R.id.recyclerConectores)
        onView(withId(R.id.buttonCerrarConectores)).check(matches(isDisplayed()))
        clickOn(R.id.buttonCerrarConectores)
    }

    @Test
    fun testNavegacionListaADetalle() {
        sleep(2500)
        clickListItem(R.id.recyclerPuntos, 0)
        sleep(400)
        assertDisplayed(R.id.textTitulo)
        assertDisplayed(R.id.textSeccionTecnica)
        assertDisplayed(R.id.buttonMostrarUbicacion)
        assertNotDisplayed(R.id.chipListaFiltros)
        clickBack()
    }

    @Test
    fun testNavegacionFabAlMapa() {
        clickOn(R.id.fabMapa)
        sleep(400)
        assertNotDisplayed(R.id.recyclerPuntos)
        assertNotDisplayed(R.id.chipListaFiltros)
        clickBack()
    }
}
