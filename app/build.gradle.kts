
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
    id("com.google.firebase.crashlytics")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

android {
    namespace = "com.empowerswr.luksave"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.empowerswr.luksave"
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "4.0"
    }
    signingConfigs {
        create("release") {
            // Signing values live only in the global ~/.gradle/gradle.properties, never in this repo
            storeFile = (properties["RELEASE_STORE_FILE"] as String?)?.let { file(it) }
            storePassword = properties["RELEASE_STORE_PASSWORD"] as String? ?: ""
            keyAlias = properties["RELEASE_KEY_ALIAS"] as String? ?: "upload"
            keyPassword = properties["RELEASE_KEY_PASSWORD"] as String? ?: ""
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
        }
        debug {
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    configurations {
        all {
            exclude(mapOf("group" to "com.github.barteksc"))
            resolutionStrategy {
                cacheDynamicVersionsFor(0, "seconds")
                cacheChangingModulesFor(0, "seconds")
            }
        }
    }
    buildFeatures {
        compose = true
    }


    ndkVersion = "30.0.16248370"

    packaging {
        resources {
            excludes.addAll(listOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/NOTICE",
                "META-INF/ASL2.0",
                "META-INF/LGPL2.1",
                "META-INF/FastDoubleParser-LICENSE",
                "META-INF/io.netty.versions.properties",
                "META-INF/INDEX.LIST",
                "**/libjniPdfium.so",
                "**/libmodft2.so",
                "**/libmodpdfium.so",
                "**/libmodpng.so"
            ))
        }
    }

}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.bundles.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.bundles.retrofit)
    implementation(libs.bundles.okhttp)
    if (android.buildTypes.getByName("debug").isDebuggable) {
        implementation(libs.okhttp.logging.interceptor)
    }
    implementation(platform(libs.firebase.bom))
    implementation(libs.bundles.firebase)
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.java.jwt)
    implementation(libs.material)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.retrofit.converter.scalars)
    implementation(libs.mlkit.document.scanner)
    // ID photo: CameraX + bundled (offline) ML Kit face detection. Dan must Gradle Sync.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.face.detection)
    implementation(libs.androidx.exifinterface)
    // Survey feed: open surveys in a Chrome Custom Tab (outside the app, so the app cannot read the survey)
    implementation(libs.androidx.browser)
    testImplementation(libs.junit)
    implementation(libs.play.services.location)
    implementation(libs.play.services.auth) // Phone Number Hint for the contact form
    implementation(libs.signature.pad)
    implementation(libs.play.services.maps)
    implementation(libs.androidx.foundation)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.coil.compose)
    implementation(libs.s3) {
        exclude(group = "software.amazon.awssdk", module = "third-party-jackson-core")
    }
    implementation(libs.jackson.core)
    implementation(libs.timber)
    implementation(libs.firebase.crashlytics)
    implementation(libs.json)
    // PDF Viewer
    implementation("com.github.alamin5g:Alamin5G-PDF-Viewer:v1.0.17")
    // iText 7 Android (clean single artifact)
    implementation("com.itextpdf.android:itext7-core-android:7.2.5") {
        exclude(group = "com.itextpdf", module = "commons")
        exclude(group = "com.itextpdf", module = "kernel")
        exclude(group = "com.itextpdf", module = "layout")
        exclude(group = "com.itextpdf", module = "io")
        exclude(group = "com.itextpdf", module = "forms")
    }

}