plugins {
    java
}

group = "me.ichiban"
version = "1.0.0"
description = "Server-wide community goals with a bossbar, milestones and rewards for everyone who helps."

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/")
}

dependencies {
    // built with the oldest version it supports so nothing newer gets in by accident, runs on 1.21.1 to 26.x
    compileOnly("io.papermc.paper:paper-api:1.21.1-R0.1-SNAPSHOT")
    compileOnly("me.clip:placeholderapi:2.12.3")
    // the null annotations for the api (me.ichiban.servergoals.api)
    compileOnly("org.jspecify:jspecify:1.0.1")
    testCompileOnly("org.jspecify:jspecify:1.0.1")

    testImplementation("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    testImplementation("org.mockbukkit.mockbukkit:mockbukkit-v1.21:4.116.3")
    testImplementation(platform("org.junit:junit-bom:6.0.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.encoding = "UTF-8"
    // warnings fail the build, so fix them and dont just hide them
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing", "-Werror"))
}

tasks.processResources {
    val props = mapOf("version" to project.version, "description" to project.description)
    inputs.properties(props)
    filesMatching("plugin.yml") { expand(props) }
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("passed", "skipped", "failed") }
}

// javadoc is only for the api, and the build fails if its broken
tasks.javadoc {
    include("me/ichiban/servergoals/api/**")
    (options as StandardJavadocDocletOptions).apply {
        addBooleanOption("Xdoclint:all,-missing", true)
        addBooleanOption("Werror", true)
        links("https://jd.papermc.io/paper/1.21.1/")
    }
}

tasks.build { dependsOn(tasks.javadoc) }

tasks.jar {
    archiveFileName = "ServerGoals-${project.version}.jar"
}
