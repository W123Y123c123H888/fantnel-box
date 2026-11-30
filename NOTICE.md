本项目（Fantnel Box 外壳：UI、引导、proot 封装、TCP 快照劫持）使用 MIT 许可。

随运行环境一起分发的第三方组件，各自的许可以其上游为准：

| 组件 | 许可 | 备注 |
| --- | --- | --- |
| Fantnel | GNU GPL v3.0 | 官网 https://npyyds.top/ ；**本仓库不包含 Fantnel 的任何文件**，只在构建资源包时由使用者提供 |
| .NET SDK 10 (linux-arm64) | MIT | https://dotnet.microsoft.com/ |
| Ubuntu Base 24.04 (arm64) | 各自软件包许可 | https://cdimage.ubuntu.com/ubuntu-base/ |
| PRoot（Termux 构建） | GPL-2.0 | https://github.com/termux/proot |
| libtalloc | LGPL-3.0 | Samba 项目 |
| libandroid-shmem | Apache-2.0 | Termux 项目 |

如果你把 `bootstrap.dat`（含 Fantnel、GPLv3）一并分发，整个分发包需要遵守 GPLv3；
仓库本身只放外壳代码，因此保持 MIT。
