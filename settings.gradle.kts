import org.gradle.api.artifacts.FileCollectionDependency
import java.io.File
import java.net.URI
import java.security.MessageDigest

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

// ---------------------------------------------------------------------------
// Workaround for Android Code Studio's "LogWire" logging feature.
//
// While LogWire is enabled (Preferences > Developer options > Debugging >
// Enable LogWire), the IDE passes its own --init-script to Gradle, which adds
//
//     implementation files('<ide-data>/plugins/logger/logger-runtime.aar')
//
// to every application/library module. AGP 8.13 cannot build its
// VariantDependencies model for a *local file* AAR ("Null extracted folder
// for artifact: ResolvedArtifact(... logger-runtime.aar ... extractedFolder=null)"),
// so sync fails before any of the app's code is compiled.
//
// If the AAR exists, the code below republishes its exact bytes into a tiny
// local repository and declares it by Maven coordinates instead, so LogWire
// can keep working. No source or wiring in :app changes, and when LogWire is
// off the injected dependency is absent so everything here is a no-op.
//
// Note: the installed Android Code Studio release v1.0.0+gh.r05 does not
// actually ship logger-runtime.aar in its APK assets, so the file above is
// never extracted and the generated init script points at a missing file.
// In that case the injected dependency is removed with a warning: a missing
// file AAR is what makes AGP's VariantDependencies model fail, and the app
// cannot carry a runtime the IDE does not provide.
// ---------------------------------------------------------------------------
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven {
            // Contains the IDE's logger runtime, republished by this script.
            // The trailing slash is required: the directory may not exist yet
            // when this URI is built, and without it Gradle resolves artifacts
            // relative to the parent .gradle directory.
            name = "ideLoggerRuntime"
            val repoUri = rootDir.resolve(".gradle/ide-logger-repo").toURI().toString()
            url = URI(if (repoUri.endsWith("/")) repoUri else "$repoUri/")
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "Latency_Remover"

include(":app")

val ideLoggerRepository = rootDir.resolve(".gradle/ide-logger-repo")
val ideLoggerGroup = "com.tom.rv2ide.logwire"
val ideLoggerArtifact = "logger-runtime"

/** SHA-256 of [file], used as the module version so an updated IDE AAR never hits a stale cache. */
fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}

gradle.beforeProject {
    // Registered after the IDE's init script registered its own afterEvaluate,
    // so its injected file dependency is already present when this runs.
    afterEvaluate {
        val project = this
        configurations.configureEach {
            val injected = dependencies
                .filterIsInstance<FileCollectionDependency>()
                .filter { dependency -> dependency.files.any { file -> file.name == "logger-runtime.aar" } }
            if (injected.isNotEmpty()) {
                val aar = injected.first().files.first { file -> file.name == "logger-runtime.aar" }
                injected.forEach { dependency -> dependencies.remove(dependency) }

                if (aar.isFile) {
                    val version = sha256(aar)
                    val artifactDir = ideLoggerRepository.resolve(
                        "${ideLoggerGroup.replace('.', '/')}/$ideLoggerArtifact/$version",
                    )
                    val publishedAar = artifactDir.resolve("$ideLoggerArtifact-$version.aar")
                    if (!publishedAar.isFile) {
                        artifactDir.mkdirs()
                        aar.copyTo(publishedAar, overwrite = true)
                        artifactDir.resolve("$ideLoggerArtifact-$version.pom").writeText(
                            """
                            <?xml version="1.0" encoding="UTF-8"?>
                            <project xmlns="http://maven.apache.org/POM/4.0.0">
                              <modelVersion>4.0.0</modelVersion>
                              <groupId>$ideLoggerGroup</groupId>
                              <artifactId>$ideLoggerArtifact</artifactId>
                              <version>$version</version>
                              <packaging>aar</packaging>
                            </project>
                            """.trimIndent(),
                        )
                    }

                    project.dependencies.add(name, "$ideLoggerGroup:$ideLoggerArtifact:$version")
                    project.logger.lifecycle(
                        "LogWire: replaced local logger-runtime.aar with $ideLoggerGroup:$ideLoggerArtifact:$version",
                    )
                } else {
                    // The installed IDE (v1.0.0+gh.r05) does not ship the AAR as an asset, so the
                    // generated init script points at a file that is never extracted. Removing the
                    // dependency lets sync and the build proceed; the IDE's app-log view has no
                    // sender to connect to.
                    project.logger.warn(
                        "LogWire: the IDE injected ${aar.absolutePath}, but that file does not exist " +
                            "(the IDE did not extract its logger runtime). The injected dependency was " +
                            "removed so the build can proceed.",
                    )
                }
            }
        }
    }
}
