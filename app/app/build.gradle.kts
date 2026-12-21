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

// Production signing: app/keystore.properties (gitignored) -> storeFile, storePassword, keyAlias, keyPassword
val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}
val hasReleaseKeystore = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .all { !keystoreProps.getProperty(it).isNullOrBlank() }

/** Live config must point to real HTTPS endpoints, never emulator/localhost/placeholder values. */
fun productionConfigProblems(): List<String> {
    val problems = mutableListOf<String>()
    if (!hasConfiguredSecrets) problems += "Thiếu app/secrets.properties"
    listOf("SUPABASE_URL", "API_BASE_URL").forEach { key ->
        val value = appSecrets.getProperty(key, "").trim()
        when {
            value.isBlank() -> problems += "$key đang trống"
            !value.startsWith("https://") -> problems += "$key phải dùng https:// (hiện: $value)"
            listOf("10.0.2.2", "localhost", "127.0.0.1", "your-project").any { value.contains(it) } ->
                problems += "$key đang trỏ tới môi trường local/placeholder ($value)"
        }
    }
    val anon = appSecrets.getProperty("SUPABASE_ANON_KEY", "").trim()
    if (anon.isBlank() || anon.startsWith("replace-with") || anon == "local-test-anon-key") {
        problems += "SUPABASE_ANON_KEY chưa được cấu hình giá trị live"
    }
    if (!hasReleaseKeystore) problems += "Thiếu app/keystore.properties (chạy scripts/build-production.sh để tạo keystore)"
    return problems
}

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
        versionCode = 4
        versionName = "1.1.0"
    }

    signingConfigs {
        create("release") {
            if (hasReleaseKeystore) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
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
            // R8 strips the dead local-test branches (ALLOW_LOCAL_TEST = false) and LocalTestBackend from the APK.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseKeystore) signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

val validateProductionConfig by tasks.registering {
    group = "verification"
    description = "Fails the release build when live endpoints, anon key or signing keystore are missing."
    val problems = productionConfigProblems()
    doLast {
        if (problems.isNotEmpty()) {
            throw GradleException("Cấu hình production chưa hợp lệ:\n - " + problems.joinToString("\n - "))
        }
    }
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(validateProductionConfig)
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
