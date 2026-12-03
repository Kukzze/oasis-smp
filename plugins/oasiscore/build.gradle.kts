dependencies {
    compileOnly("com.github.MilkBowl:VaultAPI:1.7.1") { isTransitive = false }
    compileOnly("com.github.GriefPrevention:GriefPrevention:16.18.8") { isTransitive = false }
}

// OasisVoid is a tiny companion plugin that only provides the void world generator.
val voidJar = tasks.register<Jar>("voidJar") {
    archiveBaseName.set("OasisVoid")
    archiveVersion.set("1.0.0")
    from(sourceSets.main.get().output) {
        include("net/voidsmp/oasis/OasisVoidPlugin.class", "net/voidsmp/oasis/VoidChunkGenerator*.class")
    }
    from("void-plugin") { include("plugin.yml") }
}

tasks.assemble { dependsOn(voidJar) }
