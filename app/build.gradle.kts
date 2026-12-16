plugins {
    id("com.android.application")
}

android {
    namespace = "pl.nflforecastlab"
    compileSdk = 35

    defaultConfig {
        applicationId = "pl.nflforecastlab"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("NFL_VERSION_CODE") ?: "2").toInt()
        versionName = System.getenv("NFL_VERSION_NAME") ?: "0.2.0"
    }

    val keystorePath = System.getenv("NFL_RELEASE_KEYSTORE")
    if (!keystorePath.isNullOrBlank()) {
        val privateRelease = signingConfigs.create("privateRelease") {
            storeFile = file(keystorePath)
            storePassword = System.getenv("NFL_STORE_PASSWORD") ?: error("Missing NFL_STORE_PASSWORD")
            keyAlias = System.getenv("NFL_KEY_ALIAS") ?: error("Missing NFL_KEY_ALIAS")
            keyPassword = System.getenv("NFL_KEY_PASSWORD") ?: error("Missing NFL_KEY_PASSWORD")
        }
        buildTypes.getByName("release").signingConfig = privateRelease
    }
}

