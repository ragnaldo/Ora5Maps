import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Chaves de API opcionais embutidas no APK: keys.properties na raiz (fora do Git) ou variáveis de ambiente.
// Sem elas, o app pede as chaves em Ajustes. Nunca commitar keys.properties: o repositório é público.
val apiKeys = Properties().apply {
    rootProject.file("keys.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun apiKey(name: String): String =
    (apiKeys.getProperty(name) ?: System.getenv(name) ?: "").trim().replace("\\", "").replace("\"", "")

// Assinatura fixa do release: a chave vem do ambiente (segredos do GitHub no Actions), nunca do repositório.
val releaseKeystore: String? = System.getenv("ORA5_KEYSTORE_PATH")?.takeIf { it.isNotBlank() && file(it).exists() }

android {
    namespace = "br.ora5maps.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "br.ora5maps"
        minSdk = 30
        targetSdk = 35
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "1.0"
        // Celulares atuais (Galaxy Fold incluso) são ARM64: corta ~30 MB de bibliotecas nativas do MapLibre.
        ndk { abiFilters += listOf("arm64-v8a") }
        buildConfigField("String", "DEFAULT_OCM_KEY", "\"${apiKey("ORA5_OCM_KEY")}\"")
        buildConfigField("String", "DEFAULT_ORS_KEY", "\"${apiKey("ORA5_ORS_KEY")}\"")
    }

    signingConfigs {
        create("release") {
            if (releaseKeystore != null) {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("ORA5_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ORA5_KEY_ALIAS")
                keyPassword = System.getenv("ORA5_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (releaseKeystore != null) {
                signingConfigs.getByName("release")
            } else {
                logger.warn("APK sem assinatura fixa: defina ORA5_KEYSTORE_PATH e as senhas para assinar o release.")
                signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                // Opcional, só na máquina local: espelho para o Robolectric baixar o android-all.
                providers.gradleProperty("robolectricRepoUrl").orNull?.let {
                    test.systemProperty("robolectric.dependency.repo.url", it)
                }
            }
        }
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)

    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material.icons)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime.ktx)
    implementation(libs.coroutines.android)
    implementation(libs.car.app)
    implementation(libs.car.app.projected)
    implementation(libs.maplibre)
    implementation(libs.play.services.location)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.car.app.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.work.testing)
}
