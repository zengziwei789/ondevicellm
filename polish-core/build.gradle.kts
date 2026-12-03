plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    // Android consumes the JVM target. Pure Kotlin only in commonMain: no java.*, no android.*.
    jvm()

    // iOS later: uncomment, then call the same Polisher from Swift with a LiteRT-LM Swift backend.
    // iosArm64(); iosSimulatorArm64()

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
