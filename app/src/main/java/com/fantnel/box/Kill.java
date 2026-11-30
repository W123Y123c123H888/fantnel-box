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
import android.system.Os;
import android.system.OsConstants;

import java.io.File;

/** 通过 /proc 扫描杀掉本应用 uid 下的目标进程（proot / dotnet 等）。 */
public final class Kill {

    private Kill() {}

    public static int byCmdline(String needle) {
        int uid = Process.myUid();
        int n = 0;
        File[] procs = new File("/proc").listFiles();
        if (procs == null) return 0;
        for (File p : procs) {
            String name = p.getName();
            if (name.isEmpty() || !Character.isDigit(name.charAt(0))) continue;
            try {
                String status = Boot.readText(new File(p, "status"));
                if (!uidLine(status).equals(String.valueOf(uid))) continue;
                String cmd = Boot.readText(new File(p, "cmdline")).replace('\0', ' ');
                if (!cmd.contains(needle)) continue;
                int pid = Integer.parseInt(name);
                if (pid == Process.myPid()) continue;
                Os.kill(pid, OsConstants.SIGKILL);
                n++;
            } catch (Throwable ignored) {}
        }
        return n;
    }

    /** status 里第一行 "Uid:" 的第一个值。 */
    private static String uidLine(String status) {
        for (String line : status.split("\n")) {
            if (line.startsWith("Uid:")) {
                String[] parts = line.substring(4).trim().split("\\s+");
                if (parts.length > 0) return parts[0];
            }
        }
        return "-1";
    }
}
