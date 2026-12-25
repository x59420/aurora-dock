plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.hoverbar.app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.hoverbar.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 363
        versionName = "0.2.163"
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile(rootProject.file("app/AndroidManifest.xml"))
            java.srcDirs(rootProject.file("src"))
            // AGP 9 built-in Kotlin has a separate Kotlin source directory set.
            kotlin.directories.add(rootProject.file("src").absolutePath)
            res.srcDirs(rootProject.file("app/res"))
            assets.srcDirs(rootProject.file("app/assets"))
            resources.srcDirs(rootProject.file("app/resources"))
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("keystore/hoverbar.jks")
            val signingPassword = providers.environmentVariable("HOVERBAR_KEYSTORE_PASSWORD").orElse("wxglass2024").get()
            storePassword = signingPassword
            keyAlias = "wxglass"
            keyPassword = signingPassword
        }
    }

    buildTypes {
        release {
            // 剪掉没用到的代码/资源来压体积；只收缩不优化（-dontoptimize）、
            // 类名不混淆（-dontobfuscate），保证 LSPosed 按 assets/xposed_init
            // 里的全名加载入口类不出问题。优化曾改写图标类寄存器触发 VerifyError。
            isMinifyEnabled = true
            isShrinkResources = true
            // 必须显式声明，否则 R8 读不到 keep 规则，会把模块自己的类也裁光。
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                rootProject.file("app/proguard-rules.pro")
            )
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    packaging {
        resources {
            excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }
}


// 版本号双源兜底：不管走 build.sh、gradlew 还是 Android Studio，构建前都把 gradle 的
// versionName / versionCode 写回 module.prop。0.1.52 那次线上包显示 0.1.51 就是漏同步。
val modulePropFile = rootProject.file("app/resources/META-INF/xposed/module.prop")
val moduleVersionName = android.defaultConfig.versionName ?: ""
val moduleVersionCode = android.defaultConfig.versionCode ?: 0
tasks.matching { it.name == "preBuild" }.configureEach {
    doFirst {
        if (modulePropFile.exists()) {
            val synced = modulePropFile.readText()
                .replace(Regex("(?m)^version=.*$"), "version=$moduleVersionName")
                .replace(Regex("(?m)^versionCode=.*$"), "versionCode=$moduleVersionCode")
            modulePropFile.writeText(synced)
        }
    }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.core:core-ktx:1.17.0")
    // 设置/鸣谢 Activity 用 ComponentActivity.setContent 正规挂载：miuix 弹窗
    // （MiuixPopupUtils）打开时要 LocalNavigationEventDispatcherOwner，手动
    // ComposeView 挂原生 Activity 不提供，点弹窗直接闪退（0.2.51 真机）。
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.5-rc06")
    // Miuix 版顶栏高斯模糊（JMComicX BlurredBar 同款 textureBlur）；
    // API<33 用 isRuntimeShaderSupported 门控退回实色面。
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:0.9.5-rc06")
    // 设置 Dock 图标同 KernelSU 的 miuix Symbol 风格。
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:0.9.5-rc06")
    // KernelSU 3.3.2 同款 miuix-glass：设置顶栏/底栏/下拉弹窗/对话框官方组件。
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc06")
    implementation("io.github.kyant0:backdrop:2.0.2")
    implementation("io.github.kyant0:shapes:1.2.1")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")
    // libxposed API 102：编译期只要接口（运行时由框架提供，不打进包）；
    // service 是设置页那一侧用的（连框架服务读写远程配置），必须打进包。
    compileOnly("io.github.libxposed:api:102.0.0")
    implementation("io.github.libxposed:service:102.0.0")
    // 只在编译期用一下 RecyclerView 的类型，运行期直接用微信进程里那一份，不重复打包。
    compileOnly("androidx.recyclerview:recyclerview:1.4.0")
}
