import java.security.MessageDigest

plugins {
    kotlin("jvm")
}

val c2paNative: Configuration by configurations.creating

dependencies {
    c2paNative("contentauth:c2pa-rs:0.92.10@zip")
    implementation(project(":shared"))
    implementation("net.java.dev.jna:jna:5.19.1")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.21.10")
}

val c2paNativeSha256 = "9659bacf41092a64a738ca01cdb0000f4fb7c824ea6507b77d47fda3137afcde"

val extractC2pa by tasks.registering(Sync::class) {
    doFirst {
        val hash = MessageDigest.getInstance("SHA-256").digest(c2paNative.singleFile.readBytes())
        check(hash.joinToString("") { "%02x".format(it) } == c2paNativeSha256) { "Unexpected checksum of c2pa-rs" }
    }
    from({ zipTree(c2paNative.singleFile) }) {
        include("lib/libc2pa_c.so")
        eachFile { path = "linux-x86-64/$name" }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("native"))
}

sourceSets.main {
    resources.srcDir(extractC2pa)
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}
