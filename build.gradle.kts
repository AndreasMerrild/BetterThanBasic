plugins {
    application
}

group = "com.andreasmerrild"
version = "1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("com.garmin:fit:21.218.0")
    implementation("org.xerial:sqlite-jdbc:3.49.1.0")

    testImplementation(platform("org.junit:junit-bom:5.14.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// The project keeps its sources in src/ and its tests in Test/ instead of Gradle's src/main/java layout.
sourceSets {
    main {
        java.setSrcDirs(listOf("src"))
        resources.setSrcDirs(emptyList<String>())
    }
    test {
        java.setSrcDirs(listOf("Test"))
        resources.setSrcDirs(emptyList<String>())
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

val nativeAccess = "--enable-native-access=ALL-UNNAMED" // SQLite's native library

application {
    mainClass = "Server.WebServer"
    applicationDefaultJvmArgs = listOf(nativeAccess)
}

// athletes/, athletes.txt and frontend/ are found relative to the project folder.
tasks.named<JavaExec>("run") {
    description = "Starts the web server (frontend + API). Use --args=\"9000\" for another port."
    workingDir = projectDir
    standardInput = System.`in`
}

tasks.register<JavaExec>("runConsole") {
    group = "application"
    description = "Starts the console app (Main)."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "Main"
    jvmArgs(nativeAccess)
    workingDir = projectDir
    standardInput = System.`in`
    javaLauncher = javaToolchains.launcherFor(java.toolchain)
}

tasks.test {
    useJUnitPlatform()
    workingDir = projectDir // tests read FIT files from Test/Test/
    jvmArgs(nativeAccess)
}

// ---- BetterThanBasic.exe (Windows): the app with its own Java, so nothing needs installing ----

val windowsAppName = "BetterThanBasic"
val windowsAppFolder = layout.buildDirectory.dir("windows")

// Everything packed next to the .exe: the jars, the frontend and the window's icon.
val windowsAppFiles = tasks.register<Sync>("windowsAppFiles") {
    from(tasks.jar)
    from(configurations.runtimeClasspath)
    from("frontend") { into("frontend") }
    from("packaging/windows/icon.png")
    into(layout.buildDirectory.dir("windows-files"))
}

val windowsApp = tasks.register<Exec>("windowsApp") {
    group = "distribution"
    description = "Builds build/windows/$windowsAppName/$windowsAppName.exe (on Windows only)."
    val jdk = javaToolchains.launcherFor(java.toolchain).map { it.metadata.installationPath }
    val icon = layout.projectDirectory.file("packaging/windows/icon.ico")
    val appVersion = version.toString().removeSuffix("-SNAPSHOT")
    val output = windowsAppFolder.get().asFile
    inputs.files(windowsAppFiles)
    inputs.file(icon)
    inputs.property("appVersion", appVersion)
    outputs.dir(output)
    doFirst {
        // jpackage does not replace an existing app. This fails while the .exe is still running.
        val old = output.resolve(windowsAppName)
        if (old.exists() && !old.deleteRecursively()) {
            throw GradleException("Could not replace $old. Quit $windowsAppName first.")
        }
    }
    commandLine(
        jdk.get().file("bin/jpackage").asFile.path,
        "--type", "app-image",
        "--name", windowsAppName,
        "--app-version", appVersion,
        "--description", windowsAppName, // the name Windows shows, e.g. in the Task Manager
        "--icon", icon.asFile.path,
        "--input", layout.buildDirectory.dir("windows-files").get().asFile.path,
        "--main-jar", tasks.jar.get().archiveFileName.get(),
        "--main-class", "WindowsApp.DesktopApp",
        "--add-modules", "java.base,java.desktop,java.net.http,java.sql,jdk.httpserver",
        "--java-options", nativeAccess,
        // jpackage's own $APPDIR: the folder with the packed files, wherever the app is put.
        "--java-options", "-Dbtb.frontend=\$APPDIR/frontend",
        "--java-options", "-Dbtb.icon=\$APPDIR/icon.png",
        "--dest", output.path,
    )
}

tasks.register<Zip>("windowsZip") {
    group = "distribution"
    description = "Packs the Windows app as build/distributions/$windowsAppName-windows.zip, to give to others."
    from(windowsApp)
    archiveFileName = "$windowsAppName-windows.zip"
    destinationDirectory = layout.buildDirectory.dir("distributions")
}
