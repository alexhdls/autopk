import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

fun mapsApiKey(): String {
    val defaults = Properties().apply {
        rootProject.file("local.defaults.properties")
            .takeIf { it.exists() }
            ?.inputStream()
            ?.use(::load)
    }
    val local = Properties(defaults).apply {
        rootProject.file("local.properties")
            .takeIf { it.exists() }
            ?.inputStream()
            ?.use(::load)
    }
    return local.getProperty("MAPS_API_KEY", "DEFAULT_API_KEY")
}

android {
    namespace = "com.example.autopkmobileapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.autopkmobileapp"
        minSdk = 24
        targetSdk = 36
        versionCode = 3
        versionName = "1.3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey()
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
        compose = true
        buildConfig = true
    }
}

afterEvaluate {
    val versionName =
        android.defaultConfig.versionName ?: error("versionName must be set in defaultConfig")
    tasks.register<Copy>("packageDevApk") {
        dependsOn(tasks.named("assembleDebug"))
        from(layout.buildDirectory.file("outputs/apk/debug/app-debug.apk"))
        into(rootProject.layout.projectDirectory.dir("releases"))
        rename { _: String -> "AutoPK-dev-$versionName.apk" }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.google.maps.compose)
    implementation(libs.google.play.services.location)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
