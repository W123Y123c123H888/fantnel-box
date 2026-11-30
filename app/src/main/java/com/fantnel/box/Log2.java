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

import android.util.Log;
import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 同时写 logcat 与 files/linux/logs/app.log，方便在没有 GUI 时排查。 */
public final class Log2 {
    private static File file;
    private static final SimpleDateFormat FMT = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);

    public static synchronized void init(File logsDir) {
        if (logsDir != null) {
            logsDir.mkdirs();
            file = new File(logsDir, "app.log");
        }
    }

    public static void i(String tag, String msg) {
        Log.i("FantnelBox", tag + ": " + msg);
        write("I", tag, msg);
    }

    public static void e(String tag, String msg) {
        Log.e("FantnelBox", tag + ": " + msg);
        write("E", tag, msg);
    }

    public static void e(String tag, String msg, Throwable t) {
        Log.e("FantnelBox", tag + ": " + msg, t);
        write("E", tag, msg + "\n" + Log.getStackTraceString(t));
    }

    private static void write(String level, String tag, String msg) {
        if (file == null) return;
        try (FileWriter w = new FileWriter(file, true)) {
            w.write(FMT.format(new Date()));
            w.write(' ');
            w.write(level);
            w.write('/');
            w.write(tag);
            w.write(": ");
            w.write(msg);
            w.write('\n');
        } catch (Throwable ignored) {}
    }
}
