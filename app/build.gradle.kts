import java.util.Base64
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
        versionName = System.getenv("NFL_VERSION_NAME") ?: "0.12.0"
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

val blitzDir = layout.buildDirectory.dir("generated/blitzAssets")
val decodeBlitz by tasks.registering {
    val source = layout.projectDirectory.dir("blitz")
    inputs.dir(source)
    outputs.dir(blitzDir)
    doLast {
        val folder = blitzDir.get().dir("blitz").asFile
        folder.mkdirs()
        source.asFile.listFiles()!!.filter { it.extension == "b64" && it.nameWithoutExtension !in setOf("stadium","helmet","banner","bungee","nightfield") }.forEach { src ->
            val ext = when (src.nameWithoutExtension) {
                "barlow", "bungee", "graduate" -> "ttf"
                else -> "webp"
            }
            folder.resolve(src.nameWithoutExtension + "." + ext).writeBytes(
                Base64.getDecoder().decode(src.readText().trim())
            )
        }
    }
}
// Only a derived, dated private ballot packet may accompany a build.
val mobileDir = layout.buildDirectory.dir("generated/privateBallots")
val packVotes by tasks.registering {
    val packets = rootProject.fileTree("seven/ballots/mobile") { include("*.json") }
    inputs.files(packets)
    outputs.dir(mobileDir)
    doLast {
        val dir = mobileDir.get().asFile
        dir.mkdirs()
        val out = dir.resolve("splot_mobile.json")
        val latest = packets.files.maxByOrNull { it.name }
        if (latest == null) out.delete() else latest.copyTo(out, overwrite = true)
    }
}
android.sourceSets.getByName("main").assets.srcDir(mobileDir)
tasks.named("preBuild").configure { dependsOn(packVotes) }
android.sourceSets.getByName("main").assets.srcDir(blitzDir)
tasks.named("preBuild").configure { dependsOn(decodeBlitz) }

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
