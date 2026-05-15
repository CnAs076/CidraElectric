# 📋 Cheat Sheet - Defensa del Proyecto

## 🏗️ Arquitectura General

**Patrón**: MVVM (Model-View-ViewModel)

```
UI (Fragments) ← observa ← ViewModel ← consulta ← Repository ← API/Room/DataStore
```

---

## 📱 1. CAPA DE VISTA (UI)

### MainActivity
**Responsabilidad**: Gestionar toolbar, navegación global, SearchView, diálogos de idioma/tema

#### Métodos clave:
- `onCreate()` - Configura toolbar, NavController, ViewModel compartido
- `onCreateOptionsMenu()` - Infla menú con SearchView, restaura query desde ViewModel
- `destinoListener` - Oculta/muestra SearchView según destino (oculto en detalle)
- `mostrarDialogoIdioma()` - Selector de idioma con AppCompatDelegate.setApplicationLocales()
- `mostrarDialogoTema()` - Selector claro/oscuro con AppCompatDelegate.setDefaultNightMode()
- `navegarAlMapa()` / `navegarAAcercaDe()` - Navegación desde toolbar

**Variables importantes**:
- `colapsoProgramatico` - Evita que cambios automáticos del SearchView borren la búsqueda guardada
- `esTablet` - Cached boolean que determina si se muestra acción "Mapa" en toolbar

---

### ListaPuntosFragment
**Responsabilidad**: RecyclerView con lista de puntos, chips de filtros, soporte tablet

#### Métodos clave:
- `onViewCreated()` - Configura RecyclerView, SwipeRefresh, chips, observadores
- `abrirDetallePunto()` - Estrategia dual: SlidingPane (tablet) vs NavController (móvil)
- `configurarSlidingPaneSiProcede()` - Detecta layout tablet y configura panel deslizante
- `configurarChipsFiltrosLista()` - Listeners de chips: Ciudad, Cerca de mí, Conectores, Filtros
- `actualizarUbicacionParaOrden()` - Pide ubicación GPS cuando se activa "Cerca de mí"
- `sincronizarChipsDesdeViewModel()` - Restaura estado visual tras recreación
- `submitListaFiltradaConScroll()` - Actualiza lista y scroll a posición 0

**Variables importantes**:
- `slidingPane` - Referencia al SlidingPaneLayout (null en móvil)
- `cerrarPanelDetalleCallback` - OnBackPressedCallback para cerrar panel detalle
- `ignorarCambiosChips` - Flag para evitar bucles al sincronizar chips con ViewModel
- `fusedClient` - Cliente de ubicación de Google Play Services

**Observadores**:
- `uiState` → Muestra/oculta SwipeRefresh loading, muestra errores
- `puntosVisibles` → Actualiza RecyclerView y contadores de chips
- `filtroCiudad` → Actualiza texto del chip Ciudad
- `ordenarPorCercania` → Sincroniza chip tras restauración async

---

### MapaPuntosFragment
**Responsabilidad**: Google Maps con marcadores, filtros, navegación al detalle

#### Métodos clave:
- `onMapReady()` - Configura listeners del mapa, cámara persistida
- `pintarMarcadoresSiListo()` - Renderiza marcadores según lista filtrada
- `aplicarCapaUbicacion()` - Activa capa "Mi ubicación" si hay permiso
- `actualizarUbicacionUsuario()` - Obtiene ubicación y actualiza ViewModel
- `configurarChipsFiltros()` - Similar a lista pero para chips del mapa

**Lógica de cámara**:
1. Restaura desde `savedInstanceState` (rotación)
2. Si no hay, carga desde DataStore (process death)
3. Al mover el mapa, guarda posición con `setOnCameraIdleListener()`

**Lógica de marcadores**:
- Primer click: centra + muestra InfoWindow
- Segundo click: navega al detalle
- Click en InfoWindow: navega al detalle (red de seguridad)

**Variables importantes**:
- `focusPuntoId` - ID pasado desde detalle para centrar mapa en un punto
- `cercaCentradoYa` - Evita re-encuadres automáticos tras activar "Cerca de mí"
- `markersActuales` - Lista de markers para limpiar antes de repintar
- `LIMITE_MAPA_CERCA` = 20 - Máximo de puntos en modo cercanía

---

### DetallePuntoFragment
**Responsabilidad**: Ficha completa del punto con foto, operador, conectores, ubicación

#### Métodos clave:
- `onViewCreated()` - Observa `puntoSeleccionado`, configura botón "Mostrar en mapa"
- `mostrarPunto()` - Renderiza toda la ficha: foto/logo, dirección, estado, potencia, conectores
- `rellenarGridConectores()` - Grid 2 columnas con iconos de tipos de conector
- `mostrarNoEncontrado()` - Mensaje cuando el ID no existe en caché

**ViewModels**:
- `viewModelCompartido` (PuntosViewModel) - Para `refreshPuntos()` si caché vacía
- `detalleViewModel` (DetallePuntoViewModel) - Para observar punto con `switchMap`

**Lógica de imagen**:
1. Prioridad: foto del sitio (`fullImageUrl`)
2. Fallback: logo del operador
3. Fondo oscuro si logo es claro (PowerDot)

**Red de seguridad**: Si se abre detalle tras "process death", dispara `refreshPuntos()`

---

### FiltrosBottomSheet
**Responsabilidad**: Switches para Carga rápida, Solo operativos, Solo favoritos

#### Métodos clave:
- `sincronizarConViewModel()` - Lee estado actual y marca switches
- `configurarListeners()` - Listeners de switches que llaman a ViewModel
- Botón "Limpiar filtros" - Desmarca todo

**Variable**: `ignorarCambios` - Evita bucles al sincronizar

---

### ConectoresBottomSheet
**Responsabilidad**: RecyclerView con selección multi de tipos de conector

#### Métodos clave:
- `onViewCreated()` - Crea adapter con selección inicial, observa catálogo
- Botón "Limpiar" - Llama a `adapter.reemplazarSeleccion(emptySet())`

**Red de seguridad**: `viewModel.actualizarCatalogoConectores()` por si se abre antes de la primera carga

---

## 🎯 2. CAPA DE VIEWMODEL

### PuntosViewModel
**Responsabilidad**: Orquesta búsquedas + filtros, expone LiveData para la UI

#### Conceptos separados:
1. **Búsqueda** (Repository) - Cambia el conjunto base: texto, ciudad, cercanía
2. **Filtrado** (ViewModel) - Refina el conjunto: conectores, carga rápida, operativos, favoritos

#### Métodos de búsqueda (modifican `_conjuntoBusqueda`):
- `actualizarBusqueda(texto)` - Texto del SearchView → persiste y relanza búsqueda
- `setFiltroCiudad(ciudad)` - Filtro por municipio → relanza búsqueda
- `setOrdenarPorCercania(enabled)` - Ordenar por GPS → relanza búsqueda

#### Métodos de filtrado (modifican `_puntosVisibles`):
- `setFiltroTiposConector(ids)` - Tipos de conector → recalcula visibles
- `setFiltroCargaRapida(enabled)` - ≥50 kW → recalcula visibles
- `setFiltroSoloOperativos(enabled)` - Status 50/75 → recalcula visibles
- `setFiltroSoloFavoritos(enabled)` - Solo estrella → recalcula visibles

#### Otros métodos clave:
- `refreshPuntos()` - Comprueba red, llama a Repository, actualiza catálogos
- `toggleFavorite(id, status)` - Marca/desmarca favorito, reordena y relanza búsqueda
- `puntoPorId(id)` - Busca punto en `uiState.data` para el detalle
- `aplicarFiltrosUi()` - Función pura que filtra lista (capa de presentación)
- `guardarCamaraMapa()` / `camaraMapaGuardada()` - Persistencia de posición del mapa
- `actualizarCatalogoConectores()` - Reconstruye lista de tipos disponibles
- `filtrosRefinamientoActivos()` - Cuenta filtros activos para chip "Filtros (2)"

#### Pipeline completo:
```
refreshPuntos() → Repository.actualizarPuntosDesdeRed()
                → _uiState = Success(data)
                → actualizarCatalogos()
                → relanzarBusqueda()

relanzarBusqueda() → Repository.buscarPuntos(query, ciudad, ubicación)
                   → _conjuntoBusqueda = resultado
                   → recalcularPuntosVisibles()

recalcularPuntosVisibles() → aplicarFiltrosUi()
                           → _puntosVisibles = filtrados
```

#### LiveData expuestos:
- `uiState` - Loading/Success/Error del fetch de red
- `puntosVisibles` - Lista final tras búsqueda + filtros
- `busquedaTexto` - Para restaurar SearchView
- `filtroCiudad` - Para actualizar chip Ciudad
- `ordenarPorCercania` - Para sincronizar chip tras restauración
- `ciudadesDisponibles` - Para diálogo de selección
- `tiposConectorDisponibles` - Para bottom sheet

**Variables importantes**:
- `restaurando` - Flag que evita persistir durante la carga inicial de prefs
- `jobBusqueda` / `jobRecalculo` - Jobs cancelables para evitar race conditions
- `_conjuntoBusqueda` - Resultado de búsqueda (base)
- `_puntosVisibles` - Resultado tras aplicar filtros UI (final)

---

### DetallePuntoViewModel
**Responsabilidad**: Observar reactivamente un punto por ID

#### Patrón `switchMap`:
```kotlin
_puntoIdSeleccionado (MutableLiveData<Int>)
        ↓
  switchMap { id ->
    repository.observarPuntoPorId(id).asLiveData()
  }
        ↓
puntoSeleccionado (LiveData<PuntoRecarga?>)
```

#### Métodos:
- `seleccionar(id)` - Actualiza `_puntoIdSeleccionado`, dispara nuevo flujo
- `puntoSeleccionado` - LiveData que emite el punto (null si no existe)

**Ventaja**: Al cambiar `_puntoIdSeleccionado`, el flujo antiguo se cancela y el nuevo se observa automáticamente. El fragment solo observa `puntoSeleccionado` una vez.

---

## 💾 3. CAPA DE DATOS

### PuntosRepository
**Responsabilidad**: Single source of truth - combina API, Room, DataStore

#### Métodos principales:
- `actualizarPuntosDesdeRed(bbox)` - Llama a API, filtra Asturias, persiste en Room, cruza favoritos
- `buscarPuntos(query, ciudad, ubicacion, ordenarPorCercania)` - Búsqueda multi-criterio
- `toggleFavorite(id, isFavorite)` - Persiste en DataStore, reordena caché
- `tiposConectorDisponibles()` - Extrae tipos del dataset con conteos
- `ciudadesDisponibles()` - Agrupa variantes de municipios
- `observarPuntoPorId(id)` - Flow reactivo del punto (para DetallePuntoViewModel)

#### Flow de búsqueda:
1. Si `query` vacío → caché completa
2. Si `query` lleno → `puntosDao.buscarIdsLibre()` → cruza con caché
3. Si `ciudad` → filtra por clave normalizada
4. Si `ordenarPorCercania` → ordena por distancia GPS

#### Variables:
- `_cacheCompleta` - MutableStateFlow con lista enriquecida (conexiones, fotos, favoritos)
- `puntosFlow` - Flow público de solo lectura
- `blacklistedIds` - IDs excluidos manualmente (actualmente vacío)

**Filtro geográfico**: `cumpleAsturiasSeguro()` - Lógica de 4 pasos para descartar puntos fuera de Asturias

---

### PreferenciasUsuario (DataStore)
**Responsabilidad**: Persistir filtros, favoritos, cámara, tema

#### Grupos de preferencias:

**1. Filtros y búsqueda**:
- `getQueryBusqueda()` / `setQueryBusqueda()` - Texto del SearchView
- `getCiudad()` / `setCiudad()` - Municipio seleccionado
- `getOrdenarPorCercania()` / `setOrdenarPorCercania()` - Chip "Cerca de mí"
- `getCargaRapida()` / `setCargaRapida()` - ≥50 kW
- `getSoloOperativos()` / `setSoloOperativos()` - Status verde
- `getSoloFavoritos()` / `setSoloFavoritos()` - Solo estrellas
- `getTiposConector()` / `setTiposConector()` - Set de IDs

**2. Favoritos**:
- `getFavoritos()` - Set<Int> de IDs marcados
- `setFavorito(id, esFavorito)` - Marca/desmarca individual

**¿Por qué fuera de Room?** Para sobrevivir a migraciones destructivas. Room es caché de API (volátil), favoritos son dato del usuario (duradero).

**3. Cámara del mapa**:
- `getCamaraMapa()` - CamaraGuardada(lat, lng, zoom) o null
- `setCamaraMapa()` - Persiste última posición

**4. Tema**:
- `getTemaSincrono()` - Lectura bloqueante para Application.onCreate()
- `setTema(modo)` - Guarda MODE_NIGHT_FOLLOW_SYSTEM / NO / YES

---

### PuntosDao (Room)
**Responsabilidad**: Consultas SQL sobre caché local

#### Métodos:
- `replaceAll(entities)` - DELETE + INSERT (transacción atómica)
- `buscarIdsLibre(pattern)` - LIKE sobre title, addressLine1, town (COLLATE NOCASE)
- `getPuntos()` - SELECT * ORDER BY title
- `count()` - Número de puntos en caché

**Nota**: Solo guarda metadatos para búsqueda offline. Los detalles (conexiones, operador, fotos) viven en `PuntosRepository._cacheCompleta`.

---

### CidraDatabase
**Responsabilidad**: Singleton de Room

#### Características:
- `version = 6` - Última versión (eliminada columna `isFavorite`)
- `fallbackToDestructiveMigration()` - Borra DB en cambio de esquema (seguro porque favoritos están en DataStore)
- `exportSchema = true` - Valida esquema en compilación

**Patrón singleton**: Construido una vez en `CidraElectricApp.onCreate()`, guardado en propiedad del Application.

---

## 🌐 4. CAPA DE RED

### WebService (Retrofit + Moshi)
**Interfaz**: `OpenChargeMapService`

#### Endpoint:
```kotlin
@GET("poi")
suspend fun getPuntosRecarga(
    @Query("key") key: String,
    @Query("boundingbox") bbox: String?,
    @Query("maxresults") maxResults: Int,
    @Query("countrycode") countryCode: String = "ES"
): List<PuntoRecarga>
```

**URL**: `https://api.openchargemap.io/v3/poi`

**Respuesta**: Array JSON directo `[...]`, no envoltorio `{data: [...]}`

**Configuración**:
- `Moshi` con `KotlinJsonAdapterFactory` para nullabilidad Kotlin
- `MoshiConverterFactory` como converter de Retrofit

---

### NetworkMonitor
**Responsabilidad**: Detectar conectividad real antes de llamar a la API

#### Método:
- `hayConexion()` - true si red activa con `NET_CAPABILITY_INTERNET` + `NET_CAPABILITY_VALIDATED`

**¿Por qué VALIDATED?** Descarta captive portals (WiFi de hotel sin login). Sin esto, `isOnline()` daría `true` aunque HTTP falle.

**Uso**: `PuntosViewModel.refreshPuntos()` comprueba primero, si no hay red → error específico "sin_conexion".

---

## 🛠️ 5. UTILIDADES

### ChargingUi
**Métodos**:
- `getConnectorIcon(id)` - Drawable del tipo (Type2, CCS, CHAdeMO, Schuko...)
- `esTethered(id)` - true si el cable está fijo en el poste
- `powerBoltColorRes(kw)` - Gris <22kW, Azul 22-50kW, Naranja >50kW
- `estadoVisual(ctx, statusId)` - Verde (50), Azul (75), Gris (resto)

**IDs importantes**:
- 25: Type 2 socket (sin cable)
- 1036: Type 2 tethered (con cable)
- 32/33: CCS2
- 2: CHAdeMO

---

### OperatorLogos
**Métodos**:
- `getOperatorLogo(name)` - Drawable del operador (Iberdrola, EDP, PowerDot...)
- `necesitaFondoOscuro(name)` - true para logos claros (PowerDot)

**Operadores soportados**: Iberdrola, Wenea, EDP, Endesa, PowerDot, Tesla, Repsol, Ionity

---

### CiudadNormalizer
**Responsabilidad**: Normalizar nombres de municipios para agrupar variantes

#### Métodos:
- `clave(texto)` - Clave sin tildes, lowercase, primer tramo de `/` → "gijon"
- `mejorVariante(variantes)` - Escoge la más completa (con `/` y tildes)

**Ejemplo**: `["Gijon", "Gijón", "Gijón/Xixón"]` → clave común "gijon" → mejor "Gijón/Xixón"

**Filtros inválidos**: "s/n", "n/a", cadenas <3 letras, sin letras

---

## 🎨 6. ADAPTERS

### PuntosAdapter (RecyclerView)
**Responsabilidad**: Lista de puntos con foto/logo, título, dirección, potencia, conectores, favorito

#### Patrón de comunicación:
```
Vista → ViewHolder (posición) → Adapter (resuelve modelo) → Fragment (lambda)
```

#### ViewHolder:
- `bind(punto)` - Renderiza miniatura, título, dirección, potencia, strip de iconos, estrella
- Listeners instalados en `init`, no en `bind` (performance)

**Lógica de imagen**:
1. `thumbnailUrl` (foto) → CenterCrop
2. Fallback: logo operador → FitCenter
3. Fondo oscuro si logo claro

**DiffCallback**: `areItemsTheSame` por ID, `areContentsTheSame` por igualdad completa

---

### TiposConectorAdapter
**Responsabilidad**: Lista multi-selección de tipos de conector

#### Variables:
- `seleccionActual` - MutableSet<Int> con IDs marcados
- `onCambioSeleccion` - Lambda que avisa al ViewModel en cada cambio

#### Métodos:
- `reemplazarSeleccion(nueva)` - Limpia y marca nuevo conjunto (botón "Limpiar")
- `alternar(id)` - Toggle individual + `notifyItemChanged(pos)`

**ViewHolder**: Click en fila entera alterna checkbox

---

## 📊 7. MODELOS DE DATOS

### PuntoRecarga (API)
**Campos principales**:
- `id` - Identificador único de OpenChargeMap
- `addressInfo` - Coordenadas, dirección, ciudad
- `operatorInfo` - Operador (Iberdrola, EDP...)
- `connections` - Lista de Connection (tipo, potencia)
- `statusType` - Estado (operativo 50, en uso 75...)
- `mediaItems` - Fotos del sitio
- `isFavorite` - Flag local (no viene de API)
- `thumbnailUrl` / `fullImageUrl` - URLs extraídas de mediaItems

### PuntoRecargaEntity (Room)
**Campos** (solo lo necesario para búsqueda offline):
- `id`, `title`, `addressLine1`, `town`, `latitude`, `longitude`
- `thumbnailUrl`, `fullImageUrl`

**No guarda**: conexiones, operador, mediaItems (esos viven en `_cacheCompleta`)

### Connection
- `connectionTypeId` - ID del tipo (25 Type2, 32 CCS...)
- `powerKw` - Potencia en kW
- `levelId` - Nivel de carga (1 lento, 2 medio, 3 rápido)

### StatusType
- `id` - 50 operativo, 75 en uso, resto desconocido
- `isOperational` - Boolean oficial
- `title` - Descripción textual

---

## 🔄 8. FLUJOS COMPLETOS

### Flujo 1: Usuario abre la app
1. `CidraElectricApp.onCreate()` crea Repository, PreferenciasUsuario, NetworkMonitor
2. `MainActivity.onCreate()` obtiene ViewModel compartido
3. `ListaPuntosFragment.onViewCreated()`:
   - Observa `uiState`, `puntosVisibles`, `filtroCiudad`
   - Si `uiState != Success` → `viewModel.refreshPuntos()`
4. `PuntosViewModel.refreshPuntos()`:
   - Comprueba `networkMonitor.hayConexion()`
   - Llama `repository.actualizarPuntosDesdeRed()`
   - Actualiza catálogos (ciudades, conectores)
   - Llama `relanzarBusqueda()`
5. `relanzarBusqueda()` → `repository.buscarPuntos()` → `recalcularPuntosVisibles()`
6. Fragment recibe `puntosVisibles` → `adapter.submitList()`

### Flujo 2: Usuario busca "Oviedo" en SearchView
1. `SearchView.OnQueryTextListener` → `viewModel.actualizarBusqueda("Oviedo")`
2. ViewModel:
   - `_searchQuery.value = "Oviedo"`
   - `preferencias.setQueryBusqueda("Oviedo")` (persiste)
   - `relanzarBusqueda()`
3. Repository:
   - `puntosDao.buscarIdsLibre("%Oviedo%")` → [123, 456, 789]
   - Cruza con `cacheCompleta` → lista filtrada
4. ViewModel: `recalcularPuntosVisibles()` (aplica filtros UI)
5. Fragment: actualiza RecyclerView

### Flujo 3: Usuario activa chip "Cerca de mí"
1. `chip.setOnCheckedChangeListener` → comprueba permiso
2. Si concedido: `actualizarUbicacionParaOrden()`
   - `fusedClient.lastLocation` o `getCurrentLocation()`
   - `viewModel.actualizarUbicacionUsuario(location)`
3. ViewModel:
   - `_ubicacionUsuario.value = location`
   - `ordenarPorCercania == true` → `relanzarBusqueda()`
4. Repository: ordena por distancia GPS
5. Fragment: lista reordenada con los más cercanos arriba

### Flujo 4: Usuario marca favorito
1. Adapter: `onFavoriteToggled(punto)` → ViewModel
2. `toggleFavorite(id, currentStatus)`:
   - `repository.toggleFavorite(id, !currentStatus)`
   - Repository:
     - `preferencias.setFavorito(id, nuevo)` (DataStore)
     - Reordena `_cacheCompleta` (favoritos arriba)
   - ViewModel:
     - Actualiza `_uiState.data` con nuevo flag
     - `relanzarBusqueda()` (reordena lista visible)
3. Fragment: RecyclerView actualizado, estrella cambia

### Flujo 5: Usuario abre detalle en tablet
1. `abrirDetallePunto(punto)` detecta `slidingPane != null`
2. `childFragmentManager.commit` reemplaza `detalleContainer`
3. `slidingPane.openPane()` desliza panel encima
4. `DetallePuntoFragment`:
   - `detalleViewModel.seleccionar(puntoId)`
   - Observa `puntoSeleccionado` (switchMap)
   - Repository emite el punto desde `_cacheCompleta`
5. Fragment: renderiza foto, operador, conectores, ubicación

---

## 🧪 9. TESTING

### Unit Tests
- `PuntosViewModelTest` - Prueba `aplicarFiltrosUi()`
- `CiudadNormalizerTest` - Normalización de municipios
- `ConnectionTypeLabelsTest` - Etiquetas de conectores

### Instrumentation Tests
- `PuntosDaoTest` - Búsqueda en Room
- `ListaPuntosUiTest` - Flujo completo de lista
- `MainActivityTest` - Rotación, navegación

---

## 💡 10. DECISIONES TÉCNICAS IMPORTANTES

### 1. Favoritos en DataStore (no Room)
**Por qué**: Room es caché volátil de la API (`fallbackToDestructiveMigration`). Favoritos son dato del usuario y deben sobrevivir migraciones.

### 2. Búsqueda en Repository, Filtros en ViewModel
**Por qué**: Búsqueda modifica el conjunto base (requiere Room), filtros solo refinan en memoria (UI layer).

### 3. StateFlow en Repository
**Por qué**: DetallePuntoViewModel necesita observar cambios reactivos (favorito, refresh). StateFlow + switchMap = patrón MVVM reactivo.

### 4. NetworkMonitor antes de Retrofit
**Por qué**: Detectar sin conexión inmediatamente evita timeout de 30s y da error específico.

### 5. SlidingPaneLayout para tablet
**Por qué**: Adaptación automática: dos paneles en horizontal, single-pane deslizante en vertical/móvil.

### 6. Normalización de ciudades
**Por qué**: API devuelve "Gijon", "Gijón", "Gijón/Xixón" como entidades separadas. Normalizador agrupa por clave sin tildes.

### 7. Cancelación de Jobs (búsqueda/recálculo)
**Por qué**: Búsquedas rápidas (teclear) pueden generar race conditions. Job.cancel() descarta resultados lentos.

### 8. Cache warming en onResume
**Por qué**: `sincronizarChipsDesdeViewModel()` restaura estado visual tras volver de otra pantalla.

---

## 📝 11. PREGUNTAS TÍPICAS DE DEFENSA

### ¿Qué es MVVM?
Patrón arquitectónico que separa:
- **Model** (Repository, Room, API) - Datos
- **View** (Fragments, Adapters) - UI
- **ViewModel** (PuntosViewModel) - Lógica de presentación, expone LiveData

**Ventaja**: ViewModel sobrevive a rotaciones, View observa cambios reactivamente.

### ¿Qué es LiveData?
Observable lifecycle-aware. Solo notifica a observadores activos (STARTED/RESUMED), evita crashes por fragment destroyed.

### ¿Qué es Flow/StateFlow?
Flow: stream asíncrono de valores (cold por defecto).
StateFlow: hot Flow con valor actual, reemplaza LiveData en arquitecturas modernas.

### ¿Qué es Room?
ORM para SQLite. Genera SQL en compilación, verifica queries, mapea a objetos Kotlin.

### ¿Qué es DataStore?
Sustituto de SharedPreferences. Async por diseño, type-safe con Preferences API, transaccional.

### ¿Qué es Retrofit?
Cliente HTTP type-safe. Convierte interfaces Kotlin en llamadas REST. Usa Moshi para JSON.

### ¿Qué es DiffUtil?
Calcula diferencias entre listas antiguas y nuevas. RecyclerView anima solo los cambios, mejora performance.

### ¿Qué es ViewBinding?
Genera clases type-safe para layouts XML. Reemplaza `findViewById()`, null-safe.

### ¿Qué es Coil?
Librería de carga de imágenes. Soporta cache, placeholders, transformaciones. Usa coroutines.

---

## 🎯 12. CONSEJOS PARA LA DEFENSA

### 1. Explica el flujo completo
Empieza desde la acción del usuario → ViewModel → Repository → Room/API → vuelta a la UI.

### 2. Destaca decisiones no obvias
- Favoritos fuera de Room
- NetworkMonitor antes de Retrofit
- StateFlow para reactividad
- Normalización de ciudades

### 3. Conoce tus números
- `version = 6` de la BD
- `LIMITE_MAPA_CERCA = 20`
- `maxResults = 1000` de la API
- Bounding box de Asturias: `(43.55,-7.05),(42.90,-4.50)`

### 4. Ten ejemplos claros
- StatusTypeID: 50 = operativo, 75 = en uso
- ConnectionTypeID: 25 = Type2, 32/33 = CCS, 2 = CHAdeMO
- Potencia: <22kW lento, 22-50kW medio, >50kW rápido

### 5. Prepara respuestas a "¿Por qué...?"
- ¿Por qué MVVM? Separación de responsabilidades, testeable
- ¿Por qué LiveData? Lifecycle-aware, evita leaks
- ¿Por qué Room? Type-safe, verifica queries en compilación
- ¿Por qué DataStore? Async, transaccional, type-safe

### 6. Muestra que entiendes el ciclo de vida
- ViewModel sobrevive a rotaciones
- Fragment observa solo cuando está activo
- OnBackPressed personalizado en tablet

---

## ✅ CHECKLIST FINAL

- [ ] Puedo explicar el flujo de una búsqueda completa
- [ ] Entiendo la diferencia entre búsqueda y filtrado
- [ ] Sé por qué los favoritos están en DataStore
- [ ] Conozco los IDs clave (status, connectores)
- [ ] Puedo explicar el patrón switchMap del detalle
- [ ] Entiendo la lógica de SlidingPane en tablet
- [ ] Sé cómo funciona NetworkMonitor
- [ ] Puedo explicar el DiffCallback de los adapters
- [ ] Conozco la pipeline: refreshPuntos → relanzarBusqueda → recalcularPuntosVisibles
- [ ] Entiendo la normalización de ciudades

---

**¡Buena suerte en tu defensa! 🚀**
