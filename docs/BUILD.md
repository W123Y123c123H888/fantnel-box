# 构建说明

## 0. 需要什么

- JDK 17（AGP 8.5 要求）
- Android SDK：`compileSdk 34` + build-tools
- Node.js（只用于 `tools/mktar.mjs` 打资源包）
- Linux/macOS 宿主机（构建资源包用）；APK 本身在任意平台可编

## 1. 生成资源包（一次性）

```bash
./tools/build-bootstrap.sh /path/to/Fantnel.linux.arm64.zip
# 产物：app/src/main/assets/bootstrap.dat（≈330 MB）
```

脚本会：下载 Ubuntu Base 24.04 arm64 与 .NET SDK 10 arm64 → 解到 `rootfs/`；
放入 Termux proot（`bin/`、`libexec/`）；用宿主 `proot` 进容器 `apt install`
（ca-certificates / tzdata / gcc / libc6-dev / libicu74）并编译 `/opt/tcpshim.so`；
最后 `tools/mktar.mjs` 打成 `bootstrap.dat`。

依赖：`curl tar node dpkg-deb proot`（Debian/Ubuntu：`apt install -y curl tar xz-utils nodejs dpkg proot`）。

> 也可以直接复用 CI/Release 里发布的 `bootstrap.dat`，放到 `app/src/main/assets/` 即可。

## 2. 用 Gradle 构建

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease        # 未签名，需自行 apksigner
```

`app/build.gradle.kts` 里 `noCompress.add("dat")` 是必须的：资源必须是 stored，
`AssetManager.openFd()` 才能拿到长度，解压进度才准；而且重压一遍纯属浪费。

## 3. 不用 Gradle 构建（手机 / 只有 build-tools 的机器）

```bash
export JAVA=$PREFIX/extensions/openjdk-17/lib/jvm/java-17-openjdk/bin/java
export JAVAC=$PREFIX/extensions/openjdk-17/lib/jvm/java-17-openjdk/bin/javac
export AAPT=$HOME/toolsdk/bin/aapt
export ZIPALIGN=$HOME/toolsdk/bin/zipalign
export APKSIGNER_JAR=$HOME/toolsdk/share/java/apksigner.jar
export D8_JAR=$PREFIX/extensions/android-buildtools/share/java/d8.jar
./tools/build-apk.sh
```

它会用 `sed` 把 `package="com.fantnel.box"` 注入清单（AGP 8 版清单不带 package），
然后 aapt → javac → d8 → `aapt add classes.dex` → zipalign → apksigner。

首次签名会生成 `fantnel.keystore`（口令 `fantnelbox`），**别提交进仓库**（`.gitignore` 已排除）。

## 4. 版本号

- `app/build.gradle.kts` 的 `versionCode` / `versionName`
- `Boot.VERSION`：**资源包版本**。改了 rootfs 内容就 +1，装新版后首次启动会自动重解压。

## 5. 发布

APK 330 MB 超过 GitHub Release 单文件 2 GB 限制没问题，但仓库本身别提交资源包。
推荐做法：源码进仓库，`bootstrap.dat` 与成品 APK 走 Release 附件。
