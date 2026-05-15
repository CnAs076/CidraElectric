# Decisiones técnicas

Algunas decisiones que se apartan un poco de los ejemplos de la práctica.

## D1. Room como caché, StateFlow como SSOT

El DAO no devuelve Flow sino suspend fun con listas. La SSOT reactiva está en `PuntosRepository._cacheCompleta` (StateFlow).

Por qué: el modelo de dominio tiene más campos que la entidad Room (conexiones, operador, fotos). Room solo guarda lo mínimo para búsqueda offline. Además, todas las escrituras son por bloques (replaceAll), no hay updates individuales, así que StateFlow en memoria es suficiente.

## D2. DB sin singleton con doble-check

La DB se construye una sola vez en CidraElectricApp.onCreate y se guarda en una propiedad lateinit. No hace falta synchronized porque Application.onCreate solo se ejecuta una vez.

## D3. Favoritos en DataStore

Los favoritos están en DataStore en lugar de Room porque Room usa fallbackToDestructiveMigration(). Si añadimos columnas en el futuro, Room borrará la caché (aceptable) pero NO debería borrar los favoritos del usuario (inaceptable).

## D4. FAB navega al mapa

En la práctica el FAB crea entidades nuevas. Aquí lo uso para ir al mapa porque esta app solo consume datos (no crea puntos de recarga).

**Decisión.** La app no tiene operaciones de escritura por parte del
usuario; es de **consulta** sobre el catálogo público de OpenChargeMap. El
FAB de `ListaPuntosFragment` abre el mapa, que es la otra vista principal
del mismo dominio. El usuario sí puede marcar/desmarcar favoritos, pero esa
acción tiene su propio botón en cada ítem (estrella).

**Justificación.** El patrón "FAB para añadir un nuevo objeto" es una
convención de Material Design para apps con creación de contenido. En una
app de consulta el FAB se reserva para la acción primaria de la pantalla.
Aquí, en la lista, la acción primaria es saltar al mapa con los mismos
puntos. La práctica enseña el patrón general; aplicarlo al pie de la letra
crearía una pantalla "Nuevo punto" sin sentido para el dominio.

## D5. Factoría como clase top-level, no como `companion object` del ViewModel

**Patrón de la práctica.**

```kotlin
class CourseViewModel(...) : ViewModel() {
    companion object {
        class CourseViewModelFactory(...) : ViewModelProvider.Factory { ... }
    }
}
```

**Decisión.** `PuntosViewModelFactory` y `DetallePuntoViewModelFactory` son
clases top-level en el mismo archivo que su `ViewModel`.

**Justificación.** Cosmético, sin diferencia funcional. Mantenerlas como
clases top-level reduce un nivel de indentación y permite importarlas con
nombre simple desde los fragments. La práctica acepta cualquiera de las dos
formas mientras se respete la separación de responsabilidades.

## D6. Una pantalla de "Acerca de" propia, no exigida por la práctica

**Decisión.** Existe un `AcercaDeFragment` accesible desde el menú overflow
de la toolbar.

**Justificación.** El reglamento de la asignatura pide documentar el origen
de los datos (OpenChargeMap), las librerías usadas y la autoría. Tener una
pantalla in-app cubre esa exigencia de forma visible al usuario y refuerza
la transparencia sobre la fuente. No sustituye a `docs/LIBRERIAS.md`, lo
complementa con un resumen en la propia app.

## D8. `suspend fun` que devuelve `ApiResult` en vez de `Flow<ApiResult>`

**Patrón de la práctica.** La sección 8 de la práctica de "Acceso a red"
muestra el repositorio así:

```kotlin
fun updateBikeStationData() = flow {
    emit(ApiResult.Loading(null))
    try {
        val data = RestApi.retrofitService.getBikeStationDataInNetwork()
        emit(ApiResult.Success(data))
    } catch (e: Exception) {
        emit(ApiResult.Error(e.toString()))
    }
}.flowOn(Dispatchers.IO)
```

Y en el ViewModel se hace `.map { ... }.collect { _uiState.value = ... }`.

**Decisión.** `PuntosRepository.actualizarPuntosDesdeRed(...)` es una
`suspend fun` que devuelve `ApiResult<List<PuntoRecarga>>` con `Success` o
`Error`. El estado `Loading` lo emite el `PuntosViewModel` **antes** de
llamar al repositorio, y la I/O se ejecuta con `withContext(Dispatchers.IO)`
en el propio VM.

**Justificación.**

1. **No es un stream genuino.** Una petición REST devuelve **un único valor
   terminal** (Success o Error). Envolverlo en un `Flow` solo añade
   ceremonia: no hay valores intermedios distintos de `Loading`, que se
   conoce sin necesidad de emitirlo desde el repo (basta con que el VM ponga
   `_uiState.value = Loading` antes de la llamada). El `Flow` se justifica
   cuando hay verdaderos eventos sucesivos (por ejemplo, observar Room con
   `Flow<List<…>>` como en la práctica de persistencia, o nuestro
   `MutableStateFlow<List<PuntoRecarga>>` en el repositorio que **sí** es
   un stream real consumido por `DetallePuntoViewModel.switchMap`).
2. **Es equivalente en cuanto a hilos.** `withContext(Dispatchers.IO) { ... }`
   en el VM tiene el mismo efecto que `flowOn(Dispatchers.IO)` en el repo:
   la llamada de red corre en el dispatcher de I/O y el resultado vuelve al
   hilo del `viewModelScope` (Main por defecto).
3. **Comprobación previa de conectividad.** Antes de la llamada, el VM
   pregunta a `NetworkMonitor.hayConexion()` (sección 3 de la práctica de
   acceso a red) y, si no hay red, emite `AppUIState.Error(motivo = SIN_CONEXION)`
   sin tocar Retrofit. Esa rama tampoco encajaría limpiamente como un
   `emit` dentro de un `flow { }` porque la decisión se toma fuera de la
   I/O.

Donde **sí** seguimos el patrón Flow del documento es:

- El **`MutableStateFlow` de la caché** en `PuntosRepository`, que sí emite
  varios valores a lo largo del tiempo (cada `refreshPuntos`, cada toggle de
  favorito), y que `DetallePuntoViewModel` observa con `switchMap`.
- La integración Retrofit → corrutinas con `suspend fun`, que es la API
  recomendada desde Retrofit 2.6.

## D7. Adaptación a tablet con `SlidingPaneLayout`

**Patrón de la práctica.** No se cubre.

**Decisión.** `ListaPuntosFragment` tiene una variante `layout-sw600dp`
basada en `SlidingPaneLayout` que muestra lista + detalle en paralelo. El
fragment se reutiliza tal cual en ambos modos; solo cambia la apertura del
detalle (child fragment en tablet vs. `NavController` en móvil).

**Justificación.** Es una recomendación de Material para pantallas grandes.
Implementarlo así nos permite reusar `DetallePuntoFragment` íntegro, sin
duplicar lógica de presentación. La detección del modo es en tiempo de
ejecución comprobando si la raíz del layout es un `SlidingPaneLayout`,
evitando ramas explícitas según tamaño.
