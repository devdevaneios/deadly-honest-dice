plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.app.deadlyloudmouthdice.core"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }
    defaultConfig {
        minSdk = 30
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    // api: these types appear in :core's public signatures (HapticDispatcher, DataStoreRollStore, RollViewModel)
    api(platform(libs.compose.bom))
    api(libs.ui)                    // HapticDispatcher: androidx.compose.ui.hapticfeedback.*
    api(libs.datastore.preferences)
    api(libs.lifecycle.viewmodel)
    // implementation: no GMS type appears in a public :core signature (sync/DataLayerSync)
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.wear.remote.interactions)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
