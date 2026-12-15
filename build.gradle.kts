import com.diffplug.spotless.LineEnding
import java.io.File
import java.net.URI
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.internal.os.OperatingSystem

plugins {
    jacoco
    id("com.diffplug.spotless") version "7.2.1"
}

repositories { mavenCentral() }

val eclipseFormatter = file("gradle/eclipse-formatter.xml")
val styluaTomlFile = layout.projectDirectory.file(".stylua.toml")
val styluaRelease = "2.6.0"
val styluaInstallDir = layout.buildDirectory.dir("stylua/$styluaRelease")
val styluaRoots =
    listOf(
        "libUniversalRandomizerJava/src/main/resources",
        "libUniversalRandomizerJava/src/test",
        "appExample/lua_modules",
        "appExample/script_tests",
    )

abstract class InstallStyluaTask : DefaultTask() {
    @get:OutputFile abstract val styluaExe: RegularFileProperty

    @get:Input abstract val styluaVersion: Property<String>

    @TaskAction
    fun install() {
        val exeOut = styluaExe.get().asFile
        if (exeOut.exists()) {
            return
        }
        val version = styluaVersion.get()
        val archive =
            when {
                OperatingSystem.current().isWindows -> "stylua-windows-x86_64.zip"
                OperatingSystem.current().isMacOsX && System.getProperty("os.arch") == "aarch64" ->
                    "stylua-macos-aarch64.zip"
                OperatingSystem.current().isMacOsX -> "stylua-macos-x86_64.zip"
                System.getProperty("os.arch") == "aarch64" -> "stylua-linux-aarch64.zip"
                else -> "stylua-linux-x86_64.zip"
            }
        val url = "https://github.com/JohnnyMorganz/StyLua/releases/download/v$version/$archive"
        val installDir = exeOut.parentFile
        installDir.mkdirs()
        val zip = File(installDir.parentFile, "download-$version.zip")
        URI(url).toURL().openStream().use { input -> zip.outputStream().use { output -> input.copyTo(output) } }
        project.copy {
            from(project.zipTree(zip))
            into(installDir)
        }
        if (!OperatingSystem.current().isWindows) {
            exeOut.setExecutable(true)
        }
    }
}

val styluaExeProvider =
    styluaInstallDir.map { dir ->
        if (OperatingSystem.current().isWindows) {
            dir.file("stylua.exe")
        } else {
            dir.file("stylua")
        }
    }

tasks.register<InstallStyluaTask>("installStylua") {
    group = "build setup"
    description = "Downloads StyLua $styluaRelease into build/stylua (not committed)"
    notCompatibleWithConfigurationCache("installStylua uses Project.copy at execution time")
    styluaExe.set(styluaExeProvider)
    styluaVersion.set(styluaRelease)
}

tasks.register<RunStyluaTask>("styluaApply") {
    group = "formatting"
    description = "Formats Lua with StyLua"
    dependsOn("installStylua")
    projectRoot.set(layout.projectDirectory)
    styluaExe.set(styluaExeProvider)
    styluaToml.set(styluaTomlFile)
    runCheck.set(false)
    luaPathRoots.set(styluaRoots)
}

tasks.register<RunStyluaTask>("styluaCheck") {
    group = "verification"
    description = "Fails if Lua is not StyLua-formatted"
    dependsOn("installStylua")
    projectRoot.set(layout.projectDirectory)
    styluaExe.set(styluaExeProvider)
    styluaToml.set(styluaTomlFile)
    runCheck.set(true)
    luaPathRoots.set(styluaRoots)
}

spotless {
    lineEndings = LineEnding.UNIX
    val ratchetFromProp = (findProperty("ratchetFrom") as String?)?.trim()
    if (!ratchetFromProp.isNullOrEmpty()) {
        ratchetFrom(ratchetFromProp)
    }
    java {
        target("libUniversalRandomizerJava/src/**/*.java", "appExample/src/**/*.java")
        targetExclude("**/build/**", "**/bin/**")
        toggleOffOn()
        importOrder("java", "javax", "", "\\#")
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
        eclipse("4.35").configFile(eclipseFormatter)
    }
    kotlinGradle {
        target("**/*.gradle.kts")
        targetExclude("**/build/**", "**/bin/**")
        trimTrailingWhitespace()
        endWithNewline()
        ktfmt().kotlinlangStyle().configure {
            it.setMaxWidth(120)
            it.setBlockIndent(4)
            it.setContinuationIndent(4)
        }
    }
}

tasks.register("format") {
    group = "formatting"
    description = "Applies Java, Kotlin Gradle scripts (Spotless) and Lua (StyLua)"
    dependsOn("spotlessApply", "styluaApply")
}

tasks.register("formatCheck") {
    group = "verification"
    description = "Fails if Java, Kotlin Gradle scripts, or Lua are not formatted"
    dependsOn("spotlessCheck", "styluaCheck")
}

tasks.register("test") {
    group = "verification"
    description = "Runs the test suite"
    dependsOn(":libUniversalRandomizerJava:test")
}

tasks.register("verifyExampleApp") {
    group = "verification"
    description = "Runs the example application end-to-end"

    val appProject = project.findProject(":appExample")
    if (appProject != null) {
        dependsOn(":appExample:verifyExampleApp")
    } else {
        doFirst { throw GradleException("Unexpected error. AppExample should have been automatically included") }
    }
}

tasks.register("exampleAppTestScripts") {
    group = "verification"
    description = "Runs the example app Lua script tests (--script-tests)"

    val appProject = project.findProject(":appExample")
    if (appProject != null) {
        dependsOn(":appExample:runExampleScriptTests")
    } else {
        doFirst { throw GradleException("Unexpected error. AppExample should have been automatically included") }
    }
}

tasks.register("ci") {
    group = "verification"
    description = "CI entry point. Runs multiple checks in one Gradle invocation"
    dependsOn("formatCheck", "test", "verifyExampleApp", "exampleAppTestScripts")
}

tasks.register("coverage") {
    group = "verification"
    description = "Runs tests and generates coverage report for the library"
    dependsOn(":libUniversalRandomizerJava:coverage")
}

tasks.register("runExample") {
    group = "application"
    description = "Runs the example application"

    val appProject = project.findProject(":appExample")
    if (appProject != null) {
        dependsOn(":appExample:run")
    } else {
        doFirst { throw GradleException("Unexpected error. AppExample should have been automatically included") }
    }
}

tasks.register("runExampleScriptTests") {
    group = "verification"
    description = "Runs the example app Lua script tests"

    val appProject = project.findProject(":appExample")
    if (appProject != null) {
        dependsOn(":appExample:runExampleScriptTests")
    } else {
        doFirst { throw GradleException("Unexpected error. AppExample should have been automatically included") }
    }
}

tasks.register<JacocoReport>("coverageCombined") {
    group = "verification"
    description = "Runs tests and app example and generates a combined coverage report"

    val libProject = project(":libUniversalRandomizerJava")
    val appProject = project.findProject(":appExample")

    if (appProject == null) {
        doFirst { throw GradleException("Unexpected error. AppExample should have been automatically included") }
    }

    val taskDependencies = mutableListOf<String>(":libUniversalRandomizerJava:test")
    if (appProject != null) {
        taskDependencies.add(":appExample:runWithCoverage")
    }
    dependsOn(taskDependencies)

    val executionDataFiles =
        mutableListOf<File>(file("${libProject.layout.buildDirectory.get().asFile}/jacoco/test.exec"))

    if (appProject != null) {
        executionDataFiles.add(file("${appProject.layout.buildDirectory.get().asFile}/jacoco/run.exec"))
    }

    executionData(executionDataFiles)

    sourceDirectories.setFrom(libProject.files("src/main/java"))
    classDirectories.setFrom(
        files("${libProject.layout.buildDirectory.get().asFile}/classes/java/main").map {
            fileTree(it) { exclude("**/support/**", "**/logger/**") }
        }
    )

    reports {
        xml.required = false
        html.required = true
        html.outputLocation.set(file("${rootProject.projectDir}/coverage/combined"))
        csv.required = false
    }
}

tasks.register("coverageExample") {
    group = "verification"
    description = "Runs the example app with coverage and generates coverage report"

    val appProject = project.findProject(":appExample")
    if (appProject != null) {
        dependsOn(":appExample:coverage")
    } else {
        doFirst { throw GradleException("Unexpected error. AppExample should have been automatically included") }
    }
}

tasks.register<Exec>("coreTests") {
    group = "verification"
    description = "Runs UniversalRandomizerCore Lua tests via busted"
    workingDir = file("UniversalRandomizerCore")
    if (System.getProperty("os.name").lowercase().contains("windows")) {
        commandLine("cmd", "/c", "run.bat", "-t")
    } else {
        commandLine("./run.sh", "-t")
    }
    logging.captureStandardOutput(org.gradle.api.logging.LogLevel.LIFECYCLE)
    logging.captureStandardError(org.gradle.api.logging.LogLevel.LIFECYCLE)
}
