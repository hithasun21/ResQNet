plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.resqnet"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.resqnet"

        minSdk = 26
        targetSdk = 34

        versionCode = 1
        versionName = "1.0.0"

        /*
         * Android emulator -> computer localhost.
         *
         * 10.0.2.2 refers to the host machine from the
         * Android Emulator.
         */
        buildConfigField(
            "String",
            "API_BASE_URL",
            "\"http://10.0.2.2:8000/\""
        )

        buildConfigField(
            "int",
            "DEFAULT_TTL",
            "8"
        )

        buildConfigField(
            "int",
            "MAX_HOP_COUNT",
            "10"
        )
    }

    buildTypes {

        debug {
            isMinifyEnabled = false
        }

        release {
            isMinifyEnabled = true

            proguardFiles(
                getDefaultProguardFile(
                    "proguard-android-optimize.txt"
                ),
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

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {

    // ---------------------------------------------------------
    // AndroidX
    // ---------------------------------------------------------

    implementation("androidx.core:core-ktx:1.12.0")

    implementation(
        "androidx.appcompat:appcompat:1.6.1"
    )

    implementation(
        "com.google.android.material:material:1.11.0"
    )

    implementation(
        "androidx.constraintlayout:constraintlayout:2.1.4"
    )

    implementation(
        "androidx.activity:activity-ktx:1.8.2"
    )

    implementation(
        "androidx.fragment:fragment-ktx:1.6.2"
    )

    // ---------------------------------------------------------
    // Lifecycle / MVVM
    // ---------------------------------------------------------

    implementation(
        "androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0"
    )

    implementation(
        "androidx.lifecycle:lifecycle-livedata-ktx:2.7.0"
    )

    implementation(
        "androidx.lifecycle:lifecycle-runtime-ktx:2.7.0"
    )

    implementation(
        "androidx.lifecycle:lifecycle-service:2.7.0"
    )

    // ---------------------------------------------------------
    // Coroutines
    // ---------------------------------------------------------

    implementation(
        "org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3"
    )

    implementation(
        "org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3"
    )

    // ---------------------------------------------------------
    // Room
    // ---------------------------------------------------------

    implementation(
        "androidx.room:room-runtime:2.7.2"
    )

    implementation(
        "androidx.room:room-ktx:2.7.2"
    )

    ksp(
        "androidx.room:room-compiler:2.7.2"
    )

    // ---------------------------------------------------------
    // WorkManager
    // ---------------------------------------------------------

    implementation(
        "androidx.work:work-runtime-ktx:2.9.0"
    )

    // ---------------------------------------------------------
    // Retrofit / OkHttp / Moshi
    // ---------------------------------------------------------

    implementation(
        "com.squareup.retrofit2:retrofit:2.9.0"
    )

    implementation(
        "com.squareup.retrofit2:converter-moshi:2.9.0"
    )

    implementation(
        "com.squareup.okhttp3:okhttp:4.12.0"
    )

    implementation(
        "com.squareup.okhttp3:logging-interceptor:4.12.0"
    )

    implementation(
        "com.squareup.moshi:moshi-kotlin:1.15.0"
    )

    ksp(
        "com.squareup.moshi:moshi-kotlin-codegen:1.15.0"
    )

    // ---------------------------------------------------------
    // Location
    // ---------------------------------------------------------

    implementation(
        "com.google.android.gms:play-services-location:21.1.0"
    )

    implementation(
        "com.google.android.gms:play-services-maps:18.2.0"
    )

    // ---------------------------------------------------------
    // Firebase
    // ---------------------------------------------------------

    implementation(
        platform("com.google.firebase:firebase-bom:32.7.0")
    )

    implementation(
        "com.google.firebase:firebase-firestore-ktx"
    )

    // ---------------------------------------------------------
    // Security
    // ---------------------------------------------------------

    implementation(
        "androidx.security:security-crypto:1.1.0-alpha06"
    )

    // ---------------------------------------------------------
    // Splash screen
    // ---------------------------------------------------------

    implementation(
        "androidx.core:core-splashscreen:1.0.1"
    )

    // ---------------------------------------------------------
    // Testing
    // ---------------------------------------------------------

    testImplementation(
        "junit:junit:4.13.2"
    )

    androidTestImplementation(
        "androidx.test.ext:junit:1.1.5"
    )

    androidTestImplementation(
        "androidx.test.espresso:espresso-core:3.5.1"
    )
}