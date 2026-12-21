import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "io.github.njko.boardmeeting.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
        androidResources {
            enable = true
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { cible ->
        cible.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    // Groupe « jvmCommun » (Android + ordinateur) ajouté au modèle de hiérarchie par défaut.
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jvmCommun") {
                withJvm()
                withCompilations { it.target.platformType == KotlinPlatformType.androidJvm }
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.androidx.navigation.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        // Code JVM partagé par Android et l'ordinateur (groupe « jvmCommun » ci-dessus) :
        // cryptographie Java, WebSocket OkHttp.
        getByName("jvmCommunMain").dependencies {
            implementation(libs.okhttp)
        }
        androidMain.dependencies {
            implementation(libs.webrtc.android)
            implementation(libs.kotlinx.coroutines.android)
        }
        // Captures des écrans de jeu (CapturesTest) : rendu Skia hors écran.
        getByName("desktopTest").dependencies {
            implementation(compose.desktop.currentOs)
        }
        getByName("desktopMain").dependencies {
            // WebRTC natif : bibliothèque Java et ses binaires pour chaque système.
            val webrtc = "dev.onvoid.webrtc:webrtc-java:${libs.versions.webrtc.java.get()}"
            implementation(webrtc)
            for (systeme in listOf("windows-x86_64", "linux-x86_64", "macos-x86_64", "macos-aarch64")) {
                implementation("$webrtc:$systeme")
            }
        }
    }
}
