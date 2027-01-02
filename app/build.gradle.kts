plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.minegociobelleza"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.minegociobelleza"
        setProperty("archivesBaseName", "Vendi")
        minSdk = 24
        targetSdk = 35
        // Siempre sube: 1000 + número de corrida de GitHub Actions
        versionCode = 1000 + (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0)
        versionName = "1.0.0-fase1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        getByName("debug") { }
        create("release") {
            val ks = System.getenv("KEYSTORE_FILE")
            if (!ks.isNullOrBlank()) {
                storeFile = file(ks)
                // La CI solo entrega KEYSTORE_FILE (desde KEYSTORE_B64). Las contraseñas
                // y el alias mantienen el valor histórico "minegocio" si no se sobreescriben
                // con KEYSTORE_PASSWORD / KEYSTORE_ALIAS / KEY_PASSWORD.
                // TODO(release): fallback temporal "minegocio". Quitar cuando el workflow pase KEYSTORE_PASSWORD/KEY_ALIAS/KEY_PASSWORD como secrets. Ver README.
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "minegocio"
                keyAlias = System.getenv("KEYSTORE_ALIAS") ?: "minegocio"
                keyPassword = System.getenv("KEY_PASSWORD") ?: "minegocio"
            }
        }
    }

    buildTypes {
        release {
            // Release usa únicamente la clave configurada por variables de entorno.
            // Sin KEYSTORE_FILE no se firma con la clave de depuración.
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    tasks.matching { it.name.contains("Release", ignoreCase = true) }.configureEach {
        doFirst {
            if (System.getenv("KEYSTORE_FILE").isNullOrBlank()) {
                throw GradleException(
                    "Faltan KEYSTORE_FILE, KEYSTORE_PASSWORD, KEY_ALIAS y KEY_PASSWORD para firmar release."
                )
            }
        }
    }

    applicationVariants.all {
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName = "Vendi.apk"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        // Robolectric necesita los recursos del APK para dibujar las capturas
        unitTests.isIncludeAndroidResources = true
    }
}

// Robolectric baja su runtime de Android a ~/.m2 en la primera corrida.
// Al declararlo como dependencia, Gradle lo descarga y lo guarda en su caché:
// la CI deja de depender de la red del runner en cada prueba.
// Una configuración por versión: son el mismo módulo y Gradle se quedaría solo con una.
// Guarda el esquema de cada versión de la base de datos en app/schemas.
// Así se puede comprobar que una migración coincide con las tablas reales.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

val runtimeRobolectric34: Configuration by configurations.creating
val runtimeRobolectric35: Configuration by configurations.creating

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    // JSON real para las pruebas: el de Android no funciona fuera del teléfono
    testImplementation("org.json:json:20231013")
    // Capturas de pantalla en la JVM, sin emulador
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    // Runtime de Android para las pruebas de Robolectric (SDK 34 y 35)
    runtimeRobolectric34("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    runtimeRobolectric35("org.robolectric:android-all-instrumented:15-robolectric-12650502-i7")
}

val carpetaRobolectric = layout.buildDirectory.dir("robolectric-runtime")

val copiarRuntimeRobolectric = tasks.register<Sync>("copiarRuntimeRobolectric") {
    description = "Copia el runtime de Android de Robolectric sin depender de ~/.m2"
    from(runtimeRobolectric34, runtimeRobolectric35)
    into(carpetaRobolectric)
}

// Las capturas necesitan que Robolectric descargue su runtime de Android.
// En GitHub Actions no hay red para eso: allí se saltan y no rompen la CI.
tasks.withType(org.gradle.api.tasks.testing.Test::class.java).configureEach {
    dependsOn(copiarRuntimeRobolectric)
    // Lee el runtime ya descargado: si no hay red, las pruebas siguen corriendo
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", carpetaRobolectric.get().asFile.absolutePath)
    if (System.getenv("GITHUB_ACTIONS") != null) {
        exclude("**/Capturas*Test.class")
    }
}
