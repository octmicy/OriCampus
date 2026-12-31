import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// release 签名从 keystore.properties 读取（gitignore，勿提交）；
// 文件不存在时 release 保持未签名，仅可本地 assembleDebug。
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// 遥测参数从 local.properties 读（已在 .gitignore 里），构建期注入 BuildConfig；
// 缺省为空串 → Telemetry 自动停用，不会因为忘配就崩。
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun localProp(key: String): String = localProps.getProperty(key).orEmpty()

android {
    namespace = "cn.edu.xyc.campus"
    compileSdk = 34

    defaultConfig {
        applicationId = "cn.edu.xyc.campus"
        minSdk = 26
        targetSdk = 34
        versionCode = 27
        versionName = "0.5.9"

        val amapKey = localProp("AMAP_ANDROID_KEY").trim()
        manifestPlaceholders["amapKey"] = amapKey
        buildConfigField("boolean", "HAS_AMAP_KEY", amapKey.isNotEmpty().toString())

        for (name in listOf("PORTAL_KEY", "QQ_GROUP", "AFDIAN_URL")) {
            buildConfigField("String", name, "\"${localProp(name)}\"")
        }
        buildConfigField("String", "TEL_BASE_URL", "\"${localProp("TEL_BASE_URL")}\"")
        buildConfigField("String", "TEL_KEY", "\"${localProp("TEL_KEY")}\"")
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // Map survey launcher, same application ID and debug signature.
        create("walk") {
            initWith(getByName("debug"))
            matchingFallbacks += "debug"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreProps.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.okhttp)
    implementation("com.amap.api:navi-3dmap-location-search:11.3.100_3dmap11.3.100_loc11.3.101_sea9.8.1")
    implementation("com.github.skydoves:colorpicker-compose:1.1.2")
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.reorderable) // 宫格拖拽重排（Launcher 式跟手 + 让位动画）
    debugImplementation(libs.androidx.ui.tooling)
    testImplementation("junit:junit:4.13.2")
    // Exercise the platform JSON parser contract on the JVM, not Android's stub methods.
    testImplementation(libs.test.json)
}
