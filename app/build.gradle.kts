plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// local.properties 의 값 읽기(없으면 빈칸). 서버 주소·키는 저장소에 넣지 않는다
fun lp(key: String): String = rootProject.file("local.properties").takeIf { it.exists() }
    ?.readLines()?.firstOrNull { it.startsWith("$key=") }?.substringAfter("=")?.trim() ?: ""
// 김치 공개 데이터 서버 서명 키(kimchi.dataKey, 없으면 빈칸 → data_lookup 안 됨)
val kimchiDataKey: String = lp("kimchi.dataKey")
// [VVF 포크] 바깥 서버 주소(Hosts.kt). 기본은 전부 빈칸 → 원저자(gimchi.app) 서버로는 아무것도 보내지 않는다. 자체 서버를 세우면 local.properties 에:
//   wms.relayUrl(relay/ 친구·PC 중계) · wms.kskillUrl(kskill-api/) · wms.dataUrl(data/) · wms.siteUrl(홈페이지·PC 화면·개인정보 처리방침) · wms.supportEmail(문의 메일)

android {
    namespace = "com.kekestudio.kimchi"   // 코드 패키지는 그대로(파일 500여 개). 설치 이름(applicationId)만 VVF 것으로
    compileSdk = 36

    defaultConfig {
        applicationId = "com.visionventory.wmsagent"
        minSdk = 26
        targetSdk = 36
        versionCode = 43
        versionName = "0.3.40"
        // 실제 폰(arm)만: WebRTC 네이티브 라이브러리 크기 줄이기
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        // 김치 공개 데이터 서버 서명 키(kimchi/data, 원본 _secrets/kimchi/data.env). 저장소에 넣지 않고 local.properties 의 kimchi.dataKey 에서
        buildConfigField("String", "DATA_KEY", "\"$kimchiDataKey\"")
        buildConfigField("String", "RELAY_URL", "\"${lp("wms.relayUrl")}\"")
        buildConfigField("String", "KSKILL_URL", "\"${lp("wms.kskillUrl")}\"")
        buildConfigField("String", "DATA_URL", "\"${lp("wms.dataUrl")}\"")
        buildConfigField("String", "SITE_URL", "\"${lp("wms.siteUrl")}\"")
        buildConfigField("String", "SUPPORT_EMAIL", "\"${lp("wms.supportEmail")}\"")
    }
    // Google Play 업로드 키(_secrets/apps/kimchi). 비밀번호는 키체인 kimchi-android-upload → tools/build-store.sh 가 환경변수로 넘김
    val uploadKs = file(System.getenv("KIMCHI_KEYSTORE") ?: "${System.getProperty("user.home")}/Documents/dev/_secrets/apps/kimchi/kimchi-upload.jks")
    val uploadPw = System.getenv("KIMCHI_KEYSTORE_PASSWORD")
    signingConfigs {
        if (uploadPw != null && uploadKs.exists()) create("upload") {
            storeFile = uploadKs; storePassword = uploadPw; keyAlias = "kimchi"; keyPassword = uploadPw
        }
    }
    buildTypes {
        debug { buildConfigField("boolean", "SELF_UPDATE", "false"); buildConfigField("boolean", "ACCESS_NOTICE", "false"); buildConfigField("boolean", "STORE", "false"); buildConfigField("boolean", "SMS_NEEDS_ASSISTANT", "false") }
        release { isMinifyEnabled = false; buildConfigField("boolean", "SELF_UPDATE", "false"); buildConfigField("boolean", "ACCESS_NOTICE", "false"); buildConfigField("boolean", "STORE", "false"); buildConfigField("boolean", "SMS_NEEDS_ASSISTANT", "false") }
        // Google Play 스토어판(docs/store/PLAY-POLICY.md): 문자·마이크 대기·전화 대기·사진 전체 읽기·남의 유튜브 받기 뺌, 시험 통로 없음
        create("store") {
            initWith(getByName("release"))
            isDebuggable = false
            buildConfigField("boolean", "STORE", "true")
            buildConfigField("boolean", "SMS_NEEDS_ASSISTANT", "true")  // Play 문자 권한 정책: 기본 어시스턴트일 때만
            signingConfigs.findByName("upload")?.let { signingConfig = it }
            // 실기 시험용(-Pkimchi.debugSign=true): 디버그 키로 서명해 시험폰의 디버그판 위에 덮어 깐다(로그인·자료 유지). 올리는 파일에는 쓰지 않는다
            if ((project.findProperty("kimchi.debugSign") as String?) == "true") signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
        // 원스토어 심사판(tools/build-onestore.sh): 스토어판과 같은 구성, 패키지 이름만 나누고(.one) 문자는 기본 어시스턴트 지정 없이 쓴다.
        // 자동 업데이트·앞 서비스 없음(매니페스트는 src/store 것 그대로)
        create("onestore") {
            initWith(getByName("store"))
            applicationIdSuffix = ".one"
            buildConfigField("boolean", "ACCESS_NOTICE", "true")  // 첫 실행 때 필수·선택 접근 권한 안내
            buildConfigField("boolean", "SMS_NEEDS_ASSISTANT", "false")
            matchingFallbacks += listOf("release")
        }
        // 직접 설치판(tools/build-direct.sh): 원스토어판 + 일하는 동안 앞 서비스.
        // [VVF 포크] 자동 업데이트(SelfUpdate.kt, 원저자 gimchi.app 에서 APK 받기)는 끈다 — 포크가 원본 김치닷으로 덮어써지는 것을 막는다. 설치 파일은 관리자가 직접 배포
        create("direct") {
            initWith(getByName("onestore"))
            buildConfigField("boolean", "SELF_UPDATE", "false")
            matchingFallbacks += listOf("release")
        }
    }
    // [VVF 포크] 남의 유튜브 받기(NewPipe, GPLv3)는 뺐다. YtDownload 는 모든 빌드에서 src/main 의 빈 껍데기(enabled=false)
    sourceSets {
        getByName("debug").java.srcDir("src/full/java")
        getByName("release").java.srcDir("src/full/java")
        getByName("onestore") { manifest.srcFile("src/store/AndroidManifest.xml") }   // 스토어판 매니페스트 그대로, .one 용 바로 가기는 src/onestore/res
        getByName("direct") { res.srcDir("src/onestore/res") }   // src/direct 매니페스트 = 스토어판 + 앞 서비스
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
    // 단위 시험: 안드로이드 함수는 기본값만 돌려주게(순수 로직만 시험)
    testOptions { unitTests.isReturnDefaultValues = true }
    defaultConfig { testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    // 원스토어판·직접 설치판 실기 시험(-Pkimchi.testType=onestore|direct): 시험 대상을 onestore 로, 시험 코드는 src/onestoreTest 만
    val testType = project.findProperty("kimchi.testType") as String?
    if (testType == "onestore" || testType == "store" || testType == "direct") {
        testBuildType = testType
        sourceSets.getByName("androidTest").java.setSrcDirs(listOf("src/onestoreTest/java"))
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("com.google.android.gms:play-services-auth:22.0.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    // 폰 안 글자·바코드 인식(사진을 AI 에 보내지 않고 바로 읽는다, 인터넷·비용 없음). 모델은 앱에 들어 있다
    implementation("com.google.mlkit:text-recognition-korean:16.0.1")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    // 📱 폰: 영상 편집(앞뒤 자르기·소리 끄기·해상도)
    implementation("io.getstream:stream-webrtc-android:1.3.8")
    implementation("androidx.media3:media3-transformer:1.4.1")
    implementation("androidx.media3:media3-muxer:1.4.1")
    implementation("androidx.media3:media3-effect:1.4.1")
    implementation("androidx.media3:media3-common:1.4.1")
    // 시험
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
