import org.gradle.api.GradleException
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

fun resolveVersionFromTag(rawTag: String?): Pair<Int, String> {
    val trimmed = rawTag?.trim().orEmpty()
    if (trimmed.isEmpty()) {
        return 1 to "0.1.0-dev"
    }
    val match = Regex("^v?(\\d+)\\.(\\d+)(?:\\.(\\d+))?$").matchEntire(trimmed)
        ?: throw GradleException(
            "Invalid VERSION_NAME '$trimmed'. Expected format: v<major>.<minor>[.<patch>] (e.g. v0.22 or v1.0.3)."
        )
    val major = match.groupValues[1].toInt()
    val minor = match.groupValues[2].toInt()
    val patch = match.groupValues[3].takeIf { it.isNotEmpty() }?.toInt() ?: 0
    if (minor >= 1000 || patch >= 1000) {
        throw GradleException(
            "Version segments minor ($minor) and patch ($patch) must be < 1000 to avoid versionCode overflow."
        )
    }
    val code = Math.addExact(
        Math.addExact(Math.multiplyExact(major, 1_000_000), Math.multiplyExact(minor, 1_000)),
        patch
    )
    if (code <= 0) {
        throw GradleException("Computed versionCode ($code) must be > 0.")
    }
    val name = trimmed.removePrefix("v")
    return code to name
}

val (resolvedVersionCode, resolvedVersionName) = resolveVersionFromTag(
    System.getenv("VERSION_NAME") ?: (project.findProperty("versionName") as? String)
)

val releaseKeystorePath = System.getenv("ANDROID_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
val releaseKeystorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val releaseKeyAlias = System.getenv("ANDROID_KEY_ALIAS")?.takeIf { it.isNotBlank() }
val releaseKeyPassword = System.getenv("ANDROID_KEY_PASSWORD")?.takeIf { it.isNotBlank() }

val missingReleaseSigningVars = buildList {
    if (releaseKeystorePath == null) add("ANDROID_KEYSTORE_PATH")
    if (releaseKeystorePassword == null) add("ANDROID_KEYSTORE_PASSWORD")
    if (releaseKeyAlias == null) add("ANDROID_KEY_ALIAS")
    if (releaseKeyPassword == null) add("ANDROID_KEY_PASSWORD")
}
val releaseKeystoreFile = releaseKeystorePath?.let(::file)
val hasReleaseSigning = missingReleaseSigningVars.isEmpty() && releaseKeystoreFile?.isFile == true

android {
    namespace = "com.habitvault.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.habitvault.app"
        minSdk = 26
        targetSdk = 36
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

val releaseTaskPaths = setOf(
    ":app:preReleaseBuild",
    ":app:validateSigningRelease",
    ":app:packageRelease",
    ":app:assembleRelease",
    ":app:bundleRelease",
    ":app:signReleaseBundle"
)

gradle.taskGraph.whenReady {
    val buildsRelease = allTasks.any { task ->
        task.path in releaseTaskPaths || task.name.equals("assembleRelease", ignoreCase = true)
    }
    if (buildsRelease) {
        if (missingReleaseSigningVars.isNotEmpty()) {
            throw GradleException(
                "Release signing is required. Missing environment variable(s): " +
                    missingReleaseSigningVars.joinToString(", ")
            )
        }
        if (releaseKeystoreFile == null || !releaseKeystoreFile.isFile) {
            throw GradleException(
                "Release keystore file not found at path specified by ANDROID_KEYSTORE_PATH."
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
}
