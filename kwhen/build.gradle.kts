import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinMultiplatform
import com.vanniktech.maven.publish.SourcesJar
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.dokka)
    alias(libs.plugins.maven.publish)
    id("signing")
}



kotlin {
    applyDefaultHierarchyTemplate()

    // every public declaration must say so explicitly, so nothing becomes API by accident
    explicitApi()

    // keeps a checked-in dump of the public ABI (kwhen/api/); the check task fails if it changes unexpectedly
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.DEFAULT)
        }
    }

    android {
        namespace = "io.github.pahinaa"
        compileSdk = 37
        minSdk = 24

        compilerOptions {
            jvmTarget.set(JvmTarget.DEFAULT)
        }

        // runs commonTest on the JVM against the Android target
        withHostTest {}
    }

    iosX64()
    iosArm64()
    iosSimulatorArm64()

    linuxX64()

    mingwX64()

    sourceSets {
        commonMain {
            dependencies {
                // dependencies for main
                api(libs.kotlinx.datetime)
            }
        }

        commonTest {
            dependencies {
                // dependencies for tests
                implementation(libs.kotlin.test)
            }
        }
    }

}

tasks.withType<Test> {
    testLogging {
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

/**
 * https://vanniktech.github.io/gradle-maven-publish-plugin/central/
 * follow to publish
 *
 * maven central user & pw should be auth token from maven central
 * */
mavenPublishing {
    coordinates("io.github.pahinaa.kwhen", "kwhen", "0.1.4")

    publishToMavenCentral()
    if (project.hasProperty("signingInMemoryKey") || project.hasProperty("signing.keyId")) {
        signAllPublications()
    }

    configure(
        KotlinMultiplatform(
            javadocJar = JavadocJar.Dokka("dokkaGenerate"),
            sourcesJar = SourcesJar.Sources(),
        )
    )

    pom {
        name.set("KWhen")
        description.set("A natural language processor for date and time written for Kotlin Multiplatform")
        inceptionYear.set("2024")
        url.set("https://github.com/Pahina0/KWhen")
        licenses {
            license {
                name.set("The Apache License, Version 2.0")
                url.set("http://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("http://www.apache.org/licenses/LICENSE-2.0.txt")
            }
        }
        developers {
            developer {
                id.set("Pahina")
                name.set("Alexander Wu")
                url.set("https://github.com/Pahina0")
            }
        }
        scm {
            url.set("https://github.com/Pahina0/KWhen")
            connection.set("scm:git:git://github.com/Pahina0/KWhen.git")
            developerConnection.set("scm:git:ssh://git@github.com/Pahina0/KWhen.git")
        }
    }
}

