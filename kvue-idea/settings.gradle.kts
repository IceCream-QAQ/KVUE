pluginManagement { repositories { gradlePluginPortal(); mavenCentral() } }
rootProject.name = "kvue-idea"
include(":kvue-diagnostics-core", ":kvue-codegen-core")
project(":kvue-diagnostics-core").projectDir = file("../kvue-diagnostics-core")
project(":kvue-codegen-core").projectDir = file("../kvue-codegen-core")
