rootProject.name = "oasis-smp"

val plugins = listOf(
    "arsenalshop", "backpack", "blastguard", "jobs", "oasiscore",
    "parkour", "playerfinder", "serverpacks", "vehicles", "webbridge",
)
for (name in plugins) {
    include(name)
    project(":$name").projectDir = file("plugins/$name")
}

