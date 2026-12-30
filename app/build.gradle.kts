import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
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
        versionName = providers.gradleProperty("versionName").getOrElse("0.1.0")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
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

// The manifest guard test reads what actually ships, so it needs every variant's merged manifest.
abstract class MergedManifestArguments : CommandLineArgumentProvider {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifests: ConfigurableFileCollection

    override fun asArguments() =
        listOf("-Dtepal.mergedManifests=" + manifests.files.joinToString(File.pathSeparator))
}

val mergedManifests = objects.fileCollection()

androidComponents {
    onVariants { variant ->
        mergedManifests.from(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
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

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
