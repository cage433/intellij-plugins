plugins {
    java
    id("org.jetbrains.intellij.platform") version "2.19.0"
}

group = "cage433.intellij"
version = "0.1.1"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        intellijIdeaUltimate("262.10315.125")
        bundledPlugin("com.intellij.java")
        plugin("org.intellij.scala", "2026.2.19")
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

val pluginId = "cage433.alex-mcguire-plugin"
val pluginName = "Alex McGuire Plugin"
val minBuild = "262"

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild = minBuild
            untilBuild = provider { null }
        }
    }
}

// The IDEs (2026.3 on) want an update source for every installed plugin, and find one only on
// Marketplace or in a custom plugin repository. This writes the repository's index, listing the
// zip just built; each IDE has file:///<repo root>/updatePlugins.xml under Manage Plugin
// Repositories. It is generated, not committed, since it holds this machine's absolute path.
val writeUpdatePluginsXml = tasks.register("writeUpdatePluginsXml") {
    val zip = tasks.buildPlugin.flatMap { it.archiveFile }
    val out = rootProject.layout.projectDirectory.file("updatePlugins.xml").asFile
    val entry = mapOf(
        "id" to pluginId, "name" to pluginName, "version" to project.version.toString(), "since" to minBuild,
    )
    inputs.file(zip)
    inputs.properties(entry)
    outputs.file(out)
    doLast {
        val url = "file://" + zip.get().asFile.absolutePath
        out.writeText(
            """
            |<?xml version="1.0" encoding="UTF-8"?>
            |<plugins>
            |  <plugin id="${entry["id"]}" url="$url" version="${entry["version"]}">
            |    <idea-version since-build="${entry["since"]}"/>
            |    <name>${entry["name"]}</name>
            |  </plugin>
            |</plugins>
            |""".trimMargin()
        )
    }
}

tasks.buildPlugin { finalizedBy(writeUpdatePluginsXml) }
