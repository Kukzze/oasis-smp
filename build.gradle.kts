val paperVersion = "26.3.build.264-stable"

/** Reads the top-level `name` and `version` from a plugin.yml so jars are named after the plugin. */
fun pluginYml(dir: File, key: String): String? =
    dir.resolve("src/main/resources/plugin.yml").takeIf { it.isFile }
        ?.readLines()
        ?.firstOrNull { it.startsWith("$key:") }
        ?.substringAfter(':')?.trim()?.trim('\'', '"')

subprojects {
    apply(plugin = "java")

    group = "net.voidsmp"
    version = pluginYml(projectDir, "version") ?: "1.0.0"

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://jitpack.io") {
            content { includeGroup("com.github.MilkBowl"); includeGroup("com.github.GriefPrevention") }
        }
    }

    dependencies {
        "compileOnly"("io.papermc.paper:paper-api:$paperVersion")
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(25)
        options.compilerArgs.addAll(listOf("-Xlint:all,-classfile,-processing", "-proc:none"))
    }

    tasks.named<Jar>("jar") {
        archiveBaseName.set(pluginYml(projectDir, "name") ?: project.name)
    }
}

/** Copies every plugin jar into build/release. */
tasks.register<Copy>("release") {
    group = "build"
    description = "Builds all published plugins and collects the jars in build/release."
    val published = subprojects.filterNot { it.name.startsWith("legacy-") }
    dependsOn(published.map { it.tasks.named("assemble") })
    from(published.map { it.layout.buildDirectory.dir("libs") })
    into(layout.buildDirectory.dir("release"))
}
