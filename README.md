# CidraElectric

Aplicación Android para localizar puntos de recarga de vehículos eléctricos en España.

## Características

- 📍 Mapa interactivo con puntos de recarga
- 📋 Lista detallada de estaciones
- 🔍 Búsqueda y filtros avanzados (ciudad, tipo de conector, proximidad)
- ⭐ Favoritos y preferencias guardadas
- 🌐 Soporte multiidioma (Español/Inglés)
- 📱 Adaptado para móviles y tablets

## Tecnologías

- **Arquitectura:** MVVM (Model-View-ViewModel)
- **Navegación:** Navigation Component + Fragments
- **Datos locales:** Room Database
- **Datos remotos:** Retrofit + Open Charge Map API
- **Mapas:** Google Maps SDK
- **Imágenes:** Coil
- **Preferencias:** DataStore

## Requisitos

- Android API 26+ (Android 8.0 Oreo)
- Google Maps API Key (configurar en `local.properties`)

## Compilación

```bash
./gradlew assembleDebug
```

## Autor

Desarrollado como proyecto de Programación de Dispositivos Móviles.
