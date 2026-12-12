plugins {
    kotlin("jvm")
    `maven-publish`
}

extra["compilerApi"] = "2.4.21"
apply(from = "variant.gradle")
