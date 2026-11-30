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

import java.io.InputStream;
import java.util.concurrent.TimeUnit;

/**
 * 检测“宿主机的 su”（Android 系统的 root）。
 * 有 root：Fantnel 以真实 root 身份在容器里运行，/proc/net/tcp 走真实数据。
 * 无 root：容器内的 /proc/net/tcp 被绑定到固定快照文件。
 */
public final class Su {

    private static Boolean cached;

    private Su() {}

    public static synchronized boolean available() {
        if (cached != null) return cached;
        boolean ok = false;
        Process p = null;
        try {
            p = new ProcessBuilder("/system/bin/sh", "-c", "su -c id 2>/dev/null").start();
            final StringBuilder sb = new StringBuilder();
            final Process fp = p;
            Thread t = new Thread(() -> {
                try (InputStream in = fp.getInputStream()) {
                    byte[] b = new byte[512];
                    int n;
                    while ((n = in.read(b)) > 0) sb.append(new String(b, 0, n, "UTF-8"));
                } catch (Exception ignored) {}
            });
            t.setDaemon(true);
            t.start();
            p.waitFor(2500, TimeUnit.MILLISECONDS);
            t.join(600);
            ok = sb.toString().contains("uid=0");
        } catch (Throwable ignored) {
        } finally {
            if (p != null) try { p.destroy(); } catch (Throwable ignored) {}
        }
        cached = ok;
        return ok;
    }

    /** 以 root 身份执行一条命令（用于停掉 root 模式的进程）。 */
    public static void rootExec(String cmd) {
        try {
            Process p = new ProcessBuilder("/system/bin/sh", "-c",
                    "su -c '" + cmd.replace("'", "'\\''") + "'").start();
            p.waitFor(4000, TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {}
    }
}
