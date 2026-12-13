rootProject.name = "kesh"

pluginManagement {
    repositories {
        // First, and filtered: an error from any repository in front of it (Central answers GitHub
        // runners 429) fails the plugin lookup as "was not found", with no status code, though the
        // plugin is right here. See sborka's docs/migration.md.
        // Written out by hand because `pluginManagement` is evaluated before sborka's settings plugin,
        // which is itself fetched through it. Filtered so that an unreachable portfolio repository
        // fails only the artefacts it serves, not every dependency. Goes away when sborka and kore
        // reach Maven Central.
        maven("https://reposilite.kotlin.website/snapshots") {
            name = "wip-snapshots"
            content { includeGroupByRegex("io\\.github\\.youndie.*") }
        }
        gradlePluginPortal()
        mavenCentral()

    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"

    // Repositories, the `.editorconfig` check, and the shared `wip` catalog. The catalog carries the
    // compiler (Kotlin 2.4.20) and ktor (3.6.0): kesh reads both from there and pins neither itself
    // (research D-6, D-7). The catalog's version is this plugin's own.
    id("io.github.youndie.sborka.settings") version "0.5.0.142"
}

// The RESP2 codec: common Kotlin, no I/O.
include(":resp")

// The keyspace and the commands on it: kesh's own hash table, expiry, strings (B-05 onwards).
include(":store")
include(":snapshot")

// The binary: listener, connections, the store thread, kore's shutdown plan.
include(":server")

// Measurement: the reference dataset generator (B-03), and later the heap probe and load profiles.
include(":bench")

// The oracle: the same command scripts against kesh and Redis 7.2, compared byte for byte (B-04).
include(":conformance")

// `snapshot` and `deploy/` arrive with the items that give them code (B-14, B-16). A module with no code has no build to verify, and the shape of
// each one — `conformance` on the JVM, `bench` partly shell — is decided by the item that needs it.
