import org.gradle.jvm.tasks.Jar
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

repositories {
    mavenCentral()
    mavenLocal()
    google()
    maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation("com.kairu:kairu-native-clone:0.0.1-SNAPSHOT")
}

val kairuVersion = providers.gradleProperty("kairuVersion").orElse("0.1.0").get()
val kairuEnv = providers.gradleProperty("kairuEnv").orElse("stable").get()

compose.desktop {
    application {
        mainClass = "MainKt"
        jvmArgs("-Dkairu.env=$kairuEnv")

        nativeDistributions {
            providers.gradleProperty("packageFormats").orNull?.let { raw ->
                val formats = raw.split(",").map { part ->
                    when (val f = part.trim().lowercase()) {
                        "exe" -> TargetFormat.Exe
                        "msi" -> TargetFormat.Msi
                        "deb" -> TargetFormat.Deb
                        "rpm" -> TargetFormat.Rpm
                        "dmg" -> TargetFormat.Dmg
                        else -> throw IllegalArgumentException("Unsupported target format: $f")
                    }
                }
                targetFormats(*formats.toTypedArray())
            }

            modules("java.sql", "java.naming", "jdk.charsets", "jdk.localedata")

            packageName = "PO4"
            packageVersion = kairuVersion
            vendor = "vinipet"
            description = "PO4 - Focus timer and study quota tracker"
            copyright = "Copyright (C) 2027 vinipet"

            windows {
                iconFile.set(project.file("src/main/resources/icon.ico"))
                menuGroup = "PO4"
                menu = true
                shortcut = true
                dirChooser = false
                perUserInstall = true
                upgradeUuid = "6d9c4e2a-8f13-4b7d-9e5a-3c1f7a2b8d4e"
                console = false
            }

            linux {
                iconFile.set(project.file("src/main/resources/icon.png"))
                packageName = "po4"
                shortcut = true
                menuGroup = "Education"
                appCategory = "Utility"
            }
        }
    }
}

kotlin {
    jvmToolchain(21)
}

afterEvaluate {
    tasks.named<Jar>("packageUberJarForCurrentOS") {
        archiveFileName.set("kairu-desktop-linux-x64-1.0.0.jar")
    }
}
