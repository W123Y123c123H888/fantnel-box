# Fantnel Box

把 **Ubuntu 24.04 + .NET 10 SDK + Fantnel** 装进一个安卓 APK：
Java 写的深色终端风界面，内部用 [`proot`](https://github.com/termux/proot) 跑一个**无需 root** 的 Linux 用户态环境，
打开应用自动执行 `fantnel.sh`，端口起来后自动切到内嵌的 Web 控制台。

> 纯 Java（无 Kotlin / 无 AndroidX），零第三方依赖，一个 APK 自带整套运行时。

```
APK (≈330 MB)
└─ assets/bootstrap.dat       gzip tar：Ubuntu 根文件系统 + .NET SDK + Fantnel + proot + tcpshim.so
        │ 首次启动解压到 /data/data/com.fantnel.box/files/linux/（约 10 秒）
        ▼
   proot -0 -r rootfs ⇢ /bin/bash ⇢ bash /root/fantnel.sh ⇢ dotnet Fantnel.dll :13521
                                                       ▲
                           内嵌 WebView 控制台 ────────┘   http://127.0.0.1:13521
```

## 功能

| 能力 | 说明 |
| --- | --- |
| 内嵌终端 | 真 bash / coreutils / apt，输出逐行流式渲染，等宽字体 + 日志级别着色 + 拖拽滚动 |
| 内嵌控制台 | WebView 打开 `127.0.0.1:13521`；**只有探测到端口真正监听后才可点**，开放后自动切过去一次 |
| 预装 .NET SDK 10 | `/opt/dotnet`，`dotnet --version` = 10.0.100（linux-arm64） |
| 打开即运行 | 引导完成后自动 `bash /root/fantnel.sh` |
| 内存上限 1 GB | `DOTNET_GCHeapHardLimit` + 每 1.5s 采样本 uid 全部进程 RSS，超限终止并提示 |
| TCP 快照 | **无宿主 su** 时用 `LD_PRELOAD` 把容器内 `/proc/net/tcp`(`tcp6`) 的打开调用劫持到一个固定快照文件 |
| 时区 / HTTPS | 容器内 `Asia/Shanghai` + tzdata；内置 CA 证书，.NET 的 TLS 正常 |
| 无 root 运行 | proot 全部在应用私有目录内 ptrace 自己，不依赖 su |

## 仓库结构

```
.
├─ app/
│  ├─ build.gradle.kts              AGP 8.5，namespace=com.fantnel.box，targetSdk 28
│  └─ src/main/
│     ├─ AndroidManifest.xml        （不带 package，Gradle 用 namespace）
│     ├─ java/com/fantnel/box/
│     │  ├─ Main.java               全部 UI + 状态机 + 端口探测 + 内嵌 WebView
│     │  ├─ TermView.java           等宽终端视图
│     │  ├─ Boot.java               首次启动解压 assets、生成 TCP 快照
│     │  ├─ TarGz.java              纯 Java tar(+gzip) 解包（长文件名/符号链接/权限）
│     │  ├─ Sh/Kill/Mem/Su/Log2     进程、清理、内存采样、su 探测、文件日志
│     │  ├─ Env.java                路径常量
│     │  └─ Ui/BarView/GlowView/ArrowDrawable   自绘控件与配色
│     ├─ res/                       主题 + 图标
│     └─ assets/                    bootstrap.dat（不提交，见下）
├─ tools/
│  ├─ build-bootstrap.sh            组装 bootstrap.dat（下载并拼装整套运行时）
│  ├─ build-apk.sh                  不用 Gradle 的构建（手机 / 只有 build-tools 的机器）
│  ├─ mktar.mjs                     目录 → ustar tar.gz（保留 symlink/权限）
│  ├─ genicon.mjs                   生成 192×192 启动图标
│  └─ tcpshim.c                     /proc/net/tcp 劫持的 LD_PRELOAD 库
├─ web/                        静态官网（GitHub Pages 用，无构建）
├─ docs/
│  ├─ ARCHITECTURE.md               设计取舍与踩过的坑
│  └─ BUILD.md                      构建 / 资源包 / 签名
└─ .github/workflows/build.yml      CI：assembleDebug 编译检查
```

## 快速开始

```bash
# 1) 生成资源包（约 330 MB，需要一次联网下载 Ubuntu/.NET）
./tools/build-bootstrap.sh /path/to/Fantnel.linux.arm64.zip

# 2) 构建
./gradlew assembleDebug          # 或用 Android Studio 直接打开
#    产物：app/build/outputs/apk/debug/app-debug.apk
```

仓库里**不含** `bootstrap.dat`（GitHub 单文件 100 MB 限制，且它是第三方运行时）；
没有它也能编译通过，只是首次启动会提示「引导文件不完整」。

没有 Gradle 的机器（比如手机上的 Termux/DSH）：

```bash
JAVA=... JAVAC=... AAPT=... ZIPALIGN=... APKSIGNER_JAR=... D8_JAR=... ./tools/build-apk.sh
```

## 几个必须知道的设计点

1. **targetSdk 必须是 28**。Android 10 起，`targetSdk ≥ 29` 的应用被禁止从私有数据目录
   `exec` 二进制，而 proot 恰恰在 `files/linux/bin/proot`。Termux 也是这么锁的。
2. **proot 用 Termux 构建**并显式 `PROOT_LOADER`。proot-me 的静态版在 Android 上会因
   SELinux 拒绝 `ioctl(TIOCGWINSZ)` 而秒退。
3. **`/proc/net/tcp` 劫持**。proot 无法用 `-b` 覆盖已绑定的 `/proc` 里的单个文件，
   所以改成容器内 `LD_PRELOAD` 一个小 .so，把 `open/openat/fopen/stat/access` 指向快照文件。
4. **内存上限**双保险：.NET 侧 `DOTNET_GCHeapHardLimit=0x40000000`，应用侧 RSS 采样兜底。
5. **控制台门控**：后台每 400ms 连一次 `127.0.0.1:13521`，连通才点亮页签并自动切换，
   避免 Fantnel 还没起来就加载一个空页面。

更多细节见 [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)。

## 官网

`web/` 是一个零依赖静态站，本地预览：

```bash
node tools/serve.mjs web 4173   # http://127.0.0.1:4173
```

部署前把 `web/assets/app.js` 顶部的 `REPO_URL` 改成你的仓库地址；
推到 `main` 后 `.github/workflows/pages.yml` 会自动发布到 GitHub Pages（Settings → Pages → Source 选 GitHub Actions）。

## 已知限制

- APK ≈ 330 MB，安装后占用 ≈ 1.4 GB（APK + 解压后的 rootfs），请预留 ≥ 2 GB。
- 容器内的 `/proc/net/tcp` 是**静态快照**：新连接不会实时反映，这是「固定文件」语义本身决定的。
- 设备若开着「连续使用强制休息 / 屏幕时间」之类限制，MIUI 会挂起本应用，需要放行。
- `su` 探测是 `su -c id`（2.5s 超时），未授权就按无 root 处理。

## 许可

本项目整体采用 **GNU GPL v3.0**（见 [LICENSE](LICENSE)）。

这意味着：你可以自由使用、修改、再分发，但**分发二进制（含打包好的 APK）时必须一并提供完整源码**，
且衍生作品同样要按 GPLv3 发布。第三方组件各自的许可见 [NOTICE.md](NOTICE.md)，
其中 Fantnel 本身也是 GPLv3，且不在本仓库内（构建资源包时由使用者提供）。
