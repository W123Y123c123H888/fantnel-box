/*
 * Fantnel Box — Android 外壳（内嵌 proot Linux 环境 + 终端 + Web 控制台）
 * Copyright (C) 2026 Fantnel Box contributors
 *
 * 本程序是自由软件：你可以依照 GNU 通用公共许可证（GPL）第 3 版，
 * 或（由你选择）任何更新版本重新发布和/或修改它。
 * 本程序按“希望有用”发布，但不提供任何担保。
 * 详见项目根目录的 LICENSE。
 */
package com.fantnel.box;

import android.content.Context;
import android.content.res.AssetManager;
import android.system.Os;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** 首次启动时把 assets/bootstrap.tar.gz 展开成完整的 Linux 运行环境。 */
public final class Boot {

    public static final int VERSION = 2;   // 资源包版本：升级后强制重新解压
    public static final String ASSET = "bootstrap.dat";   // gzip 压缩的 tar（避免 aapt 对 .gz 的特殊处理）
    public static final String HEADER =
            "  sl  local_address rem_address   st tx_queue rx_queue tr tm->when retrnsmt   uid  timeout inode\n";

    private Boot() {}

    public static boolean ready(Env e) {
        String tag = "";
        try { if (e.marker.isFile()) tag = readText(e.marker).trim(); } catch (Throwable ignored) {}
        return tag.equals("v" + VERSION)
                && e.proot.isFile()
                && new File(e.rootfs, "usr/bin/bash").isFile()
                && new File(e.rootfs, "opt/dotnet/dotnet").isFile();
    }

    public interface Progress { void onProgress(float ratio, String entry); }

    public static void install(Context ctx, Env e, final Progress p) throws IOException {
        e.linux.mkdirs();
        e.tmp.mkdirs();
        e.bin.mkdirs();
        e.logs.mkdirs();
        e.stubDir.mkdirs();

        if (e.rootfs.exists()) deleteTree(e.rootfs);
        e.rootfs.mkdirs();

        AssetManager am = ctx.getAssets();
        long total = 0;
        try (android.content.res.AssetFileDescriptor afd = am.openFd(ASSET)) {
            total = afd.getLength();
        } catch (Throwable ignored) {
            try (InputStream in = am.open(ASSET)) {
                byte[] b = new byte[64 * 1024];
                int n;
                while ((n = in.read(b)) > 0) total += n;
            }
        }

        final long size = total;
        final long[] read = {0};
        InputStream counting = new java.io.FilterInputStream(am.open(ASSET)) {
            @Override public int read() throws IOException {
                int b = super.read();
                if (b >= 0) { read[0]++; }
                return b;
            }
            @Override public int read(byte[] b, int off, int len) throws IOException {
                int n = super.read(b, off, len);
                if (n > 0) read[0] += n;
                return n;
            }
        };
        TarGz.extract(counting, e.linux, size, (name, r, t) -> {
            if (p != null) p.onProgress(size <= 0 ? 0f : Math.min(0.99f, read[0] / (float) size), name);
        });

        chmod(e.proot, 0755);
        ensureStub(e);
        writeText(e.marker, "v" + VERSION + "\n");
        if (p != null) p.onProgress(1f, "完成");
    }

    /** 若已存在则保留；否则用当前 /proc/net/tcp 生成一份固定快照。 */
    public static void ensureStub(Env e) {
        try {
            if (e.stub.isFile() && e.stub.length() > 0) return;
            e.stubDir.mkdirs();
            String content = null;
            try {
                content = readText(new File("/proc/net/tcp"));
            } catch (Throwable ignored) {}
            if (content == null || content.trim().isEmpty()) content = HEADER;
            if (!content.endsWith("\n")) content += "\n";
            writeText(e.stub, content);
            chmod(e.stub, 0644);
        } catch (Throwable ignored) {}
    }

    public static void chmod(File f, int mode) {
        try { Os.chmod(f.getAbsolutePath(), mode); } catch (Throwable ignored) {}
    }

    public static String readText(File f) throws IOException {
        try (InputStream in = new java.io.FileInputStream(f)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return new String(bo.toByteArray(), "UTF-8");
        }
    }

    public static void writeText(File f, String s) throws IOException {
        File p = f.getParentFile();
        if (p != null) p.mkdirs();
        try (FileOutputStream fo = new FileOutputStream(f)) {
            fo.write(s.getBytes("UTF-8"));
        }
    }

    public static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteTree(k);
        }
        f.delete();
    }
}
