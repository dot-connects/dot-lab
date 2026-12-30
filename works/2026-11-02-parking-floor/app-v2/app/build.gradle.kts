import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

// Firebase client values: gitignored app-v2/firebase.properties, else ~/.wherepark/firebase.properties (so worktrees and
// fresh clones still build with push). Missing both = no push; sync still pulls.
val firebase = Properties().apply {
    val f = listOf(rootProject.file("firebase.properties"), file("${System.getProperty("user.home")}/.wherepark/firebase.properties"))
        .firstOrNull { it.exists() }
    if (f != null) f.inputStream().use { load(it) }
    else if (gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) })
        logger.warn("wherepark: no firebase.properties (app-v2/ or ~/.wherepark/) - this release APK has no push")
}
// Short commit of the build, shown in 설정 > 버전; "dev" when git is not available.
val gitSha: String = runCatching {
    val p = ProcessBuilder("git", "rev-parse", "--short", "HEAD").directory(rootProject.projectDir).redirectErrorStream(true).start()
    p.inputStream.bufferedReader().readText().trim().also { check(p.waitFor() == 0 && it.isNotEmpty()) }
}.getOrDefault("dev")
fun fb(key: String) = "\"" + firebase.getProperty(key, "") + "\""

// Release upload key (created in Task 11). Missing -> debug key.
val upload = Properties().apply {
    val f = file("${System.getProperty("user.home")}/.wherepark/upload.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// AdMob ids. Real ones live in one place, app-v2/gradle.properties (or -P), and go into release only: tapping a real ad on our own
// phones counts as invalid traffic, so debug and dev always use Google's sample ids. checkAdIds stops a release without real ids.
val sampleAdApp = "ca-app-pub-3940256099942544~3347511713"
val sampleAdUnit = "ca-app-pub-3940256099942544/5224354917"
// -PsampleAds: a release APK (upload key, R8) with the sample ids, to hand to our own phones. It can never become a Play bundle.
val sampleAds = hasProperty("sampleAds") && findProperty("sampleAds") != "false"
val adApp = if (sampleAds) sampleAdApp else (findProperty("wherepark.admob.app") as String?).orEmpty().trim()
val adUnit = if (sampleAds) sampleAdUnit else (findProperty("wherepark.admob.rewarded") as String?).orEmpty().trim()
if (sampleAds) gradle.taskGraph.whenReady {
    if (allTasks.any { it.name in setOf("packageReleaseBundle", "signReleaseBundle", "bundleRelease") })
        throw GradleException("-PsampleAds is for a hand-off APK only (assembleRelease): a bundle for Play needs the real AdMob ids")
}
val checkAdIds = tasks.register("checkAdIds") {
    val app = adApp; val unit = adUnit; val skip = sampleAds
    onlyIf { !skip }
    doLast {
        fun bad(v: String, sep: String) = !Regex("ca-app-pub-\\d{16}$sep\\d{10}").matches(v) || "3940256099942544" in v
        if (bad(app, "~") || bad(unit, "/")) throw GradleException("release needs the real AdMob ids: set wherepark.admob.app (ca-app-pub-…~…) and " +
            "wherepark.admob.rewarded (ca-app-pub-…/…) in app-v2/gradle.properties. Now: '$app', '$unit'")
        if (app.substringBefore('~') != unit.substringBefore('/')) throw GradleException("the AdMob app and ad unit are from different accounts")
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(checkAdIds) }

android {
    namespace = "kr.dot.wherepark"
    compileSdk = 36
    defaultConfig {
        applicationId = "kr.dot.wherepark"
        minSdk = 33
        targetSdk = 36
        versionCode = 26
        versionName = "1.6.3"
        manifestPlaceholders["admobApp"] = sampleAdApp
        buildConfigField("String", "AD_REWARDED", "\"$sampleAdUnit\"")
        buildConfigField("String", "GIT_SHA", "\"$gitSha\"")
        buildConfigField("String", "SYNC_URL", "\"https://dot-lab-parking.dotconnects.workers.dev\"")
        buildConfigField("String", "FB_API_KEY", fb("apiKey"))
        buildConfigField("String", "FB_APP_ID", fb("appId"))
        buildConfigField("String", "FB_PROJECT_ID", fb("projectId"))
        buildConfigField("String", "FB_SENDER_ID", fb("senderId"))
    }
    signingConfigs {
        if (upload.getProperty("storeFile") != null) create("upload") {
            storeFile = file(upload.getProperty("storeFile"))
            storePassword = upload.getProperty("storePassword")
            keyAlias = upload.getProperty("keyAlias")
            keyPassword = upload.getProperty("keyPassword")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    buildTypes {
        release {
            manifestPlaceholders["admobApp"] = adApp
            buildConfigField("String", "AD_REWARDED", "\"$adUnit\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
        }
        // 개발자용 (operator's phone): release code, minified so it fits a phone hand-off, own id "어디댔어 dev" next to the
        // Play build; debug key, so App Links and push stay with the Play build
        create("dev") {
            initWith(getByName("release"))
            manifestPlaceholders["admobApp"] = sampleAdApp
            buildConfigField("String", "AD_REWARDED", "\"$sampleAdUnit\"")
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // r9 shot filters: -Pshot.themes=IPHONE,DAYPAPER -Pshot.group=board; -Pwp.live=true runs LiveSyncTest against the deployed Worker
            all { t ->
                listOf("shot.themes", "shot.group", "wp.live").forEach { k -> project.findProperty(k)?.let { t.systemProperty(k, it) } }; t.systemProperty("shot.second", "10")
                // test classes over parallel JVMs; 2 by default (all-session heavy-job rule), -Ptest.forks=1 next to a render
                t.maxParallelForks = (project.findProperty("test.forks") as String?)?.toInt() ?: 2; t.maxHeapSize = "1536m"
            }
        }
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-text")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.window:window:1.3.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("com.google.firebase:firebase-messaging:25.1.3")
    implementation("com.android.installreferrer:installreferrer:2.2")
    implementation("com.google.android.play:review:2.0.2")
    implementation("com.google.zxing:core:3.5.3")
    // lite: the ad code lives in Play services, not the APK (review 12-09: full SDK kept ~99% of its classes through R8, +2 MB download).
    // 25.x needs Kotlin 2.3 metadata; this app is on 2.0.21
    implementation("com.google.android.gms:play-services-ads-lite:23.6.0")
    implementation("androidx.fragment:fragment:1.8.5") // lintVital: transitive fragment 1.1.0 trips InvalidFragmentVersionForActivityResult
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation(bom)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.29.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.29.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
