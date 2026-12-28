import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// What the app does with the control node, without Android: it is tested on any JVM.
plugins {
    alias(libs.plugins.kotlin.jvm)
    // the made-up control node and lock, for the app's tests too (src/testFixtures)
    `java-test-fixtures`
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

// the classes side by side, each process with its own: a wait in one does not hold up the others
tasks.test {
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
}

dependencies {
    implementation(libs.kage)
    // the one kage brings: Argon2 for the password
    implementation(libs.bouncycastle.prov)
    implementation(libs.serialization.json)
    // HTTPS with a name lookup of our own: the phone's does not always answer (Lookup.kt)
    api(libs.okhttp) // Lookup is an okhttp3.Dns
    // SSH to a machine that waits at boot (DiskUnlock.kt): Ed25519 and X25519 by the BouncyCastle above
    implementation(libs.jsch)

    testFixturesImplementation(libs.kage)
    testFixturesImplementation(libs.serialization.json)
    testFixturesImplementation(libs.bouncycastle.prov)
    testFixturesImplementation(libs.bouncycastle.pkix)

    testImplementation(libs.junit)
    testImplementation(libs.bouncycastle.pkix)
    // a boot system's SSH server, for DiskUnlockTest
    testImplementation(libs.sshd.core)
    testImplementation(libs.eddsa)
}
