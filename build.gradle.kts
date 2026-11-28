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

// training.db, uploads/, athletes/ and frontend/ are found relative to the project folder.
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
