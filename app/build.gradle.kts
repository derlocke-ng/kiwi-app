import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import java.time.Duration

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.derlocke_ng.kiwi"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.derlocke_ng.kiwi"
        minSdk = 26
        targetSdk = 37
        // 0.1.<build>: the build is the number of commits, handed in by container/gradlew and
        // the release workflow, so every build of main is newer than the one before. Without it
        // (a plain ./gradlew, F-Droid) git counts them; where there is no git, the app is build 1.
        val build = System.getenv("KIWI_BUILD")?.toIntOrNull()
            ?: runCatching {
                providers.exec {
                    workingDir = rootDir
                    commandLine("git", "rev-list", "--count", "HEAD")
                    isIgnoreExitValue = true
                }.standardOutput.asText.get().trim().toIntOrNull()
            }.getOrNull()?.plus(providers.gradleProperty("kiwi.build.base").get().toInt())
            ?: 1
        versionCode = build
        buildConfigField("String", "KIWI_ORG", "\"${providers.gradleProperty("kiwi.org").get()}\"")
        versionName = "${providers.gradleProperty("kiwi.version").get()}.$build"
    }

    // The release key is not in the repository: the release workflow hands it in. Without it
    // a release build stays unsigned.
    val keystore = System.getenv("KIWI_KEYSTORE_FILE")
    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("KIWI_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KIWI_KEY_ALIAS")
                keyPassword = System.getenv("KIWI_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Pictures of the screens, drawn on the JVM: `container/gradlew :app:testDebugUnitTest -Ppictures`
    // writes them to app/build/pictures. Without -Ppictures those tests are skipped.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("kiwi.pictures", providers.gradleProperty("pictures").isPresent.toString())
                // -Pdark: every picture in dark mode, as they are shown on a pull request
                it.systemProperty("kiwi.dark", providers.gradleProperty("dark").isPresent.toString())
                it.systemProperty("roborazzi.test.record", "true")
                val shipped = layout.buildDirectory.file("licences/shipped.txt")
                it.dependsOn("shippedLibraries")
                it.inputs.file(shipped)
                it.systemProperty("kiwi.shipped", shipped.get().asFile.path)
                // a picture whose animation never ends must not keep a JVM busy for hours
                it.timeout.set(Duration.ofMinutes(25))
                it.maxHeapSize = "2g"
            }
        }
    }

    // WireGuard's command-line tools (wg, wg-quick: for a rooted phone's own WireGuard, the latter GPL 2 only): Kiwi runs
    // wireguard-go inside itself and never starts them
    packaging {
        jniLibs.excludes += listOf("**/libwg.so", "**/libwg-quick.so")
    }

    // Nothing from Google in the APK: F-Droid rejects the dependency metadata block.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

/** The libraries a release ships (group:artifact), for LicencesTest: each has its licence in About Kiwi. */
abstract class ShippedLibraries : DefaultTask() {
    @get:Input
    abstract val libraries: SetProperty<String>

    @get:OutputFile
    abstract val into: RegularFileProperty

    @TaskAction
    fun write() = into.get().asFile.writeText(libraries.get().sorted().joinToString("\n"))
}

val shippedLibraries = tasks.register<ShippedLibraries>("shippedLibraries") { into = layout.buildDirectory.file("licences/shipped.txt") }

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val classpath = variant.runtimeConfiguration
        shippedLibraries.configure {
            libraries = provider {
                classpath.incoming.resolutionResult.allComponents.mapNotNull { it.id as? ModuleComponentIdentifier }
                    // a list of versions ships nothing
                    .filterNot { it.module.endsWith("-bom") }.map { "${it.group}:${it.module}" }.toSet()
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.core)
    // a place of the control page stays the JSON it came as: Kiwi draws what it knows of it
    implementation(libs.serialization.json)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.biometric)
    // biometric alone brings fragment 1.2.5, which crashes when a permission is asked for
    // through the activity result API ("Can only use lower 16 bits for requestCode")
    implementation(libs.androidx.fragment)
    // to send the pages inside the app through the app's own lookup of names
    implementation(libs.androidx.webkit)
    // the phone's VPN: WireGuard itself (wireguard-go), as the WireGuard app has it (Apache 2.0)
    implementation(libs.wireguard.tunnel)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // the camera and a QR reader, for the invite: both free software, neither needs Play services
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.zxing.core)
    implementation(libs.coroutines.android)
    implementation(project(":core"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    debugImplementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    // the made-up control node and lock of core's own tests
    testImplementation(testFixtures(project(":core")))
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    // the empty activity the pictures are drawn in (the debug build only)
    debugImplementation(libs.compose.ui.test.manifest)
}
