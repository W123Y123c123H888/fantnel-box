本项目（Fantnel Box：UI、引导、proot 封装、TCP 快照劫持）整体采用 **GNU GPL v3.0** 许可，全文见 `LICENSE`。

随运行环境一起分发的第三方组件，各自的许可以其上游为准：

| 组件 | 许可 | 备注 |
| --- | --- | --- |
| Fantnel | GNU GPL v3.0 | 官网 https://npyyds.top/ ；**本仓库不包含 Fantnel 的任何文件**，只在构建资源包时由使用者提供 |
| .NET SDK 10 (linux-arm64) | MIT | https://dotnet.microsoft.com/ |
| Ubuntu Base 24.04 (arm64) | 各自软件包许可 | https://cdimage.ubuntu.com/ubuntu-base/ |
| PRoot（Termux 构建） | GPL-2.0 | https://github.com/termux/proot |
| libtalloc | LGPL-3.0 | Samba 项目 |
| libandroid-shmem | Apache-2.0 | Termux 项目 |

分发 `bootstrap.dat` 或成品 APK 时，按 GPLv3 需要同时提供对应源码（本仓库）并保留版权声明。
第三方组件（.NET SDK、Ubuntu 基础系统、proot 等）是作为独立作品聚合进运行环境的，各自仍适用其原始许可。
