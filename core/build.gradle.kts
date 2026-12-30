import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}

/** Reads a setting from a Gradle property, an environment variable (SUPABASE_URL), or local.properties. */
fun config(key: String, default: String = ""): String {
    val env = key.replace('.', '_').replace(Regex("([a-z])([A-Z])"), "$1_$2").uppercase()
    return (providers.gradleProperty(key).orNull ?: System.getenv(env) ?: localProperties.getProperty(key) ?: default).trim()
}

val appConfig = mapOf(
    "SUPABASE_URL" to config("supabase.url"),
    "SUPABASE_PUBLISHABLE_KEY" to config("supabase.publishableKey"),
    "TURNSTILE_SITE_KEY" to config("turnstile.siteKey"),
    "DASH_API_URL" to config("dash.apiUrl", "https://dash.ibooth.arwndoprtma.space"),
)

val generateAppConfig = tasks.register("generateAppConfig") {
    val outDir = layout.buildDirectory.dir("generated/appConfig")
    val values = appConfig
    inputs.property("config", values)
    outputs.dir(outDir)
    doLast {
        val file = outDir.get().file("space/arwndoprtma/ibooth/dash/AppConfig.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(buildString {
            appendLine("package space.arwndoprtma.ibooth.dash")
            appendLine()
            appendLine("object AppConfig {")
            values.forEach { (k, v) ->
                val escaped = v.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
                appendLine("    const val $k = \"$escaped\"")
            }
            appendLine("}")
        })
    }
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    // Native framework consumed by the SwiftUI app in macosApp/.
    if (System.getProperty("os.name").lowercase().contains("mac")) {
        macosArm64 {
            binaries.framework {
                baseName = "IDashCore"
                isStatic = true
                binaryOption("bundleId", "space.arwndoprtma.ibooth.dash.core")
            }
        }
    }
    // Shared library consumed by the WinUI app in windowsApp/.
    mingwX64 {
        binaries {
            sharedLib {
                baseName = "IDashCore"
            }
        }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(generateAppConfig)
            dependencies {
                api(libs.kotlinx.serialization.json)
                api(libs.kotlinx.coroutines.core)
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.websockets)
            }
        }
        commonTest.dependencies { implementation(libs.kotlin.test) }
        jvmMain.dependencies { implementation(libs.ktor.client.okhttp) }
        findByName("macosArm64Main")?.dependencies { implementation(libs.ktor.client.darwin) }
        findByName("mingwX64Main")?.dependencies { implementation(libs.ktor.client.winhttp) }
    }
}

// Jars for the JVM process that the WinUI app starts on Windows ARM64.
tasks.register<Sync>("windowsJvmLibs") {
    from(tasks.named("jvmJar"))
    from(configurations.named("jvmRuntimeClasspath"))
    into(layout.buildDirectory.dir("windowsJvm/lib"))
}
