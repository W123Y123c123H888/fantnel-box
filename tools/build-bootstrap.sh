#!/usr/bin/env bash
# 组装运行环境资源包 app/src/main/assets/bootstrap.dat
#
# 做了什么：
#   Ubuntu Base 24.04 (arm64)  ─┐
#   .NET SDK 10 (linux-arm64)  ─┤  全部塞进 rootfs
#   Fantnel (Linux arm64 包)   ─┤
#   Termux proot + loader      ─┘  放到 stage/bin、stage/libexec
#   tcpshim.so（/proc/net/tcp 劫持）由容器内 gcc 编译
#   ↓
#   stage/ ──tools/mktar.mjs──> bootstrap.dat (gzip tar，约 330 MB)
#
# 依赖（宿主 Linux，x86_64/arm64 都行）：
#   curl tar xz node python3 dpkg-deb proot
#   Debian/Ubuntu: sudo apt install -y curl tar xz-utils nodejs python3 dpkg proot
#
# 用法：
#   ./tools/build-bootstrap.sh /path/to/Fantnel.linux.arm64.zip
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT=$PWD

FANTNEL_ZIP=${1:?用法: build-bootstrap.sh <Fantnel.linux.arm64.zip>}
WORK=${WORK:-$ROOT/.bootstrap}
STAGE=$WORK/stage
CACHE=$WORK/cache
DEST=$ROOT/app/src/main/assets/bootstrap.dat

UBUNTU_URL=${UBUNTU_URL:-https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.3-base-arm64.tar.gz}
DOTNET_URL=${DOTNET_URL:-https://dotnetcli.azureedge.net/dotnet/Sdk/10.0.100/dotnet-sdk-10.0.100-linux-arm64.tar.gz}
TERMUX_MIRROR=${TERMUX_MIRROR:-https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main}
PROOT_DEB=pool/main/p/proot/proot_5.1.107.102_aarch64.deb
TALLOC_DEB=pool/main/libt/libtalloc/libtalloc_2.5.0_aarch64.deb
SHMEM_DEB=pool/main/liba/libandroid-shmem/libandroid-shmem_0.7_aarch64.deb

for t in curl tar node dpkg-deb proot; do
  command -v "$t" >/dev/null || { echo "缺少命令: $t（见脚本头部的依赖说明）" >&2; exit 1; }
done

mkdir -p "$CACHE" "$STAGE"
fetch() { # fetch <url> <filename>
  local f="$CACHE/$2"
  [ -s "$f" ] || { echo "下载 $2 ..."; curl -fSL --retry 3 -o "$f.part" "$1"; mv "$f.part" "$f"; }
}

echo "== 1/7 下载组件"
fetch "$UBUNTU_URL" ubuntu-base.tar.gz
fetch "$DOTNET_URL" dotnet-sdk.tar.gz
fetch "$TERMUX_MIRROR/$PROOT_DEB" proot.deb
fetch "$TERMUX_MIRROR/$TALLOC_DEB" libtalloc.deb
fetch "$TERMUX_MIRROR/$SHMEM_DEB" libandroid-shmem.deb

echo "== 2/7 展开 Ubuntu 根文件系统"
rm -rf "$STAGE/rootfs" "$STAGE/bin" "$STAGE/libexec"
mkdir -p "$STAGE/rootfs"
tar xzf "$CACHE/ubuntu-base.tar.gz" -C "$STAGE/rootfs"
# 有些桌面文件系统不支持硬链接落盘的限制时，tar 可能报错；用复制兜底
for pair in "usr/bin/perl5.38.2:usr/bin/perl" "usr/bin/gunzip:usr/bin/uncompress"; do
  src=${pair%%:*}; dst=${pair##*:}
  [ -e "$STAGE/rootfs/$dst" ] || cp "$STAGE/rootfs/$src" "$STAGE/rootfs/$dst"
done

echo "== 3/7 展开 .NET SDK"
mkdir -p "$STAGE/rootfs/opt/dotnet"
tar xzf "$CACHE/dotnet-sdk.tar.gz" -C "$STAGE/rootfs/opt/dotnet"

echo "== 4/7 放入 Termux proot（不走 chroot，不需要 root）"
mkdir -p "$STAGE/bin" "$STAGE/libexec/proot" "$WORK/deb"
for d in proot libtalloc libandroid-shmem; do
  rm -rf "$WORK/deb/$d"; mkdir -p "$WORK/deb/$d"
  dpkg-deb -x "$CACHE/$d.deb" "$WORK/deb/$d"
done
cp "$WORK/deb/proot/data/data/com.termux/files/usr/bin/proot"            "$STAGE/bin/proot"
cp "$WORK/deb/proot/data/data/com.termux/files/usr/libexec/proot/loader" "$STAGE/libexec/proot/loader"
cp "$WORK/deb/proot/data/data/com.termux/files/usr/libexec/proot/loader32" "$STAGE/libexec/proot/loader32"
cp "$WORK/deb/libtalloc/data/data/com.termux/files/usr/lib/libtalloc.so.2.5.0" "$STAGE/bin/libtalloc.so.2"
cp "$WORK/deb/libandroid-shmem/data/data/com.termux/files/usr/lib/libandroid-shmem.so" "$STAGE/bin/libandroid-shmem.so"
chmod 755 "$STAGE/bin/proot" "$STAGE/libexec/proot/loader" "$STAGE/libexec/proot/loader32"

echo "== 5/7 容器内装依赖并编译 tcpshim.so"
printf 'nameserver 223.5.5.5\nnameserver 119.29.29.29\n' > "$STAGE/rootfs/etc/resolv.conf"
cp "$ROOT/tools/tcpshim.c" "$STAGE/rootfs/tmp/tcpshim.c"
export PROOT_TMP_DIR=$WORK/proot-tmp
mkdir -p "$PROOT_TMP_DIR"
proot -0 -r "$STAGE/rootfs" -b /dev -b /proc -b /sys -w /root \
  /usr/bin/env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
  HOME=/root DEBIAN_FRONTEND=noninteractive TZ=Asia/Shanghai \
  /bin/bash -c '
    set -e
    apt-get -o Acquire::AllowInsecureRepositories=true update -qq
    apt-get install -y --allow-unauthenticated -qq ca-certificates tzdata gcc libc6-dev libicu74
    cat /usr/share/ca-certificates/mozilla/*.crt > /etc/ssl/certs/ca-certificates.crt
    ln -sf /usr/share/zoneinfo/Asia/Shanghai /etc/localtime
    echo Asia/Shanghai > /etc/timezone
    gcc -shared -fPIC -O2 -o /opt/tcpshim.so /tmp/tcpshim.c -ldl
    rm -f /tmp/tcpshim.c
    echo "tcpshim.so: $(stat -c %s /opt/tcpshim.so) bytes"
  '

echo "== 6/7 放入 Fantnel 并瘦身"
mkdir -p "$STAGE/rootfs/root"
tmpzip=$WORK/fantnel.zip
cp "$FANTNEL_ZIP" "$tmpzip"
rm -rf "$WORK/fantnel-x"; mkdir -p "$WORK/fantnel-x"
( cd "$WORK/fantnel-x" && unzip -oq "$tmpzip" )
cp -r "$WORK/fantnel-x/fantnel" "$STAGE/rootfs/root/fantnel"
cp "$WORK/fantnel-x/fantnel.sh" "$STAGE/rootfs/root/fantnel.sh" 2>/dev/null || true

# 清缓存 / 去掉编译期工具（保留 /opt/tcpshim.so）
rm -rf "$STAGE/rootfs/var/cache/apt/archives"/* \
       "$STAGE/rootfs/var/lib/apt/lists"/* \
       "$STAGE/rootfs/var/log"/* "$STAGE/rootfs/tmp"/*
rm -rf "$STAGE/rootfs/usr/lib/gcc" "$STAGE/rootfs/usr/libexec/gcc" \
       "$STAGE/rootfs/usr/include" "$STAGE/rootfs/usr/share/doc" "$STAGE/rootfs/usr/share/man"
rm -f  "$STAGE/rootfs"/usr/lib/aarch64-linux-gnu/lib{asan,tsan,hwasan,lsan,ubsan}* \
       "$STAGE/rootfs"/usr/lib/aarch64-linux-gnu/libc.a

echo "== 7/7 打包 bootstrap.dat"
mkdir -p "$(dirname "$DEST")"
ONLY=rootfs,bin,libexec node "$ROOT/tools/mktar.mjs" "$STAGE" "$DEST" 6
ls -lh "$DEST"
echo "完成。接下来：./gradlew assembleDebug 或 Android Studio 打开本仓库。"
