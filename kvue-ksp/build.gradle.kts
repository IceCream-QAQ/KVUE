plugins {
    kotlin("jvm")
    `maven-publish`
}

description = "KSP processor for KVUE component declarations and render functions."

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":kvue-diagnostics-core"))
    implementation(project(":kvue-codegen-core"))
    implementation("com.google.devtools.ksp:symbol-processing-api:2.3.12")
    implementation("com.squareup:kotlinpoet-ksp:2.4.0")
}

publishing { publications { create<MavenPublication>("maven") { from(components["java"]) } } }
