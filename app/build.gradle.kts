import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.secrets.gradle.plugin)
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(FileInputStream(localPropertiesFile))
}

android {
    namespace = "es.imovil.cidraelectric"
    compileSdk = 35

    defaultConfig {
        applicationId = "es.imovil.cidraelectric"
        // Mínimo Android 8.0 (Oreo) por requisito del enunciado: "API 26 y
        // posteriores". Subir el `minSdk` también nos deja usar APIs de
        // notificaciones, AdaptiveIcon y vector drawables modernos sin
        // necesidad de comprobaciones `Build.VERSION.SDK_INT`.
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val apiKey = localProperties.getProperty("API_KEY") ?: ""
        buildConfigField("String", "OPEN_CHARGE_MAP_API_KEY", "\"$apiKey\"")

        // La app solo se traduce a castellano e inglés. Le decimos al
        // empaquetador que descarte los recursos del resto de idiomas que
        // arrastren las librerías de AndroidX/Google Play (reduce el tamaño
        // del APK varios cientos de KB) y, además, fuerza que el sistema
        // resuelva siempre a uno de los dos locales soportados sin caer en
        // strings que no hemos traducido.
        resourceConfigurations += listOf("es", "en")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    // Carpeta donde Room volcará el esquema de la base de datos (un JSON por
    // versión). La práctica de persistencia recomienda activar `exportSchema`
    // para que Room valide migraciones; aunque usemos
    // `fallbackToDestructiveMigration` (la BD es caché de API), tener el
    // esquema versionado nos permite detectar cambios involuntarios en
    // revisión de código.
    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
}

kotlin {
    jvmToolchain(11)
}

// La justificación de cada dependencia externa (motivo de elección, uso en el
// proyecto y licencia) está documentada de forma centralizada en
// `docs/LIBRERIAS.md`. Aquí solo se listan los `implementation` para que
// Gradle las resuelva; cualquier cambio de dependencia debe acompañarse del
// correspondiente apunte en ese documento.
dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)

    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.navigation.ui.ktx)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.moshi)
    implementation(libs.moshi.kotlin)

    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(libs.coil)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.play.services.maps)
    implementation(libs.play.services.location)
    implementation(libs.androidx.datastore.preferences)
    // SlidingPaneLayout: contenedor responsive lista/detalle que en pantallas
    // anchas (>= ancho de la suma de ambos paneles) muestra los dos a la vez
    // y en pantallas estrechas alterna entre ellos con un deslizado. Es la
    // forma canónica que recomienda Google para "list-detail layout" en tablet.
    implementation(libs.androidx.slidingpanelayout)
    // Declaración explícita de RecyclerView 1.3.2 (la versión transitiva
    // arrastraba 1.1.0). Necesario para usar `bindingAdapterPosition` y
    // `absoluteAdapterPosition` (API estable desde 1.2). Documentado en
    // `docs/LIBRERIAS.md` como dependencia directa.
    implementation(libs.androidx.recyclerview)

    // ---- Pruebas unitarias locales (src/test) ----
    // Se ejecutan en la JVM de desarrollo, sin emulador. Junit + Mockito para
    // los mocks, kotlinx-coroutines-test para arrancar dispatchers de prueba
    // (necesario porque nuestros ViewModel/Repository usan corrutinas) y
    // arch-core-testing para que los `LiveData` sean síncronos en las
    // aserciones (`InstantTaskExecutorRule`).
    testImplementation(libs.junit)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.arch.core.testing)

    // ---- Pruebas instrumentadas (src/androidTest) ----
    // Necesitan dispositivo o emulador. Incluye Espresso + Barista para tests
    // de UI, Room-testing para abrir bases de datos en memoria desde el DAO,
    // y Mockito-android para mocks que cuelgan de clases de Android.
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.espresso.contrib)
    androidTestImplementation(libs.barista) {
        // Barista trae una versión vieja de Kotlin stdlib que entra en
        // conflicto con la del proyecto; la excluimos para que use la nuestra.
        exclude(group = "org.jetbrains.kotlin")
    }
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.mockito.android)
    androidTestImplementation(libs.mockito.kotlin)
}