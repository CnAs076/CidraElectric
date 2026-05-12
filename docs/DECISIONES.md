# Decisiones de diseño

Este documento recoge las decisiones de arquitectura y diseño que se apartan
del patrón "literal" enseñado en las prácticas de la asignatura. Cada entrada
explica el contexto, la alternativa de la práctica, la decisión tomada y por
qué.

El objetivo no es defender que la práctica esté mal: las prácticas son guías
pedagógicas que enseñan un patrón con un ejemplo mínimo. Cuando ese patrón se
encuentra con un dominio real más rico (catálogo remoto con filtros, cachés,
favoritos persistentes, mapa, tablet...) hay decisiones que admiten varias
implementaciones igualmente válidas.

## D1. Room como caché, no como SSOT reactiva

**Patrón de la práctica.** El DAO devuelve `Flow<...>` para que toda
modificación en la base de datos llegue automáticamente a la UI:

```kotlin
@Query("SELECT name FROM course_table")
fun getNames(): Flow<List<String>>
```

**Decisión.** Nuestro `PuntosDao` usa `suspend fun … : List<…>` y la
SSOT reactiva la mantiene `PuntosRepository._cacheCompleta`
(`MutableStateFlow<List<PuntoRecarga>>`). La caché Room se reemplaza
íntegramente con `replaceAll(...)` tras cada `actualizarPuntosDesdeRed`.

**Justificación.**

1. El modelo de dominio `PuntoRecarga` es **más rico** que la entidad Room
   `PuntoRecargaEntity`: incluye `connections`, `operatorInfo`, `statusType`,
   `mediaItems` y URLs derivadas. La entidad solo guarda los campos
   necesarios para que la búsqueda offline (`LIKE`) funcione sin red. No se
   puede reconstruir el modelo de dominio desde la entidad sin perder
   información, así que exponer un `Flow<List<PuntoRecargaEntity>>` desde el
   DAO no encajaría con lo que la UI necesita pintar.
2. Las modificaciones de Room en esta app son **siempre por bloques**
   (`replaceAll`), no inserts/updates individuales. La reactividad por
   `Flow` aporta valor cuando hay varios escritores concurrentes; aquí solo
   hay uno, así que un `StateFlow` en memoria es suficiente.
3. `_cacheCompleta` ofrece la **misma garantía** que pediría la práctica: es
   observable, expone un flujo (`puntosFlow`) y otro flujo derivado por id
   (`observarPuntoPorId`) que el `DetallePuntoViewModel` consume con
   `switchMap`, alineándose con la sección 14 de la práctica.

## D2. Singleton de la base de datos sin `getInstance() + synchronized`

**Patrón de la práctica.**

```kotlin
private var INSTANCE: CourseDatabase? = null
fun getInstance(context: Context): CourseDatabase? {
    if (INSTANCE == null) {
        synchronized(CourseDatabase::class) {
            INSTANCE = Room.databaseBuilder(...).build()
        }
    }
    return INSTANCE!!
}
```

**Decisión.** `CidraDatabase.build(context)` simplemente construye la
instancia y no protege el doble-check. Quien la consume es `CidraElectricApp`,
que la guarda en una propiedad `lateinit` poblada **una sola vez** en
`onCreate`.

**Justificación.** `Application.onCreate` se ejecuta exactamente una vez por
proceso antes de cualquier `Activity`, así que la unicidad ya está
garantizada por el ciclo de vida de Android. El doble-check de la práctica
solo es necesario si la base de datos pudiera construirse desde varios sitios
distintos en concurrencia, lo que no ocurre aquí. Queda documentado en un
comentario del `companion object`.

## D3. Favoritos en DataStore, no en Room

**Patrón de la práctica.** La práctica no aborda explícitamente este punto, pero
sí presupone que cualquier dato del usuario vivirá en Room junto con el resto del
modelo.

**Decisión.** El conjunto de IDs favoritos vive en `PreferenciasUsuario`
(DataStore), no en la entidad Room. Room marca la base de datos con
`fallbackToDestructiveMigration()`, así que sería peligroso meter datos
propiedad del usuario en ella.

**Justificación.** Room en esta app actúa como **caché de la API**: cada
arranque la rellenamos desde OpenChargeMap. Si en una futura versión
añadimos columnas a `PuntoRecargaEntity`, la migración destructiva limpiará
la caché — algo aceptable porque se recupera con un fetch. Pero perdería
**los favoritos del usuario**, que son datos propios e irrecuperables.
Moviendo los favoritos a DataStore desacoplamos su vida útil de la del
esquema Room.

Adicionalmente, `exportSchema = true` y la carpeta `app/schemas/` quedan
configuradas para que Room valide migraciones automáticas.

## D4. FAB para "Mapa", no para crear entidades

**Patrón de la práctica.** El FAB de `MainActivity` abre un fragmento
`NewCourseFragment` desde el que el usuario crea una asignatura nueva.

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
