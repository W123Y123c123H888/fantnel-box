# assets 目录说明

`bootstrap.dat`（约 330 MB，gzip 压缩的 tar）**不随仓库提交**：

- GitHub 单文件上限 100 MB，仓库建议 1 GB 以内；
- 它是由 Ubuntu 根文件系统 + .NET SDK + Fantnel + proot + tcpshim.so 现场组装出来的。

重新生成：

```bash
# 1) 准备 Fantnel 包（官方 zip，解压后得到 fantnel/ 与 fantnel.sh）
# 2) 运行
./tools/build-bootstrap.sh /path/to/Fantnel.linux.arm64.zip
# 产物：app/src/main/assets/bootstrap.dat
```

脚本细节见 `docs/BUILD.md`。

> 没有这个文件时，Gradle 依然能编译出 APK，但运行时会在首次启动报
> `引导文件不完整`——这是预期行为，不是编译错误。
