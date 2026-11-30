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

import android.system.Os;
import android.system.OsConstants;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/**
 * 极简 tar 解包器（支持 ustar / GNU 长文件名 / pax 头 / 符号链接 / 硬链接）。
 * 用 java.util.zip.GZIPInputStream 解 gz，用 android.system.Os 建符号链接与设置权限。
 */
public final class TarGz {

    public interface Progress {
        /** @param read 已读取的 tar 流量（约等于解压后字节数） */
        void onProgress(String currentEntry, long read, long tarBytes);
    }

    private TarGz() {}

    public static void extract(File tarGz, File dest, long tarBytes, Progress cb) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(tarGz), 1 << 20)) {
            extract(in, dest, tarBytes, cb);
        }
    }

    public static void extract(InputStream src, File dest, long tarBytes, Progress cb) throws IOException {
        dest.mkdirs();
        java.io.PushbackInputStream pb = new java.io.PushbackInputStream(
                new BufferedInputStream(src, 1 << 20), 2);
        int b0 = pb.read(), b1 = pb.read();
        boolean gzipped = (b0 == 0x1f && b1 == 0x8b);
        // 必须把这两个字节推回去，否则 GZIPInputStream 读到的不是 gzip 头
        if (b1 >= 0) pb.unread(b1);
        if (b0 >= 0) pb.unread(b0);
        InputStream in = gzipped ? new GZIPInputStream(pb, 1 << 20) : pb;
        try {
            extractStream(in, dest, tarBytes, cb);
        } finally {
            try { in.close(); } catch (IOException ignored) {}
        }
    }

    private static void extractStream(InputStream in, File dest, long tarBytes,
                                      Progress cb) throws IOException {
        byte[] hdr = new byte[512];
        String pendingName = null;
        String pendingLink = null;
        long gzRead = 0;
        byte[] buf = new byte[128 * 1024];

        while (true) {
            if (!readFully(in, hdr, 0, 512)) break;
            if (isZero(hdr)) break;                       // 结束块
            String name = cstr(hdr, 0, 100);
            long size = octal(hdr, 124, 12);
            long mode = octal(hdr, 100, 8);
            char type = (char) (hdr[156] & 0xff);
            String link = cstr(hdr, 157, 100);
            String prefix = cstr(hdr, 345, 155);
            if (!prefix.isEmpty() && type != 'L' && type != 'K') name = prefix + "/" + name;

            if (type == 'L') {                            // GNU 长文件名
                pendingName = readString(in, size);
                continue;
            }
            if (type == 'K') {                            // GNU 长链接名
                pendingLink = readString(in, size);
                continue;
            }
            if (type == 'x' || type == 'g') {             // pax 扩展头
                String pax = readString(in, size);
                for (String line : pax.split("\n")) {
                    int eq = line.indexOf('=');
                    if (eq < 0) continue;
                    int sp = line.lastIndexOf(' ', eq);
                    if (sp < 0) continue;
                    String k = line.substring(sp + 1, eq);
                    String v = line.substring(eq + 1);
                    if ("path".equals(k)) pendingName = v;
                    else if ("linkpath".equals(k)) pendingLink = v;
                }
                continue;
            }

            if (pendingName != null) { name = pendingName; pendingName = null; }
            if (pendingLink != null) { link = pendingLink; pendingLink = null; }

            if (name.startsWith("./")) name = name.substring(2);
            if (name.equals(".") || name.isEmpty()) { skip(in, size); continue; }

            File out = new File(dest, name);

            if (type == '5' || name.endsWith("/")) {
                out.mkdirs();
                chmod(out, mode | 0111);
                skip(in, size);
            } else if (type == '2') {                     // symlink
                mkParents(out);
                deleteIfExists(out);
                try {
                    Os.symlink(link, out.getAbsolutePath());
                } catch (Exception e) {
                    // 个别文件系统不允许，退化为空文件，避免整个引导失败
                    try { out.createNewFile(); } catch (IOException ignored) {}
                }
                skip(in, size);
            } else if (type == '1') {                     // hardlink
                mkParents(out);
                deleteIfExists(out);
                File target = new File(dest, link);
                try {
                    Os.link(target.getAbsolutePath(), out.getAbsolutePath());
                } catch (Exception e) {
                    copy(target, out);
                }
                skip(in, size);
            } else if (type == '0' || type == 0) {        // regular
                mkParents(out);
                deleteIfExists(out);
                try (FileOutputStream fo = new FileOutputStream(out, false)) {
                    long left = size;
                    while (left > 0) {
                        int n = in.read(buf, 0, (int) Math.min(buf.length, left));
                        if (n < 0) break;
                        fo.write(buf, 0, n);
                        left -= n;
                        gzRead += n;
                        if (cb != null) cb.onProgress(name, gzRead, tarBytes);
                    }
                }
                long pad = (512 - (size % 512)) % 512;
                skip(in, pad);
                chmod(out, mode);
            } else {
                skip(in, size);
                if (cb != null) cb.onProgress(name, gzRead, tarBytes);
            }
        }
    }

    private static void mkParents(File f) {
        File p = f.getParentFile();
        if (p != null && !p.exists()) {
            p.mkdirs();
            chmod(p, 0755);
        }
    }

    private static void deleteIfExists(File f) {
        if (f.exists() || isSymlink(f)) {
            try { f.delete(); } catch (Exception ignored) {}
        }
    }

    private static boolean isSymlink(File f) {
        try {
            return Os.lstat(f.getAbsolutePath()).st_mode != 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static void chmod(File f, long mode) {
        try {
            Os.chmod(f.getAbsolutePath(), (int) (mode & 07777));
        } catch (Exception ignored) {}
    }

    private static void copy(File from, File to) {
        try (FileInputStream fi = new FileInputStream(from);
             FileOutputStream fo = new FileOutputStream(to)) {
            byte[] b = new byte[64 * 1024];
            int n;
            while ((n = fi.read(b)) > 0) fo.write(b, 0, n);
        } catch (IOException ignored) {}
    }

    private static String readString(InputStream in, long size) throws IOException {
        if (size <= 0 || size > (8L << 20)) { skip(in, size); return ""; }
        byte[] b = new byte[(int) size];
        if (!readFully(in, b, 0, b.length)) return "";
        long pad = (512 - (size % 512)) % 512;
        skip(in, pad);
        String s = new String(b, "UTF-8");
        int z = s.indexOf('\0');
        return z >= 0 ? s.substring(0, z) : s;
    }

    private static void skip(InputStream in, long n) throws IOException {
        byte[] b = new byte[8192];
        long left = n;
        while (left > 0) {
            int r = in.read(b, 0, (int) Math.min(b.length, left));
            if (r < 0) return;
            left -= r;
        }
    }

    private static boolean readFully(InputStream in, byte[] b, int off, int len) throws IOException {
        int got = 0;
        while (got < len) {
            int n = in.read(b, off + got, len - got);
            if (n < 0) return false;
            got += n;
        }
        return true;
    }

    private static String cstr(byte[] b, int off, int len) {
        int end = off;
        while (end < off + len && b[end] != 0) end++;
        return new String(b, off, end - off);
    }

    private static long octal(byte[] b, int off, int len) {
        long v = 0;
        boolean any = false;
        for (int i = off; i < off + len; i++) {
            int c = b[i];
            if (c == 0 || c == ' ') { if (any) break; else continue; }
            if (c < '0' || c > '7') continue;
            v = (v << 3) + (c - '0');
            any = true;
        }
        return v;
    }

    private static boolean isZero(byte[] b) {
        for (byte x : b) if (x != 0) return false;
        return true;
    }
}
