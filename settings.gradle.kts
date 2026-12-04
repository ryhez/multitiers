pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")
        maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.10.1"
    // Applies fabric-loom-remap on obfuscated versions and plain fabric-loom on 26.1+.
    id("dev.kikugie.loom-back-compat") version "0.4.3"
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

stonecutter {
    create(rootProject) {
        versions("1.21", "1.21.2", "1.21.4", "1.21.6", "1.21.9", "26.1", "26.2", "26.3")
        // One node per range of Minecraft versions whose compiled classes are identical; each builds
        // against the lowest version of its range. src/ holds the code for this node.
        vcsVersion = "1.21.9"
    }
}

rootProject.name = "multitiers"
