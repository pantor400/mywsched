import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
}

// La firma de release NO vive en el repo. Se lee de ~/.config/mysched-release/
// keystore.properties (o de la ruta en la variable MYSCHED_KEYSTORE_PROPS), y solo
// si ese fichero existe: en cualquier otra máquina `bundleRelease` sale sin firmar y
// Play Console lo rechaza, que es el comportamiento querible (ver docs/publicacion.md).
val keystoreProps = Properties().apply {
    val path = System.getenv("MYSCHED_KEYSTORE_PROPS")
        ?: "${System.getProperty("user.home")}/.config/mysched-release/keystore.properties"
    val file = File(path)
    if (file.isFile) file.inputStream().use { load(it) }
}

android {
    namespace = "io.github.pantor400.mysched"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "io.github.pantor400.mysched"
        // Los canales de notificación (Hito 3) piden API 26; Android 7.x queda
        // fuera (~1% de dispositivos en 2026) y el equipo de pruebas es API 36.
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreProps.getProperty("keyAlias") != null) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storeType = keystoreProps.getProperty("storeType", "PKCS12")
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
            // null cuando no hay keystore en la máquina: release sin firmar a propósito.
            signingConfig = signingConfigs.findByName("release")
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
    kotlin {
        compilerOptions {
            jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.navigation.ui.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.material)
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Ref de implementación de org.json para que corra en JVM puro (RoomConverters lo usa).
    testImplementation(libs.json.ref)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
}
