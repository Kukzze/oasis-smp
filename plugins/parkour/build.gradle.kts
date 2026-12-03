// Generates long courses and fails the build if any jump is out of range.
val courseCheck = tasks.register<JavaExec>("courseCheck") {
    group = "verification"
    description = "Checks that every generated parkour jump is possible."
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("net.voidsmp.parkour.CourseCheck")
}

tasks.check { dependsOn(courseCheck) }

// CourseCheck is a standalone program, not a JUnit test.
tasks.test { enabled = false }
