plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "fr.karma.workai"
    compileSdk = 35

    defaultConfig {
        // ID distinct de l'app KARMA-VIDEO-AI existante : installation côte à
        // côte, aucun écrasement, pas de conflit de signature.
        applicationId = "fr.karma.workai.v2"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "2.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Zéro dépendance externe (patron KARMA CYBER) : Android SDK seul.
    testImplementation("junit:junit:4.13.2")
}
