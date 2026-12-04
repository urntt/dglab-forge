import net.fabricmc.loom.task.RunGameTask
import org.apache.commons.lang3.SystemUtils

plugins {
    idea
    java
    id("gg.essential.loom")
    id("dev.architectury.architectury-pack200")
    id("com.gradleup.shadow")
}

val mod_version: String by project
val minecraft_version: String by project
val forge_version: String by project
val mcp_mappings: String by project
val java_version: String by project
val qrcodegen_version: String by project
val oneconfig_version: String by project
val oneconfig_wrapper_version: String by project
val junit_version: String by project
val zxing_version: String by project

// With -PoneConfigRuntime=true, the development client and the client game test run with OneConfig installed.
val oneConfigRuntime = providers.gradleProperty("oneConfigRuntime").map { it.toBoolean() }.getOrElse(false)
val oneConfigTweaker = "cc.polyfrost.oneconfig.loader.stage0.LaunchWrapperTweaker"

val gameTestRunDir = "build/run/clientGameTest"

version = "$mod_version+$minecraft_version"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(java_version))
}

// Forge discovers a development mod's assets next to its classes.
sourceSets.main {
    output.setResourcesDir(sourceSets.main.flatMap { it.java.classesDirectory })
}

// A simulated DG-LAB app, shared by the unit tests and the client game test. It is never shipped.
val testFixtures: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().output + sourceSets.main.get().runtimeClasspath
}

sourceSets.test {
    compileClasspath += testFixtures.output
    runtimeClasspath += testFixtures.output
}

// A development-only mod that runs the client game test; only the runClientGameTest task loads it.
val gametest: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath + testFixtures.output
    runtimeClasspath += sourceSets.main.get().output + sourceSets.main.get().runtimeClasspath + testFixtures.output
}

// Libraries bundled into the mod jar, relocated into the mod's package because all 1.8.9 mods share a class loader.
val shadowImpl: Configuration by configurations.creating {
    configurations.implementation.get().extendsFrom(this)
}

loom {
    runConfigs {
        "client" {
            if (SystemUtils.IS_OS_MAC_OSX) {
                // This argument causes a crash on macOS.
                vmArgs.remove("-XstartOnFirstThread")
            }
            if (oneConfigRuntime) {
                programArgs("--tweakClass", oneConfigTweaker)
            }
        }
        remove(getByName("server"))
        create("clientGameTest") {
            client()
            name("Client Game Test")
            source(gametest)
            runDir(gameTestRunDir)
            // Large enough for the configuration screens at GUI scale 2 in the screenshots.
            programArgs("--width", "1280", "--height", "720")
            if (oneConfigRuntime) {
                programArgs("--tweakClass", oneConfigTweaker)
            }
            isIdeConfigGenerated = false
        }
    }
    forge {
        pack200Provider.set(dev.architectury.pack200.java.Pack200Adapter())
    }
}

repositories {
    mavenCentral()
    maven("https://repo.polyfrost.org/releases") {
        content {
            includeGroup("cc.polyfrost")
        }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraft_version")
    mappings("de.oceanlabs.mcp:mcp_stable:$mcp_mappings")
    forge("net.minecraftforge:forge:$forge_version")

    // Draws the pairing QR code. It is bundled into the mod jar.
    shadowImpl("io.nayuki:qrcodegen:$qrcodegen_version")

    // OneConfig is optional: compile against its API only. Players install it themselves.
    modCompileOnly("cc.polyfrost:oneconfig-1.8.9-forge:$oneconfig_version") {
        isTransitive = false
    }
    if (oneConfigRuntime) {
        // Polyfrost's launch wrapper downloads and loads OneConfig when the game starts.
        runtimeOnly("cc.polyfrost:oneconfig-wrapper-launchwrapper:$oneconfig_wrapper_version")
    }

    testImplementation(platform("org.junit:junit-bom:$junit_version"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // Decodes the pairing QR code in the tests. It is not shipped.
    testImplementation("com.google.zxing:core:$zxing_version")
    "gametestImplementation"("com.google.zxing:core:$zxing_version")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<RunGameTask>().configureEach {
    // On CI, Loom would wrap the game in its own xvfb-run call, which fails to launch Forge 1.8.9. Headless runs
    // use an outer xvfb-run instead, as the README and the build workflow do.
    useXvfb.set(false)
}

// Start every game test run from a fresh installation, so the tests see the real defaults.
val cleanClientGameTestRun by tasks.registering(Delete::class) {
    delete(gameTestRunDir)
}
tasks.withType<RunGameTask>().matching { it.name == "runClientGameTest" }.configureEach {
    dependsOn(cleanClientGameTestRun)
}

tasks.processResources {
    val properties = mapOf("version" to project.version, "minecraft_version" to minecraft_version)
    inputs.properties(properties)
    filesMatching(listOf("mcmod.info", "version.properties")) {
        expand(properties)
    }
}

tasks.jar {
    // Only the remapped jar belongs in build/libs.
    archiveClassifier.set("dev")
    destinationDirectory.set(layout.buildDirectory.dir("intermediates"))
}

tasks.shadowJar {
    archiveClassifier.set("all-dev")
    destinationDirectory.set(layout.buildDirectory.dir("intermediates"))
    configurations.set(listOf(shadowImpl))
    relocate("io.nayuki.qrcodegen", "com.urntt.dglab.shadow.qrcodegen")
    // The library's license is shipped as src/main/resources/LICENSE_qrcodegen instead of its Maven metadata.
    exclude("META-INF/maven/**")
    // The mod's own license, as LICENSE_dglab.
    from("LICENSE") {
        rename { "${it}_${rootProject.name}" }
    }
}

tasks.remapJar {
    archiveClassifier.set("")
    inputFile.set(tasks.shadowJar.flatMap { it.archiveFile })
}
