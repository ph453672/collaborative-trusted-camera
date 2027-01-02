import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.openapi.generator")
    kotlin("plugin.parcelize")
}

tasks.named("preBuild") {
    dependsOn("openApiGenerate")
}

openApiGenerate {
    generatorName.set("kotlin")
    library.set("jvm-retrofit2")
    inputSpec.set("$rootDir/openapi.yaml")
    outputDir.set(layout.buildDirectory.dir("generated/openapi").get().asFile.absolutePath)
    apiPackage.set("org.ctc.app.api")
    invokerPackage.set("org.ctc.app.invoker")
    modelPackage.set("org.ctc.app.dto")
    additionalProperties.set(
        mapOf(
            "serializationLibrary" to "gson",
            "parcelizeModels" to "true",
            "sourceFolder" to "src/main/java"
        )
    )
    globalProperties.set(
        mapOf(
            "supportingFiles" to "CollectionFormats.kt",
            "apis" to "",
            "models" to ""
        )
    )
}

val isTestBuild = System.getenv("TEST_BUILD") == "on"

val robolectricSdk: Configuration by configurations.creating { isTransitive = false }
val copyRobolectricSdk by tasks.registering(Copy::class) {
    from(robolectricSdk)
    into(layout.buildDirectory.dir("robolectric"))
}

android {
    namespace = "org.ctc.app"
    compileSdk = 36

    testBuildType = "release"

    defaultConfig {
        applicationId = "org.ctc.app"
        minSdk = 29
        targetSdk = 35
        versionCode = System.getenv("APP_VERSION_CODE")?.toInt() ?: 1
        versionName = System.getenv("APP_VERSION_NAME") ?: "1.0"
        manifestPlaceholders["GOOGLE_MAPS_KEY"] = System.getenv("GOOGLE_MAPS_KEY") ?: ""
        buildConfigField("boolean", "PARALLEL_ROLES", "${System.getenv("PARALLEL_ROLES") != "off"}")
        buildConfigField("long", "PROOF_INTERVAL_MS", "${(System.getenv("PROOF_INTERVAL_S")?.toLongOrNull() ?: 60L) * 1000}L")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += if (isTestBuild) listOf("arm64-v8a") else listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        create("release") {
            val storeFilePath = System.getenv("UPLOAD_STORE_FILE")
            if (!storeFilePath.isNullOrBlank()) {
                storeFile = file(storeFilePath)
                storePassword = System.getenv("UPLOAD_STORE_PASSWORD")
                keyAlias = System.getenv("UPLOAD_KEY_ALIAS")
                keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    sourceSets {
        named("main") {
            java.srcDir(layout.buildDirectory.dir("generated/openapi/src/main/java"))
        }
    }

    packaging {
        if (isTestBuild) {
            dex.useLegacyPackaging = true
            jniLibs.useLegacyPackaging = true
            resources.excludes += setOf("**/*.kotlin_module", "DebugProbesKt.bin", "META-INF/*.version", "META-INF/proguard/**")
        }
        resources.excludes += setOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/LICENSE.md", "META-INF/NOTICE.md")
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.dependsOn(copyRobolectricSdk)
            it.systemProperty("robolectric.offline", "true")
            it.systemProperty("robolectric.dependency.dir", copyRobolectricSdk.get().destinationDir.path)
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("com.google.android.material:material:1.12.0")

    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.1")

    implementation("androidx.navigation:navigation-fragment-ktx:2.9.1")
    implementation("androidx.navigation:navigation-ui-ktx:2.9.1")

    implementation("androidx.work:work-runtime-ktx:2.10.2")

    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("com.google.android.gms:play-services-maps:18.1.0")

    implementation("io.insert-koin:koin-core:3.5.3")
    implementation("io.insert-koin:koin-android:3.5.3")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.squareup.retrofit2:retrofit:2.12.0")
    implementation("com.squareup.retrofit2:converter-gson:2.12.0")

    implementation("com.google.code.gson:gson:2.11.0")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.21.10")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.21.10")
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310:2.21.10")

    implementation("com.github.bumptech.glide:glide:4.16.0")

    implementation("contentauth:c2pa-android:0.1.2@aar")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")

    implementation(project(":camera"))
    implementation(project(":shared"))

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    // Has to match the SDK in robolectric.properties
    robolectricSdk("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.mockito:mockito-core:5.20.0")

    androidTestImplementation("androidx.test:rules:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.camera:camera-core:1.5.0-alpha06")
    androidTestImplementation("androidx.camera:camera-lifecycle:1.5.0-alpha06")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
}
