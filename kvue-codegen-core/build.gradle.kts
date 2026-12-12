plugins {
    kotlin("jvm")
    `java-library`
    `maven-publish`
}

description = "Shared Kotlin source generation and component models for KVUE."
repositories { mavenCentral() }
kotlin { jvmToolchain(21) }
dependencies {
    api("com.squareup:kotlinpoet:2.4.0")
    compileOnly(kotlin("stdlib"))
    testImplementation(kotlin("test-junit"))
}
publishing { publications { create<MavenPublication>("maven") { from(components["java"]) } } }
