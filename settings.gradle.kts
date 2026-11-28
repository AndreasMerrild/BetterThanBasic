plugins {
    // Lets Gradle download a JDK 25 if none is installed (IntelliJ's ~/.jdks is found automatically).
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "ftp-calc"
