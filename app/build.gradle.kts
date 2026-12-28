import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.markscene.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.markscene.app"
        minSdk = 26
        targetSdk = 36
        versionCode = libs.versions.projectVersionCode.get().toInt()
        versionName = libs.versions.projectVersionName.get()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        // APK 용량 다이어트 + CI 에뮬레이터 호환(x86_64 포함)
        ndk {
            abiFilters.addAll(listOf("arm64-v8a", "armeabi-v7a", "x86_64"))
        }
        // 불필요한 언어 리소스 제거 (한국어, 영어만 포함)
        resConfigs("ko", "en")
    }

    signingConfigs {
        create("release") {
            // 우선순위: 1. 환경 변수 (CI), 2. local.properties (로컬)
            val envStoreFile = System.getenv("RELEASE_STORE_FILE")
            val envStorePassword = System.getenv("RELEASE_STORE_PASSWORD")
            val envKeyAlias = System.getenv("RELEASE_KEY_ALIAS")
            val envKeyPassword = System.getenv("RELEASE_KEY_PASSWORD")

            if (!envStoreFile.isNullOrEmpty()) {
                storeFile = file(envStoreFile)
                storePassword = envStorePassword
                keyAlias = envKeyAlias
                keyPassword = envKeyPassword
            } else {
                val propertiesFile = rootProject.file("local.properties")
                if (propertiesFile.exists()) {
                    val properties = Properties()
                    propertiesFile.inputStream().use { properties.load(it) }
                    val storeFilePath = properties.getProperty("RELEASE_STORE_FILE")
                    if (!storeFilePath.isNullOrEmpty()) {
                        storeFile = file(storeFilePath)
                        storePassword = properties.getProperty("RELEASE_STORE_PASSWORD")
                        keyAlias = properties.getProperty("RELEASE_KEY_ALIAS")
                        keyPassword = properties.getProperty("RELEASE_KEY_PASSWORD")
                    }
                }
            }
        }
        getByName("debug") {
            // 프로젝트 내 고정 디버그 키스토어 사용 시도, 없으면 기본값 사용
            val debugKeystore = rootProject.file("keystore/debug.keystore")
            if (debugKeystore.exists()) {
                storeFile = debugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        // debug: 기본 Android debug.keystore 사용 (~/.android/debug.keystore)
        debug {}
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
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
    composeCompiler {
        enableStrongSkippingMode = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // 화면 시험은 그림을 새로 찍기만 한다(build/screens). 견주지는 않는다.
                it.systemProperty("roborazzi.test.record", "true")
                // Robolectric 이 실행 중에 받는 안드로이드 jar(200MB). Maven Central 이 GitHub 러너에
                // 429 를 돌려줄 때가 있어 같은 파일을 두는 Google 의 미러에서 받는다.
                it.systemProperty("robolectric.dependency.repo.id", "maven-central-mirror")
                it.systemProperty(
                    "robolectric.dependency.repo.url",
                    "https://maven-central.storage-download.googleapis.com/maven2",
                )
                it.maxHeapSize = "3g"
            }
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.glance.appwidget)
    implementation(libs.android.material)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    // 옛 앱이 암호화해 둔 잠금 설정을 한 번 읽는 데만 쓴다.
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.exifinterface)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.coil.compose)
    implementation(libs.mlkit.image.labeling)
    implementation(libs.mlkit.text.recognition.korean)

    testImplementation("junit:junit:4.13.2")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
}
