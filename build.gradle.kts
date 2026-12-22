plugins {
    // Picks fabric-loom-remap for obfuscated versions and fabric-loom for unobfuscated 26.1+.
    id("dev.kikugie.loom-back-compat")
}

version = "${sc.properties["mod.version"]}+${sc.properties["mod.mc_range"]}"
base.archivesName = sc.properties["mod.id"]

val requiredJava: JavaVersion = if (sc.current.parsed >= "26.1") JavaVersion.VERSION_25 else JavaVersion.VERSION_21

repositories {
    maven("https://maven.terraformersmc.com/releases/")
    // OneConfig mod-toggles API (compile only; OneClient/OneConfig provides it at runtime).
    maven("https://repo.polyfrost.org/releases")
}

loom {
    splitEnvironmentSourceSets()
    mods {
        create("multitiers") {
            sourceSet(sourceSets["main"])
            sourceSet(sourceSets["client"])
        }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${sc.current.version}")
    // Mojang names everywhere: 26.1+ ship them, older versions get them as mappings.
    loomx.applyMojangMappings()
    modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")
    // Only the Fabric API modules the mod uses; remapping the whole API for every version is slow.
    val keyModule = if (sc.current.parsed >= "26.1") "fabric-key-mapping-api-v1" else "fabric-key-binding-api-v1"
    for (module in listOf("fabric-api-base", keyModule, "fabric-lifecycle-events-v1", "fabric-command-api-v2", "fabric-networking-api-v1"))
        modImplementation(fabricApi.module(module, sc.properties["deps.fabric_api"]))
    // Full Fabric API for runClient only (fabric.mod.json depends on "fabric-api"); not shipped in the jar.
    modLocalRuntime("net.fabricmc.fabric-api:fabric-api:${sc.properties["deps.fabric_api"]}")
    modCompileOnly("com.terraformersmc:modmenu:${sc.properties["deps.modmenu"]}") { isTransitive = false }
    compileOnly("org.polyfrost.oneconfig:mod-toggles:1.0.0")
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    withSourcesJar()
    targetCompatibility = requiredJava
    sourceCompatibility = requiredJava
    toolchain {
        vendor = JvmVendorSpec.ADOPTIUM
        languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion)
    }
}

tasks {
    test { useJUnitPlatform() }

    // main holds fabric.mod.json, client holds the mixin config: expand both.
    withType<ProcessResources>().configureEach {
        val props = mapOf(
            "version" to sc.properties["mod.version"],
            "minecraft" to sc.properties["mod.mc_compat"],
            "java" to requiredJava.majorVersion,
        )
        inputs.properties(props)
        filesMatching(listOf("fabric.mod.json", "*.mixins.json")) { expand(props) }
        if (sc.current.parsed >= "26.3") {
            // The game compiles shaders to SPIR-V: numbered inputs and outputs, another name of the vertex
            // index, and the texture matrix second in DynamicTransforms.
            val counters = mutableMapOf<String, Int>()
            filesMatching(listOf("**/*.vsh", "**/*.fsh")) {
                val file = path
                filter { line: String ->
                    val direction = Regex("^(?:flat )?(in|out) ").find(line)?.groupValues?.get(1)
                    when {
                        line.startsWith("#version") -> "$line\n#extension GL_ARB_separate_shader_objects : require"
                        direction != null -> "layout(location = ${counters.merge("$file $direction", 1, Int::plus)!! - 1}) $line"
                        line.trim() == "mat4 ModelViewMat;" -> "$line\n    mat4 TextureMat;"
                        line.trim() == "mat4 TextureMat;" -> ""
                        else -> line.replace("gl_VertexID", "gl_VertexIndex")
                    }
                }
            }
        }
    }

    withType<Jar> {
        from(rootProject.file("LICENSE")) { rename { "${it}_multitiers" } }
    }

    // Each version's finished jar goes to the shared ports folder.
    val collectPort = register<Copy>("collectPort") {
        from(loomx.modJar.flatMap { it.archiveFile })
        into(rootProject.file("../../ports"))
    }
    named("build") { finalizedBy(collectPort) }
}
