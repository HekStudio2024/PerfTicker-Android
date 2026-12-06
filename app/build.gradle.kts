plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.perfticker.mobile"
    compileSdk = 36

    signingConfigs {
        // 固定签名，保证后续版本可覆盖安装。
        // 优先用环境变量，缺失时回退到仓库内的 perfticker.keystore（本地开发用）。
        create("official") {
            val ks = rootProject.file("perfticker.keystore")
            if (ks.exists()) {
                storeFile = ks
                storePassword = System.getenv("PT_STORE_PASS") ?: "perfticker"
                keyAlias = System.getenv("PT_KEY_ALIAS") ?: "perfticker"
                keyPassword = System.getenv("PT_KEY_PASS") ?: "perfticker"
            }
        }
    }

    defaultConfig {
        applicationId = "com.perfticker.mobile"
        minSdk = 24
        targetSdk = 36
        // versionCode 按 major*10000 + minor*100 + patch 编码，与 UpdateChecker.parseVersionCode 保持一致
        versionCode = 10601
        versionName = "1.6.1beta"
        resourceConfigurations += listOf("zh", "en")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("official")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            applicationIdSuffix = ".debug"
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

    lint {
        // AGP 8.7 的 lint 在 Kotlin 2.1 下会抛 IncompatibleClassChangeError，关闭以保证出包
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "3g"
            }
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation(platform("androidx.compose:compose-bom:2025.06.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
