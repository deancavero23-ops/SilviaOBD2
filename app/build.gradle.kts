plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.silviaobd2"
    compileSdk = 35

    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("SILVIA_KEYSTORE_FILE") ?: "silvia.pfx")
            storeType = "PKCS12"
            storePassword = System.getenv("SILVIA_STORE_PASSWORD") ?: ""
            keyAlias = System.getenv("SILVIA_KEY_ALIAS") ?: ""
            keyPassword = System.getenv("SILVIA_KEY_PASSWORD") ?: ""
        }
    }

    defaultConfig {
        applicationId = "com.silviaobd2"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-demo"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
