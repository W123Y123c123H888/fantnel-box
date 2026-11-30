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
