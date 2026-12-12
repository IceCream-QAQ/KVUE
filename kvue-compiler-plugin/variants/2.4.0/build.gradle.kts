plugins {
    kotlin("jvm")
    `maven-publish`
}

extra["compilerApi"] = "2.4.0"
apply(from = rootProject.file("kvue-compiler-plugin/variant.gradle"))
