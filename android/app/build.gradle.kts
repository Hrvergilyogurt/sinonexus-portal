plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val generatedPortalAssetsDir = layout.buildDirectory.dir("generated/portalAssets")

val syncPortalAsset by tasks.registering(Copy::class) {
    description = "Copies root index.html into generated Android assets as the offline bundled snapshot."
    from(rootProject.file("../index.html"))
    into(generatedPortalAssetsDir.map { it.dir("portal") })
    rename { "index.html" }
}

android {
    namespace = "io.github.hrvergilyogurt.sinonexus"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.hrvergilyogurt.sinonexus"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"

        buildConfigField(
            "String",
            "PORTAL_REMOTE_URL",
            "\"https://hrvergilyogurt.github.io/sinonexus-portal/index.html\""
        )
        buildConfigField(
            "String",
            "PORTAL_WEB_URL",
            "\"https://hrvergilyogurt.github.io/sinonexus-portal/\""
        )

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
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

    sourceSets {
        getByName("main") {
            assets.srcDir(generatedPortalAssetsDir)
        }
    }

    androidResources {
        // Keep index.html uncompressed or default? Default compression reduces APK size (~600KB vs 2.5MB).
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

tasks.named("preBuild") {
    dependsOn(syncPortalAsset)
}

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
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.browser)
    implementation(libs.kotlinx.coroutines.android)
}
