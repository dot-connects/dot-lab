plugins {
    id("com.android.application")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

android {
    namespace = "kr.dot.tripbook"
    compileSdk = flutter.compileSdkVersion
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "kr.dot.tripbook"
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        minSdk = 29
        targetSdk = 35
        // Uses the version code from pubspec.yaml. When using split APKs, 1000 * ABI_VERSION
        // is added automatically by Flutter. (https://developer.android.com/studio/build/configure-apk-splits#configure-APK-versions)
        // You can force using the value of versionCode by specifying the `-P force-version-code-ignoring-abi=true`
        // flag during build.
        versionCode = flutter.versionCode
        versionName = flutter.versionName
        // the developer build (TRIPBOOK_DEV=1, with --dart-define=DEV_FREE=true) installs next to the store app
        val dev = System.getenv("TRIPBOOK_DEV") == "1"
        if (dev) applicationIdSuffix = ".dev"
        manifestPlaceholders["appLabel"] = if (dev) "여행 한 권 개발" else "여행 한 권"
    }

    packaging {
        // bcprov's post-quantum parameter tables (~4 MB): pdfbox only uses classic ciphers for encrypted PDFs.
        resources.excludes += "org/bouncycastle/pqc/**"
    }

    // Play upload key (12-03): ~/.tripbook-upload.jks, password only in the user env TRIPBOOK_KS_PASS (backup in
    // C:/DC/ignore/tripbook-upload-key). Without the env var, release builds keep the debug key so sideloaded
    // test APKs still update the installed app in place.
    val uploadPass = System.getenv("TRIPBOOK_KS_PASS")
    val uploadFile = file(System.getProperty("user.home") + "/.tripbook-upload.jks")
    signingConfigs {
        create("upload") {
            storeFile = uploadFile
            storePassword = uploadPass
            keyAlias = "upload"
            keyPassword = uploadPass
        }
    }
    buildTypes {
        release {
            signingConfig = if (!uploadPass.isNullOrEmpty() && uploadFile.exists()) signingConfigs.getByName("upload")
                else signingConfigs.getByName("debug")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

flutter {
    source = "../.."
}

dependencies {
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")
}
