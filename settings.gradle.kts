pluginManagement {
    // Plugin versions live in gradle.properties.
    val loom_version: String by settings
    val pack200_version: String by settings
    val foojay_resolver_version: String by settings
    val shadow_version: String by settings

    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.architectury.dev/")
        maven("https://maven.fabricmc.net")
        maven("https://maven.minecraftforge.net/")
        maven("https://repo.essential.gg/repository/maven-releases/")
    }
    plugins {
        id("gg.essential.loom") version loom_version
        id("dev.architectury.architectury-pack200") version pack200_version
        id("org.gradle.toolchains.foojay-resolver-convention") version foojay_resolver_version
        id("com.gradleup.shadow") version shadow_version
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention")
}

rootProject.name = "dglab"
