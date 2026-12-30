import java.io.ByteArrayOutputStream

plugins { java }

group = "de.tobi"
version = "1.0.0"

repositories {
    maven("https://repo.papermc.io/repository/maven-public/")
    mavenCentral()
}

dependencies {
    // Bewusst Spigot statt Paper: so kann kein Paper-only-Aufruf hineinrutschen.
    compileOnly("org.spigotmc:spigot-api:26.3-R0.1-SNAPSHOT")
    testCompileOnly("org.spigotmc:spigot-api:26.3-R0.1-SNAPSHOT")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(25) } }

tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }

tasks.processResources {
    val v = project.version.toString()
    inputs.property("version", v)
    filesMatching("plugin.yml") { expand("version" to v) }
}

// Unterschreibt die fertige Jar. Ohne den geheimen Schlüssel geht das nicht, und ohne Unterschrift startet das Plugin nicht.
val keyDir = file(System.getProperty("user.home")).resolve(".beaconplus")
val signJar by tasks.registering(Exec::class) {
    dependsOn(tasks.jar)
    val signer = javaToolchains.launcherFor(java.toolchain).get().metadata.installationPath.file("bin/jarsigner")
    commandLine(signer.asFile.path, "-keystore", keyDir.resolve("signing.p12").path, "-storepass:file", keyDir.resolve("password.txt").path,
        tasks.jar.get().archiveFile.get().asFile.path, "beaconplus")
    standardOutput = ByteArrayOutputStream()
    doFirst {
        if (!keyDir.resolve("signing.p12").exists()) throw GradleException("Der Schlüssel zum Signieren fehlt. Bitte die fertige Jar von der Release-Seite benutzen.")
    }
}
tasks.assemble { dependsOn(signJar) }

val selfCheck by tasks.registering(JavaExec::class) {
    dependsOn(signJar)
    args(tasks.jar.get().archiveFile.get().asFile.path, project.version.toString())
    classpath = sourceSets.test.get().output + sourceSets.main.get().output + sourceSets.test.get().compileClasspath
    mainClass = "de.tobi.beaconplus.SelfCheck"
    jvmArgs("-ea")
}
tasks.test { enabled = false } // kein Test-Framework, SelfCheck reicht
tasks.check { dependsOn(selfCheck) }
