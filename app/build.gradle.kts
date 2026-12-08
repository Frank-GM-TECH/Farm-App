import java.util.Properties

    plugins {
        id("com.android.application")
        id("org.jetbrains.kotlin.android")
        id("org.jetbrains.kotlin.plugin.compose")
        id("org.jetbrains.kotlin.plugin.serialization")
        id("com.google.devtools.ksp")
        id("com.google.gms.google-services")
    }

    // Se activa cuando el usuario añade su archivo de Firebase.
    //if (file("google-services.json").isFile) {
    //    apply(plugin = "com.google.gms.google-services")
    //}

// La clave de Maps SDK se suministra SOLO desde local.properties (ignorado por Git)
// o desde la variable de entorno MAPS_API_KEY. Debe tener restricciones Android.
val mapsApiKey = run {
    val properties = Properties()
    val local = rootProject.file("local.properties")
    if (local.isFile) local.inputStream().use { properties.load(it) }
    properties.getProperty("MAPS_API_KEY")?.takeIf { it.isNotBlank() }
        ?: providers.environmentVariable("MAPS_API_KEY").orNull.orEmpty()
}
val mapsApiKeyLiteral = "\"" + mapsApiKey.replace("\\", "\\\\")
    .replace("\"", "\\\"") + "\""

android {
        namespace = "com.example.farmapp"
        compileSdk = 36

        defaultConfig {
            applicationId = "com.example.farmapp"
            minSdk = 26
            targetSdk = 35
            versionCode = 1
            versionName = "0.1.0"
            testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            
            // Una clave vacía permite compilar, pero el mapa exige configurar
            // MAPS_API_KEY localmente antes de utilizar Google Maps/Places.
            buildConfigField("String", "MAPS_API_KEY", mapsApiKeyLiteral)
            manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey
            // Cotización desactivada por defecto; solo se habilita en el flavor Play Store.
            buildConfigField("boolean", "ENABLE_DELIVERY_QUOTE", "false")
        }

        buildTypes {
            release {
                isMinifyEnabled = false
                proguardFiles(
                    getDefaultProguardFile("proguard-android-optimize.txt"),
                    "proguard-rules.pro"
                )
            }
            debug { isDebuggable = true }
        }
        // =============================================
    // FARMAPP - ENTORNOS DE EJECUCIÓN
    // =============================================

        flavorDimensions += "environment"

        productFlavors {

            create("normal") {
                dimension = "environment"

                // Cambiar a true solo después de configurar Play Integrity
                // para la APK instalada fuera de Google Play.
                // false mantiene normalDebug operativo con App Check Debug.
                buildConfigField(
                    "boolean",
                    "USE_PLAY_INTEGRITY_APP_CHECK",
                    "false"
                )
            }

            // Aplicación ya registrada en Google Play; conservar el applicationId.
            // La versión de publicación avanza sin afectar normalDebug ni hu04Test.
            // Usa app/src/playStore/google-services.json de farm-app-c5291.
            create("playStore") {
                dimension = "environment"
                applicationId = "com.frankgmtech.farmapp"
                versionCode = 4
                versionName = "0.3.1"
                // El backend quoteDelivery ya está desplegado en el proyecto real.
                buildConfigField("boolean", "ENABLE_DELIVERY_QUOTE", "true")
                // Google Play exige API 36 para nuevas apps desde agosto de 2026.
                // Se aplica solo a Play Store; normalDebug conserva targetSdk 35.
                targetSdk = 36

                // playStoreRelease usa Play Integrity por ser una compilacion release.
                // playStoreDebug conserva el proveedor Debug hasta configurar App Check.
                buildConfigField(
                    "boolean",
                    "USE_PLAY_INTEGRITY_APP_CHECK",
                    "false"
                )
            }

            create("hu04Test") {
                dimension = "environment"

                // HU04 conserva su proveedor App Check de depuración.
                buildConfigField(
                    "boolean",
                    "USE_PLAY_INTEGRITY_APP_CHECK",
                    "false"
                )

                applicationIdSuffix = ".hu04test"
                versionNameSuffix = "-HU04-TEST"
            }
        }

        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }


        buildFeatures {
            compose = true
            viewBinding = true
            buildConfig = true
        }
        testOptions { unitTests.isIncludeAndroidResources = true }
        packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
    val composeBomVersion = "2026.06.00"
    val roomVersion = "2.8.5"
    val workVersion = "2.11.2"
    val navigationVersion = "2.9.8"
    val cameraXVersion = "1.5.3"
    // Vico 2.3.6: compatible con Kotlin 2.2.21, Compose 1.9.x y compileSdk 36.
    val vicoVersion = "2.3.6"

    // Dependencias de los 32 cotejos, centralizadas en un solo lugar.
    dependencies {
        implementation(platform("androidx.compose:compose-bom:$composeBomVersion"))
        androidTestImplementation(platform("androidx.compose:compose-bom:$composeBomVersion"))

        implementation("androidx.core:core-ktx:1.17.0")
        implementation("androidx.activity:activity-compose:1.10.1")
        implementation("androidx.compose.ui:ui")
        implementation("androidx.compose.ui:ui-tooling-preview")
        implementation("androidx.compose.ui:ui-viewbinding")
        implementation("androidx.compose.foundation:foundation")
        implementation("androidx.compose.animation:animation")
        implementation("androidx.compose.material3:material3")
        implementation("com.patrykandpatrick.vico:compose:$vicoVersion")
        implementation("com.patrykandpatrick.vico:compose-m3:$vicoVersion")
        implementation("androidx.compose.material3:material3-window-size-class")
        implementation("androidx.compose.material:material-icons-extended:1.7.8")

        implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
        implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
        implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
        implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
        implementation("androidx.lifecycle:lifecycle-viewmodel-savedstate:2.9.4")

        implementation("androidx.navigation:navigation-compose:$navigationVersion")
        implementation("androidx.navigation:navigation-fragment-ktx:$navigationVersion")
        implementation("androidx.fragment:fragment-ktx:1.8.9")
        implementation("androidx.recyclerview:recyclerview:1.4.0")
        implementation("com.google.android.material:material:1.12.0")

        implementation("androidx.room:room-runtime:$roomVersion")
        implementation("androidx.room:room-ktx:$roomVersion")
        ksp("androidx.room:room-compiler:$roomVersion")
        implementation("androidx.datastore:datastore-preferences:1.2.1")
        implementation("androidx.work:work-runtime-ktx:$workVersion")

        implementation("com.squareup.retrofit2:retrofit:2.11.0")
        implementation("com.squareup.retrofit2:converter-scalars:2.11.0")
        implementation("com.squareup.retrofit2:converter-kotlinx-serialization:2.11.0")
        implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
        implementation("io.coil-kt:coil-compose:2.7.0")
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")

        implementation(platform("com.google.firebase:firebase-bom:34.19.0"))
        implementation("com.google.firebase:firebase-auth")
        implementation("com.google.firebase:firebase-firestore")
        implementation("com.google.firebase:firebase-storage")
        implementation("com.google.firebase:firebase-functions")
        // HU01: Credential Manager + Google Identity Services; mantiene correo/contraseña.
        implementation("androidx.credentials:credentials:1.3.0")
        implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
        implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
        implementation("androidx.exifinterface:exifinterface:1.4.2")
        
        // Google Maps & Places para Logística (Versiones compatibles con SDK 35/36)
        implementation("com.google.maps.android:maps-compose:6.1.1")
        implementation("com.google.android.gms:play-services-maps:19.0.0")
        implementation("com.google.android.libraries.places:places:4.0.0")

        implementation("io.coil-kt:coil-compose:2.6.0")


        // =====================================
        // HU03 - ESCÁNER DE CÓDIGOS DE BARRAS
        // =====================================

        // CameraX: cámara y análisis de imágenes.
        implementation("androidx.camera:camera-core:$cameraXVersion")
        implementation("androidx.camera:camera-camera2:$cameraXVersion")
        implementation("androidx.camera:camera-lifecycle:$cameraXVersion")
        implementation("androidx.camera:camera-view:$cameraXVersion")

        // ML Kit: lector de códigos de barras
        // con modelo incluido para uso sin conexión.
        implementation("com.google.mlkit:barcode-scanning:17.3.0")


        // HU03 - Proporciona ListenableFuture para CameraX.
        implementation("com.google.guava:guava:33.4.8-android")

        // HU03 - IA para interpretar búsquedas por voz
        implementation("com.google.firebase:firebase-ai")

        implementation("com.google.firebase:firebase-appcheck")
        implementation("com.google.firebase:firebase-appcheck-debug")
        implementation("com.google.firebase:firebase-appcheck-playintegrity")


        testImplementation("junit:junit:4.13.2")
        testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")

        androidTestImplementation("androidx.test:core-ktx:1.7.0")
        androidTestImplementation("androidx.test.ext:junit:1.3.0")
        androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
        androidTestImplementation("androidx.test:runner:1.7.0")
        androidTestImplementation("androidx.compose.ui:ui-test-junit4")
        androidTestImplementation("androidx.navigation:navigation-testing:$navigationVersion")
        androidTestImplementation("androidx.room:room-testing:$roomVersion")
        androidTestImplementation("androidx.work:work-testing:$workVersion")
        androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
        debugImplementation("androidx.compose.ui:ui-tooling")
        debugImplementation("androidx.compose.ui:ui-test-manifest")
    }
