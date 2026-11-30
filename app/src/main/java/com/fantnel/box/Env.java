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

import java.io.File;

/** 应用内的路径约定。 */
public final class Env {

    public final File files;   // /data/data/<pkg>/files
    public final File linux;   // files/linux
    public final File rootfs;  // files/linux/rootfs   (Ubuntu 24.04 arm64)
    public final File bin;     // files/linux/bin
    public final File proot;   // files/linux/bin/proot
    public final File tmp;     // files/linux/tmp
    public final File stubDir; // files/linux/stub
    public final File stub;    // files/linux/stub/proc_net_tcp  (固定的 tcp 快照)
    public final File marker;  // files/linux/.bootstrap-ok
    public final File logs;    // files/linux/logs

    /** 容器内路径。 */
    public static final String C_FANTNEL = "/root/fantnel";
    public static final String C_HOME = "/root";
    public static final String C_DOTNET = "/opt/dotnet";
    public static final String C_SNAPSHOT = "/root/.fantnel_tcp_snapshot";
    public static final String C_SHIM = "/opt/tcpshim.so";
    public static final String C_PATH = "/opt/dotnet:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin";

    public Env(File filesDir) {
        files = filesDir;
        linux = new File(files, "linux");
        rootfs = new File(linux, "rootfs");
        bin = new File(linux, "bin");
        proot = new File(bin, "proot");
        tmp = new File(linux, "tmp");
        stubDir = new File(linux, "stub");
        stub = new File(stubDir, "proc_net_tcp");
        marker = new File(linux, ".bootstrap-ok");
        logs = new File(linux, "logs");
    }
}
