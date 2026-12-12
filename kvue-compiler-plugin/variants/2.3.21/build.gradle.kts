plugins {
    kotlin("jvm")
    `maven-publish`
}

extra["compilerApi"] = "2.3.21"
apply(from = rootProject.file("kvue-compiler-plugin/variant.gradle"))
