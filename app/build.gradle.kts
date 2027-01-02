import com.android.build.api.artifact.SingleArtifact
import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
    alias(libs.plugins.aboutlibraries)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

// The list on the licences screen, made from what is really in the app. Offline: a build never asks the network.
aboutLibraries {
    offlineMode = true
    collect {
        fetchRemoteLicense = false
        fetchRemoteFunding = false
    }
    export {
        excludeFields.addAll("developers", "funding", "description", "organization", "scm")
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

android {
    namespace = "com.dculus.tepal"
    // Compose 1.13 refuses to build against 37.0; 37.1 is a minor API level of the same release.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.dculus.tepal"
        minSdk = 30
        targetSdk = 37
        versionCode = providers.gradleProperty("versionCode").map(String::toInt).getOrElse(1)
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionName = providers.gradleProperty("versionName").getOrElse("0.1.0")
    }

    // Only the release workflow sets these. Without them a release build is simply unsigned.
    val keystorePath = providers.environmentVariable("SIGNING_KEYSTORE_PATH").orNull
    if (keystorePath != null) {
        signingConfigs.create("release") {
            storeFile = file(keystorePath)
            storePassword = providers.environmentVariable("SIGNING_STORE_PASSWORD").get()
            keyAlias = providers.environmentVariable("SIGNING_KEY_ALIAS").get()
            keyPassword = providers.environmentVariable("SIGNING_KEY_PASSWORD").get()
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Only the release workflow uploads it, so other builds need neither network nor account.
            configure<CrashlyticsExtension> {
                mappingFileUploadEnabled = providers.gradleProperty("uploadCrashlyticsMapping").orNull == "true"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Google Play delivers the face models apart from the app. An APK has no such pack, so debug builds carry them inside;
    // -PbundleFaceModel=true does the same for a release APK that is not installed from Play.
    assetPacks += ":facemodel"
    sourceSets.getByName("debug").assets.directories.add("../facemodel/src/main/assets")
    // The models that read text in photos come the same way, and the same property puts them inside.
    assetPacks += ":textmodel"
    sourceSets.getByName("debug").assets.directories.add("../textmodel/src/main/assets")
    if (providers.gradleProperty("bundleFaceModel").orNull == "true") {
        sourceSets.getByName("release").assets.directories.add("../facemodel/src/main/assets")
        sourceSets.getByName("release").assets.directories.add("../textmodel/src/main/assets")
        sourceSets.getByName("release").assets.directories.add("../describemodel/src/main/assets")
    }
    // The model for search by description goes the same way, with the same property.
    assetPacks += ":describemodel"
    sourceSets.getByName("debug").assets.directories.add("../describemodel/src/main/assets")
    androidResources {
        // Read by mapping the file, which a compressed one does not allow.
        noCompress += listOf("tflite", "letters", "describe/pieces.txt", "describe/limits.bin")
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        warningsAsErrors = true
        // These fail a build only because time has passed; versions are reviewed at each phase.
        disable += listOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

// The manifest guard test reads what actually ships, so it needs those variants' merged manifests.
abstract class MergedManifestArguments : CommandLineArgumentProvider {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifests: ConfigurableFileCollection

    override fun asArguments() =
        listOf("-Dtepal.mergedManifests=" + manifests.files.joinToString(File.pathSeparator))
}

val mergedManifests = objects.fileCollection()

androidComponents {
    // Not the two variants the baseline profile tool adds for its own use.
    onVariants { variant ->
        if (variant.name in setOf("debug", "release")) mergedManifests.from(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
    }
}

tasks.withType<Test>().configureEach {
    jvmArgumentProviders.add(
        objects.newInstance<MergedManifestArguments>().apply { manifests.from(mergedManifests) },
    )
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.core.splashscreen)
    implementation(libs.serialization.core)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    // Hilt 2.61 ships a metadata reader that stops at Kotlin 2.4.
    ksp(libs.kotlin.metadata.jvm)
    implementation(libs.coroutines.android)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.hilt.lifecycle.viewmodel.compose)
    implementation(libs.coil.compose)
    implementation(libs.telephoto.coil)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui.compose)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.exifinterface)
    implementation(libs.print)
    implementation(libs.aboutlibraries.core)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    constraints {
        // Annotations only. Firebase brings 2.28, the device tests need 2.30, and both must get the same.
        implementation(libs.errorprone.annotations)
    }
    implementation(libs.litert)
    implementation(libs.play.asset.delivery)
    implementation(libs.work.runtime)
    implementation(libs.profileinstaller)
    baselineProfile(project(":baselineprofile"))

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.room.testing)
    testImplementation(libs.work.testing)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.coroutines.test)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.compose.ui.test.accessibility)
    // Device tests resolve against the app's own versions, and the test libraries need this one newer.
    constraints {
        debugImplementation("androidx.concurrent:concurrent-futures:1.2.0")
    }
}
