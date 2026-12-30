import java.io.File as IoFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    id("com.google.gms.google-services")
}

android {
    namespace = "com.ns1.signalfx"
    compileSdk = 37

    signingConfigs {
        create("release") {
            // Keystore NS1 de upload: chave RSA original + certificado de upload da Play (SHA1 81:E2:6B...)
            storeFile = file(System.getProperty("user.home") + "/.ns1/ns1-upload.p12")
            storePassword = System.getenv("NS1_KEYSTORE_PW")
                ?: IoFile(System.getProperty("user.home"), ".ns1/keystore.pw").takeIf { it.exists() }?.readText()?.trim()
            keyAlias = "ns1"
            keyPassword = storePassword
            storeType = "PKCS12"
        }
    }

    configurations.configureEach {
        exclude(group = "com.google.android.gms", module = "play-services-ads")
        exclude(group = "com.google.android.gms", module = "play-services-ads-lite")
    }

    defaultConfig {
        applicationId = "com.ns1.signalfx"
        minSdk = 24
        targetSdk = 36
        versionCode = 80
        versionName = "3.5.0.80"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        }
    }

    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.messaging)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Ads
    implementation(libs.gma.next.gen)
    implementation(libs.play.review.ktx)
    implementation(libs.user.messaging.platform)
    implementation(libs.play.app.update)
    implementation(libs.play.app.update.ktx)

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
