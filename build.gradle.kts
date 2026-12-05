import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.version.catalog.update)
    application
}

group = "de.zordid"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    implementation(libs.kotlin.reflect)

    // visualizations: brings the pixel engine along
    implementation(libs.kpge.stage)

    implementation(libs.coroutines.core)
    implementation(libs.mordant)

    implementation(libs.arrow.core)
    implementation(libs.arrow.fx.coroutines)

    // Google OR Tools
    implementation(libs.ortools)

    // Multik
//    implementation(libs.multik.core)
//    implementation(libs.multik.default)

//    implementation(libs.choco)

    implementation(libs.graphviz)
    implementation(libs.slf4j.nop)
//    implementation(libs.logback.classic)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.junit.jupiter.api)
    testImplementation(libs.junit.jupiter.params)
    testImplementation(libs.kotest.assertions)
    testImplementation(libs.kotest.runner)
    testImplementation(libs.kotest.property)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

java.sourceCompatibility = JavaVersion.VERSION_21

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
        freeCompilerArgs.addAll(
            "-Xconsistent-data-class-copy-visibility",
            "-Xcontext-sensitive-resolution",
            "-Xcollection-literals",
            "-Xreturn-value-checker=check",
            "-Xcompanion-blocks-and-extensions",
            //"-Xname-based-destructuring=name-mismatch",
        )
    }
}

application {
    mainClass.set("AdventOfCodeKt")
}

tasks.withType<Jar> {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    // everything needed to run: dependencies come as jars or, like the included library, maybe as folders
    dependsOn(configurations.runtimeClasspath)
    from({ configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) } })
}

kotlin {
    jvmToolchain(21)
}
