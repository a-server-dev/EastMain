
plugins {
    kotlin("jvm") version "2.4.21"
    id("com.gradleup.shadow") version "8.3.0"
    id("xyz.jpenilla.run-paper") version "2.3.1"
}

group = "com.eastcompany.eastsub"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()

    maven("https://repo.papermc.io/repository/maven-public/") {
        name = "papermc-repo"
    }

    exclusiveContent {
        forRepository {
            maven("https://api.modrinth.com/maven") {
                name = "Modrinth"
            }
        }
        filter {
            includeGroup("maven.modrinth")
        }
    }

    maven("https://repo.mikeprimm.com/")
    maven("https://maven.playpro.com/")
}

dependencies {
    // Paper API
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")

    // Bolt API
    compileOnly("maven.modrinth:YqbUofZE:7oQaDaEF")

    // Kotlin Runtime
    implementation("org.jetbrains.kotlin:kotlin-stdlib")

    // Dynmap API
    compileOnly("us.dynmap:DynmapCoreAPI:3.7-beta-6")

    // CoreProtect API
    compileOnly("net.coreprotect:coreprotect:23.2")
}

val targetJavaVersion = 21

kotlin {
    jvmToolchain(targetJavaVersion)
}

java {
    toolchain {
        languageVersion.set(
            JavaLanguageVersion.of(targetJavaVersion)
        )
    }
}

tasks {
    // 開発用 Paper サーバー
    runServer {
        minecraftVersion("1.21.11")
    }

    // Kotlin Runtime を含む JAR を生成
    shadowJar {
        archiveClassifier.set("")
        // 他プラグインの Kotlin とぶつからないように移す
        relocate("kotlin", "com.eastcompany.eastsub.eastMain.lib.kotlin")
    }

    // 通常の JAR は生成しない
    jar {
        enabled = false
    }

    // build 時に Shadow JAR を生成
    build {
        dependsOn(shadowJar)
    }

    // plugin.yml 内の ${version} を置換
    processResources {
        val props = mapOf(
            "version" to project.version
        )

        inputs.properties(props)
        filteringCharset = "UTF-8"

        filesMatching("plugin.yml") {
            expand(props)
        }
    }

    // ビルド後にサーバーの plugins フォルダへコピー
    // コピー先は ~/.gradle/gradle.properties の serverPluginsDir で指定する（未設定ならコピーしない）
    register<Copy>("copyJar") {
        dependsOn(shadowJar)

        val pluginsDir = providers.gradleProperty("serverPluginsDir")
        onlyIf { pluginsDir.isPresent }
        from(shadowJar.get().archiveFile)
        into(pluginsDir.orElse(layout.buildDirectory.dir("copyJar-unused").map { it.asFile.path }))
    }

    // build 完了後にコピーを実行
    build {
        finalizedBy("copyJar")
    }
}
