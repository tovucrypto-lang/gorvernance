import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val appSecrets = Properties().apply {
    val secretsFile = rootProject.file("secrets.properties")
    if (secretsFile.exists()) secretsFile.inputStream().use(::load)
}

fun secret(name: String, fallback: String = ""): String = appSecrets.getProperty(name, fallback)
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")

val hasConfiguredSecrets = rootProject.file("secrets.properties").exists()

android {
    namespace = "com.buildinggovernance.app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "vn.buildinggovernance.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "1.0.0"
    }

    buildTypes {
        getByName("debug") {
            val supaUrl = secret("SUPABASE_URL", "http://10.0.2.2:8787")
            val supaAnon = secret("SUPABASE_ANON_KEY", "local-test-anon-key")
            val apiBase = secret("API_BASE_URL", "http://10.0.2.2:8787")
            buildConfigField("String", "SUPABASE_URL", "\"$supaUrl\"")
            buildConfigField("String", "SUPABASE_ANON_KEY", "\"$supaAnon\"")
            buildConfigField("String", "API_BASE_URL", "\"$apiBase\"")
            buildConfigField("boolean", "ALLOW_LOCAL_TEST", "true")
            buildConfigField("boolean", "HAS_CLOUD_SECRETS", hasConfiguredSecrets.toString())
        }
        getByName("release") {
            buildConfigField("String", "SUPABASE_URL", "\"${secret("SUPABASE_URL")}\"")
            buildConfigField("String", "SUPABASE_ANON_KEY", "\"${secret("SUPABASE_ANON_KEY")}\"")
            buildConfigField("String", "API_BASE_URL", "\"${secret("API_BASE_URL")}\"")
            buildConfigField("boolean", "ALLOW_LOCAL_TEST", "false")
            buildConfigField("boolean", "HAS_CLOUD_SECRETS", hasConfiguredSecrets.toString())
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
