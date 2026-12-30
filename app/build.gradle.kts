plugins {
    id("com.android.application")
}

android {
    namespace = "com.fantnel.box"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.fantnel.box"
        minSdk = 24
        // 关键：targetSdk 必须 ≤ 28。
        // Android 10 起，targetSdk ≥ 29 的应用被禁止从私有数据目录 exec 二进制，
        // 而 proot 正是从 files/linux/bin/proot 启动的（Termux 同样把 targetSdk 钉在 28）。
        targetSdk = 28
        versionCode = 10
        versionName = "1.1.8"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    androidResources {
        // bootstrap.dat 内部已经是 gzip，不要再压一遍；
        // 保持 stored 还能让 AssetManager.openFd() 拿到真实长度，解压进度才准。
        noCompress.add("dat")
    }
}
