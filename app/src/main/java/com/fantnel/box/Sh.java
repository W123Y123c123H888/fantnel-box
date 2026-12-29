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

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** 进程执行 + 输出流式读取 + 进程树清理。 */
public final class Sh {

    public interface Sink {
        void onLine(String line);
        void onExit(int code);
    }

    private final List<Process> alive = new ArrayList<>();

    public Process run(Env env, String[] cmd, String[] envp, File cwd, final Sink sink) {
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            if (cwd != null) pb.directory(cwd);
            if (envp != null) {
                pb.environment().clear();
                for (String kv : envp) {
                    int i = kv.indexOf('=');
                    if (i > 0) pb.environment().put(kv.substring(0, i), kv.substring(i + 1));
                }
            }
            pb.environment().put("PROOT_TMP_DIR", env.tmp.getAbsolutePath());
            pb.environment().put("PROOT_NO_SECCOMP", "1");
            pb.environment().remove("LD_PRELOAD");
            pb.environment().put("TMPDIR", env.tmp.getAbsolutePath());
            pb.environment().put("LD_LIBRARY_PATH", env.bin.getAbsolutePath());
            pb.environment().put("PROOT_LOADER",
                    new java.io.File(env.linux, "libexec/proot/loader").getAbsolutePath());
            final Process p = pb.start();
            synchronized (alive) { alive.add(p); }

            Thread t = new Thread(() -> {
                StringBuilder sb = new StringBuilder();
                byte[] buf = new byte[8192];
                try (InputStream in = p.getInputStream()) {
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        sb.append(new String(buf, 0, n, "UTF-8"));
                        int idx;
                        while ((idx = indexOfBreak(sb)) >= 0) {
                            String line = sb.substring(0, idx);
                            char br = sb.charAt(idx);
                            sb.delete(0, idx + (br == '\r' && idx + 1 < sb.length() && sb.charAt(idx + 1) == '\n' ? 2 : 1));
                            if (sink != null) sink.onLine(line);
                        }
                        if (sb.length() > 1 << 20) sb.setLength(0);
                    }
                } catch (IOException ignored) {}
                if (sb.length() > 0 && sink != null) sink.onLine(sb.toString());
                int code = -1;
                try { code = p.waitFor(); } catch (InterruptedException ignored) {}
                synchronized (alive) { alive.remove(p); }
                if (sink != null) sink.onExit(code);
            }, "sh-reader");
            t.setDaemon(true);
            t.start();
            return p;
        } catch (Exception e) {
            if (sink != null) {
                sink.onLine("无法启动进程: " + e.getMessage());
                sink.onExit(-1);
            }
            return null;
        }
    }

    private static int indexOfBreak(StringBuilder sb) {
        for (int i = 0; i < sb.length(); i++) {
            char c = sb.charAt(i);
            if (c == '\n' || c == '\r') return i;
        }
        return -1;
    }

    public void stop(Process p) {
        if (p == null) return;
        try { p.destroy(); } catch (Throwable ignored) {}
        long pid = pidOf(p);
        if (pid > 0) {
            try { Os.kill((int) pid, OsConstants.SIGKILL); } catch (Throwable ignored) {}
        }
        Kill.byCmdline("FantNEL2.Desktop.dll");
        Kill.byCmdline("/opt/dotnet/dotnet");
        Kill.byCmdline("proot");
    }

    public void stopAll() {
        List<Process> copy;
        synchronized (alive) { copy = new ArrayList<>(alive); }
        for (Process p : copy) stop(p);
    }

    /** 通过反射拿 Process 的 pid（Android 9+ 有 Process.pid()，更早版本走反射）。 */
    public static long pidOf(Process p) {
        try {
            return (long) Process.class.getMethod("pid").invoke(p);
        } catch (Throwable ignored) {}
        try {
            java.lang.reflect.Field f = p.getClass().getDeclaredField("pid");
            f.setAccessible(true);
            return ((Number) f.get(p)).longValue();
        } catch (Throwable ignored) {}
        return -1;
    }

    public static String[] env(Env e, int memMb) {
        return env(e, memMb, false);
    }

    public static String[] env(Env e, int memMb, boolean noRoot) {
        java.util.List<String> list = new java.util.ArrayList<>();
        String[] base = new String[]{
                "PATH=" + Env.C_PATH,
                "HOME=" + Env.C_HOME,
                "TERM=xterm-256color",
                "LANG=C.UTF-8",
                "LC_ALL=C.UTF-8",
                "DOTNET_ROOT=" + Env.C_DOTNET,
                "DOTNET_CLI_TELEMETRY_OPTOUT=1",
                "DOTNET_NOLOGO=1",
                "DOTNET_GCHeapHardLimit=0x" + Integer.toHexString(memMb * 1024 * 1024),
                "DOTNET_gcServer=0",
                "FANTNEL_TCP_SNAPSHOT=" + e.stub.getAbsolutePath(),
                "FANTNEL_TCP_STUB=" + Env.C_SNAPSHOT,
                "SSL_CERT_FILE=/etc/ssl/certs/ca-certificates.crt",
                "TZ=Asia/Shanghai",
                "PS1=fantnel# ",
        };
        for (String kv : base) list.add(kv);
        if (noRoot) {
            list.add("LD_PRELOAD=" + Env.C_SHIM);
        }
        return list.toArray(new String[0]);
    }
}
