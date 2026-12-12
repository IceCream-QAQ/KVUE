plugins {
    kotlin("jvm")
    `maven-publish`
}

group = "com.IceCreamQAQ.KVUE"
version = "0.1.0-SNAPSHOT"
repositories { mavenCentral() }
kotlin { jvmToolchain(21) }
dependencies {
    compileOnly("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.4.21")
    testImplementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.4.21")
    testImplementation(kotlin("test-junit"))
}
publishing { publications { create<MavenPublication>("maven") { from(components["java"]) } } }
tasks.test {
    dependsOn(tasks.jar)
    systemProperty("kvue.compiler.jar", tasks.jar.get().archiveFile.get().asFile.absolutePath)
    systemProperty("kvue.content.runtime", rootProject.file("kvue-runtime/src/main/kotlin/com/IceCreamQAQ/KVUE/vdom/ComponentContent.kt").absolutePath)
    systemProperty("kvue.annotations.runtime", rootProject.file("kvue-runtime/src/main/kotlin/com/IceCreamQAQ/KVUE/annotation/Annotations.kt").absolutePath)
    inputs.file(rootProject.file("kvue-runtime/src/main/kotlin/com/IceCreamQAQ/KVUE/vdom/ComponentContent.kt")).withPropertyName("componentContentRuntime")
    inputs.file(rootProject.file("kvue-runtime/src/main/kotlin/com/IceCreamQAQ/KVUE/annotation/Annotations.kt")).withPropertyName("runtimeAnnotations")
}
