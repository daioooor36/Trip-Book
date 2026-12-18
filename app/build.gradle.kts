import java.util.Properties
import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
}

val tripbookWebUrl = providers.gradleProperty("tripbookWebUrl").orElse("https://tripbook-6f583.web.app/").get()
if (tripbookWebUrl.isNotEmpty()) {
    val url = URI(tripbookWebUrl)
    require(url.scheme == "https" && url.host != null && url.userInfo == null &&
        (url.port == -1 || url.port == 443) && url.query == null && url.fragment == null &&
        url.path in listOf("", "/")) {
        "tripbookWebUrl must be the HTTPS origin hosting the TripBook web app."
    }
}

// 릴리스 서명: keystore.properties(로컬) 또는 환경변수(CI)가 있으면 사용, 없으면 디버그 키로 서명
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(key: String, env: String): String? =
    keystoreProps.getProperty(key) ?: System.getenv(env)

android {
    namespace = "io.github.daioooor36.tripbook"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.daioooor36.tripbook"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "1.2.4"
        buildConfigField("String", "TRIPBOOK_WEB_URL", "\"$tripbookWebUrl\"")
    }

    signingConfigs {
        val storePath = signingValue("storeFile", "TRIPBOOK_KEYSTORE")
        if (storePath != null && file(storePath).exists()) {
            create("release") {
                storeFile = file(storePath)
                storePassword = signingValue("storePassword", "TRIPBOOK_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "TRIPBOOK_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "TRIPBOOK_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
}

dependencies {
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
}
