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

import android.os.Process;

import java.io.File;

/** 统计本应用 uid 下所有进程的常驻内存（KB），用于 1GB 限制与状态显示。 */
public final class Mem {

    private Mem() {}

    public static long usedKb() {
        int uid = Process.myUid();
        long total = 0;
        File[] procs = new File("/proc").listFiles();
        if (procs == null) return 0;
        for (File p : procs) {
            String name = p.getName();
            if (name.isEmpty() || !Character.isDigit(name.charAt(0))) continue;
            try {
                File statusFile = new File(p, "status");
                if (!statusFile.exists()) continue;
                String status = Boot.readText(statusFile);
                if (!uidOf(status).equals(String.valueOf(uid))) continue;
                long kb = rssOf(status);
                if (kb > 0) total += kb;
            } catch (Throwable ignored) {}
        }
        return total;
    }

    private static String uidOf(String status) {
        for (String line : status.split("\n")) {
            if (line.startsWith("Uid:")) {
                String[] parts = line.substring(4).trim().split("\\s+");
                if (parts.length > 0) return parts[0];
            }
        }
        return "-1";
    }

    private static long rssOf(String status) {
        for (String line : status.split("\n")) {
            if (line.startsWith("VmRSS:")) {
                String[] parts = line.substring(6).trim().split("\\s+");
                if (parts.length > 0) {
                    try { return Long.parseLong(parts[0]); } catch (NumberFormatException ignored) {}
                }
            }
        }
        return 0;
    }
}
