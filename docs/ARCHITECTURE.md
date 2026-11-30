# 架构与取舍

## 运行时分层

```
┌───────────────────────────────────────────────┐
│ MainActivity（纯 Java 自绘 UI）                 │
│  ├─ Header / 内存条 / 终端卡片 / 胶囊 / 输入行   │
│  ├─ TermView  ← Sh.Sink 逐行 append             │
│  └─ WebView 控制台（端口通了才允许加载）          │
├───────────────────────────────────────────────┤
│ Boot：首次启动把 assets/bootstrap.dat 解到       │
│       files/linux/（TarGz，纯 Java 实现）        │
├───────────────────────────────────────────────┤
│ proot（Termux 构建）+ Ubuntu 24.04 rootfs        │
│  ├─ /opt/dotnet        .NET SDK 10              │
│  ├─ /root/fantnel      Fantnel + fantnel.sh     │
│  ├─ /opt/tcpshim.so    /proc/net/tcp 劫持        │
│  └─ /root/.fantnel_tcp_snapshot   固定快照        │
└───────────────────────────────────────────────┘
```

启动一条命令搞定：

```
proot -0 -r rootfs \
  -b /dev -b /proc -b /sys \
  -b <stub>:/root/.fantnel_tcp_snapshot \
  -w /root \
  /usr/bin/env -i PATH=... HOME=/root TZ=Asia/Shanghai \
      DOTNET_GCHeapHardLimit=0x40000000 \
      LD_PRELOAD=/opt/tcpshim.so FANTNEL_TCP_STUB=/root/.fantnel_tcp_snapshot \
  /bin/bash -lc 'cd /root && exec bash ./fantnel.sh'
```

## 关键取舍

### 为什么必须 targetSdk 28
Android 10 起对 `targetSdk ≥ 29` 的应用禁止执行私有目录里的文件（W^X）。
proot 是 `files/linux/bin/proot`，一 exec 就被拒。Termux 的选择同样是 28。

### 为什么用 Termux 的 proot，而不是 proot-me 的静态版
proot-me 静态版在 Android 上初始化时会 `ioctl(TIOCGWINSZ)` 自己的临时文件，
SELinux 对 `app_data_file` 的 ioctl 白名单不含它，于是秒退（exit 255，无输出）。
Termux 的 proot 针对 bionic/Android 打过补丁，配 `PROOT_LOADER` 指向 `libexec/proot/loader` 就能跑。

### 为什么 /proc/net/tcp 要用 LD_PRELOAD
普通 App 读不到 `/proc/net/tcp`（SELinux `proc_net_tcp_udp` 拒绝）。
需求是「无 su 时一律读固定文件」，尝试过：
- `proot -b stub:/proc/net/tcp`：被 `-b /proc` 的目录绑定短路，无效；
- 把 `/proc` 做成指向 bind 目录的符号链接：CoreCLR 因 `st_dev` 不一致直接起不来；
- 绑定整个 `/proc/net` 目录：同样被 `/proc` 绑定短路。

最终方案：容器内 `LD_PRELOAD=/opt/tcpshim.so`，拦截 `open/open64/openat/openat64/fopen/fopen64/stat/lstat/access`，
命中 `/proc/net/tcp`、`/proc/net/tcp6` 就换成 `FANTNEL_TCP_STUB` 指向的快照。验证过 `cat` 与 .NET 都生效。

### 控制台为什么等端口
WebView 在服务没起来时加载会显示错误页，而且用户会以为「卡住了」。
现在后台线程每 400ms `connect(127.0.0.1:13521, 250ms)`，成功后才点亮页签、自动切换一次；
Fantnel 退出（含自己崩）时端口状态复位、页签重新变灰。

### 内存上限
- .NET：`DOTNET_GCHeapHardLimit=0x40000000`（1 GiB 堆上限）；
- 应用：每 1.5s 扫描 `/proc/<pid>/status` 累加本 uid 全部进程 `VmRSS`，超限杀进程并提示。
  不用 `ulimit -v`，因为 .NET 会预留大段虚拟地址空间，`ulimit -v` 会直接让它起不来。

### 解包器为什么手写
`bootstrap.dat` 是 gzip tar，里面全是符号链接（`/usr/lib` 等）和大文件。
Android 上没有 tar/xz 保证，所以用 `java.util.zip.GZIPInputStream` + 自写 tar 解析：
支持 ustar / GNU 长文件名（`L`/`K`）/ pax、符号链接（`Os.symlink`）、硬链接（`Os.link`）、权限位（`Os.chmod`）。

> 踩坑记录：探测 gzip magic 时读了 2 个字节必须 `unread` 回去，否则 `GZIPInputStream`
> 读到的不是 `1f 8b`，直接 `Not in GZIP format`。

## 目录约定（运行时）

| 路径 | 用途 |
| --- | --- |
| `files/linux/rootfs` | Ubuntu 根文件系统（含 /opt/dotnet、/root/fantnel） |
| `files/linux/bin/proot` | Termux proot + `libtalloc.so.2` + `libandroid-shmem.so` |
| `files/linux/libexec/proot/loader` | proot 的 loader（`PROOT_LOADER`） |
| `files/linux/stub/proc_net_tcp` | 固定 TCP 快照（首次启动用当时可读的内容冻结） |
| `files/linux/logs/app.log` | 关键日志 |
| `files/linux/.bootstrap-ok` | 资源包版本标记（`v2`），不匹配就重解压 |
