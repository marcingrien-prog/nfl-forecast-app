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
        versionName = System.getenv("NFL_VERSION_NAME") ?: "0.2.2"
    }

    val keystorePath = System.getenv("NFL_RELEASE_KEYSTORE")
    if (!keystorePath.isNullOrBlank()) {
        val privateRelease = signingConfigs.create("privateRelease") {
            storeFile = file(keystorePath)
            val password = System.getenv("NFL_SIGNING_PASSWORD") ?: error("Missing NFL_SIGNING_PASSWORD")
            storePassword = password
            keyAlias = "nflforecast"
            keyPassword = password
        }
        buildTypes.getByName("release").signingConfig = privateRelease
    }
}

