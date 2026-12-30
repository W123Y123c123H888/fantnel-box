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

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class Main extends Activity {

    private Env env;
    private final Sh sh = new Sh();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences cfg;

    private LinearLayout col;
    private TermView term;
    private WebView web;
    private FrameLayout webWrap;
    private TextView tabTerm, tabWeb;
    private BarView webBar;
    private LinearLayout termCard;
    private View chipsRow, inputRow;
    private volatile boolean portOpen;
    private Thread portWatcher;
    private int watchGen;
    private boolean consoleOn;
    private boolean autoConsoleDone;
    private static final int WEB_PORT = 13521;
    /** 探测与访问统一使用这个地址：localhost 覆盖 IPv4/IPv6 loopback */
    private static final String WEB_URL = "http://localhost:13521/index.html#/";
    private EditText input;
    private TextView statusText;
    private TextView memValue;
    private View statusDot;
    private BarView memBar;
    private TextView startBtn, stopBtn, restartBtn, clearBtn;

    private FrameLayout overlay;
    private TextView overlaySub, overlayPct;
    private BarView overlayBar;

    private Process fantnel;
    private volatile boolean running;
    private volatile boolean booted;
    private volatile String currentEntry = "";

    private boolean root;
    private TextView subTitle;
    private float lastPosted = -1f;

    private int memLimit = 1024;
    private boolean tcpStub = true;
    private boolean autoRun = true;
    private boolean warnedMem;
    private View.OnClickListener pendingRetry;

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        env = new Env(getFilesDir());
        Log2.init(env.logs);
        cfg = getSharedPreferences("cfg", MODE_PRIVATE);
        memLimit = cfg.getInt("mem", 1024);
        tcpStub = cfg.getBoolean("tcp", true);
        autoRun = cfg.getBoolean("auto", true);

        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Ui.BG);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);

        buildUi();
        new Thread(() -> {
            root = Su.available();
            ui.post(this::refreshMode);
        }, "su-detect").start();
        new Thread(this::boot, "bootstrap").start();
        ui.postDelayed(memTick, 1200);
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacks(memTick);
        try {
            if (web != null) {
                web.loadUrl("about:blank");
                web.destroy();
                web = null;
            }
        } catch (Throwable ignored) {}
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (consoleOn) {
            showTerminal();
            return;
        }
        super.onBackPressed();
    }

    // ---------------------------------------------------------------- ui build

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.addView(new GlowView(this), match());

        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        final int hPad = Ui.dp(this, 18);
        final int tPad = Ui.dp(this, 8);
        final int bPad = Ui.dp(this, 10);
        col.setPadding(hPad, tPad, hPad, bPad);
        root.addView(col, match());

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            col.setPadding(hPad, tPad + top, hPad, bPad + bottom);
            return insets;
        });

        col.addView(buildHeader(), wrap());
        col.addView(buildMemCard(), wrap());
        col.addView(buildTermCard(), weight());
        chipsRow = buildChips();
        col.addView(chipsRow, wrap());
        inputRow = buildInput();
        col.addView(inputRow, wrap());
        col.addView(buildActions(), wrap());

        buildOverlay(root);
        setContentView(root);

        append("");
        append("  \u001B[38;5;49m●\u001B[0m  Fantnel Box  ·  Ubuntu 24.04  ·  .NET SDK 10");
        append("  等宽终端 / 内置 proot 用户态 / 无需 root");
        append("");
    }

    private View buildHeader() {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 14));

        FrameLayout logo = new FrameLayout(this);
        logo.setBackground(Ui.gradientH(0xFF5BF0C4, 0xFF8B7CFF, 14, this));
        TextView lf = Ui.text(this, "F", 20, 0xFF04140F, true);
        lf.setGravity(Gravity.CENTER);
        logo.addView(lf, match());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46));
        row.addView(logo, lp);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = Ui.dp(this, 12);
        TextView t1 = Ui.text(this, "Fantnel Box", 20, Ui.TEXT, true);
        t1.setLetterSpacing(0.03f);
        subTitle = Ui.mono(this, "LINUX · .NET 10 · ARM64", 9, Ui.TEXT3);
        TextView t2 = subTitle;
        t2.setLetterSpacing(0.12f);
        t2.setPadding(0, Ui.dp(this, 4), 0, 0);
        titles.addView(t1);
        titles.addView(t2);
        row.addView(titles, tlp);

        LinearLayout pill = Ui.row(this);
        pill.setBackground(Ui.ripple(Ui.stroke(0x14FFFFFF, 0x1FFFFFFF, 100, this), 0x33FFFFFF));
        pill.setPadding(Ui.dp(this, 11), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        statusDot = new View(this);
        statusDot.setBackground(Ui.solid(Ui.TEXT3, 100, this));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 7), Ui.dp(this, 7));
        dlp.rightMargin = Ui.dp(this, 7);
        pill.addView(statusDot, dlp);
        statusText = Ui.text(this, "初始化", 11, Ui.TEXT2, true);
        pill.addView(statusText);
        row.addView(pill);
        return row;
    }

    private View buildMemCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this));
        card.setPadding(Ui.dp(this, 15), Ui.dp(this, 12), Ui.dp(this, 15), Ui.dp(this, 13));

        LinearLayout line = Ui.row(this);
        TextView label = Ui.text(this, "内存占用", 10, Ui.TEXT3, true);
        label.setLetterSpacing(0.1f);
        line.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
        memValue = Ui.mono(this, "0 / " + memLimit + " MB", 11, Ui.TEXT2);
        line.addView(memValue);
        card.addView(line);

        memBar = new BarView(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 5));
        blp.topMargin = Ui.dp(this, 10);
        card.addView(memBar, blp);
        return card;
    }

    private View buildTermCard() {
        LinearLayout card = new LinearLayout(this);
        termCard = card;
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this));
        card.setPadding(Ui.dp(this, 13), Ui.dp(this, 10), Ui.dp(this, 13), Ui.dp(this, 12));
        LinearLayout.LayoutParams clp = weight();
        clp.topMargin = Ui.dp(this, 12);
        card.setLayoutParams(clp);

        LinearLayout head = Ui.row(this);
        head.addView(dot(0xFFFF6B8A));
        head.addView(dot(0xFFFFC46B));
        head.addView(dot(0xFF61E8A8));
        TextView who = Ui.mono(this, "fantnel", 9.5f, Ui.TEXT3);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0, -2, 1f);
        wlp.leftMargin = Ui.dp(this, 10);
        head.addView(who, wlp);

        tabTerm = tabLabel("终端");
        tabWeb = tabLabel("控制台");
        LinearLayout.LayoutParams tabLp = new LinearLayout.LayoutParams(-2, -2);
        tabLp.rightMargin = Ui.dp(this, 6);
        head.addView(tabTerm, tabLp);
        LinearLayout.LayoutParams tabLp2 = new LinearLayout.LayoutParams(-2, -2);
        tabLp2.rightMargin = Ui.dp(this, 2);
        head.addView(tabWeb, tabLp2);
        tabTerm.setOnClickListener(v -> showTerminal());
        tabWeb.setOnClickListener(v -> showConsole(true));

        TextView more = Ui.text(this, "⋮", 18, Ui.TEXT3, false);
        more.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 4), 0);
        more.setOnClickListener(this::showMenu);
        head.addView(more);
        card.addView(head);

        FrameLayout body = new FrameLayout(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, 0, 1f);
        blp.topMargin = Ui.dp(this, 8);
        card.addView(body, blp);

        term = new TermView(this);
        body.addView(term, match());

        webWrap = new FrameLayout(this);
        webWrap.setVisibility(View.GONE);
        body.addView(webWrap, match());

        web = new WebView(this);
        web.setBackgroundColor(Ui.BG);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setUseWideViewPort(false);
        ws.setLoadWithOverviewMode(false);
        web.setInitialScale(100);
        ws.setTextZoom(112);
        ws.setBuiltInZoomControls(false);
        ws.setDisplayZoomControls(false);
        ws.setSupportZoom(true);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int prog) {
                webBar.setRatioNow(prog / 100f);
                if (prog >= 100) webBar.postDelayed(() -> webBar.setRatioNow(0f), 260);
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                if (url != null && (url.contains("localhost:" + WEB_PORT)
                        || url.contains("127.0.0.1:" + WEB_PORT)
                        || url.contains("[::1]:" + WEB_PORT))) return false;
                openExternal(url);
                return true;
            }
        });
        webWrap.addView(web, match());

        webBar = new BarView(this);
        FrameLayout.LayoutParams wblp = new FrameLayout.LayoutParams(-1, Ui.dp(this, 2), Gravity.TOP);
        webWrap.addView(webBar, wblp);

        styleTabs();
        return card;
    }

    private TextView tabLabel(String label) {
        TextView t = Ui.text(this, label, 10.5f, Ui.TEXT3, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4));
        return t;
    }

    private void styleTabs() {
        if (tabWeb != null) tabWeb.setAlpha(portOpen || consoleOn ? 1f : 0.45f);
        tabTerm.setTextColor(consoleOn ? Ui.TEXT3 : Ui.MINT);
        tabWeb.setTextColor(consoleOn ? Ui.MINT : Ui.TEXT3);
        tabTerm.setBackground(consoleOn
                ? Ui.stroke(0x00000000, 0x00000000, 9, this)
                : Ui.stroke(0x1A5BF0C4, 0x335BF0C4, 9, this));
        tabWeb.setBackground(consoleOn
                ? Ui.stroke(0x1A5BF0C4, 0x335BF0C4, 9, this)
                : Ui.stroke(0x00000000, 0x00000000, 9, this));
    }

    private void showConsole(boolean reload) {
        if (!running) {
            toast("Fantnel 还没运行，先在终端里启动");
            return;
        }
        if (!portOpen) {
            toast("Fantnel 还在启动，端口 13521 开放后会自动打开控制台");
            new Thread(() -> {
                if (probePort()) {
                    portOpen = true;
                    ui.post(() -> showConsole(true));
                }
            }, "probe-now").start();
            return;
        }
        if (web == null || webWrap == null) return;
        consoleOn = true;
        webWrap.setVisibility(View.VISIBLE);
        term.setVisibility(View.GONE);
        // 控制台模式：收起命令行相关控件，并把卡片撑成更大的长方形
        if (chipsRow != null) chipsRow.setVisibility(View.GONE);
        if (inputRow != null) inputRow.setVisibility(View.GONE);
        if (termCard != null) termCard.setPadding(Ui.dp(this, 7), Ui.dp(this, 9), Ui.dp(this, 7), Ui.dp(this, 7));
        styleTabs();
        if (reload || web.getUrl() == null) {
            webBar.setRatioNow(0.05f);
            web.loadUrl(WEB_URL);
        }
    }

    private void showTerminal() {
        consoleOn = false;
        if (webWrap != null) webWrap.setVisibility(View.GONE);
        if (term != null) term.setVisibility(View.VISIBLE);
        if (chipsRow != null) chipsRow.setVisibility(View.VISIBLE);
        if (inputRow != null) inputRow.setVisibility(View.VISIBLE);
        if (termCard != null) termCard.setPadding(Ui.dp(this, 13), Ui.dp(this, 10), Ui.dp(this, 13), Ui.dp(this, 12));
        if (tabTerm != null) styleTabs();
    }

    // ---- 端口探测：只有 13521 真正监听后才允许打开控制台 ----
    private void startPortWatch() {
        stopPortWatch();
        portOpen = false;
        ui.post(this::styleTabs);
        final int gen = ++watchGen;
        portWatcher = new Thread(() -> {
            for (int i = 0; i < 300; i++) {
                if (gen != watchGen || !running) return;
                if (probePort()) {
                    if (gen != watchGen || !running) return;
                    portOpen = true;
                    ui.post(this::onPortOpen);
                    return;
                }
                if (!relayStarted && probeDirectV6()) {
                    ensureLoopbackRelay(WEB_PORT);
                }
                try { Thread.sleep(400); } catch (InterruptedException e) { return; }
            }
        }, "port-watch");
        portWatcher.setDaemon(true);
        portWatcher.start();
    }

    private void stopPortWatch() {
        watchGen++;
        Thread t = portWatcher;
        portWatcher = null;
        if (t != null) t.interrupt();
    }

    /** 直接请求控制台地址探测（localhost 由系统解析到可用的 loopback）。 */
    private static boolean probePort() {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(WEB_URL).openConnection();
            c.setConnectTimeout(300);
            c.setReadTimeout(600);
            c.setInstanceFollowRedirects(false);
            c.setRequestMethod("GET");
            int code = c.getResponseCode();
            return code > 0 && code < 500;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }


    // ---- 本地中继：FantNEL2 只监听 [::1]:13521，而 Android 的 localhost 只解析到 127.0.0.1 ----
    // 在 127.0.0.1:13521 监听并转发到 [::1]:<Fantnel 实际端口>，使 http://localhost:13521/ 可用。
    // 中继必须等 Fantnel 绑定端口之后再启动，否则 Fantnel 会把 13521 判为被占用而跳到 13522。
    private ServerSocket relayServer;
    private volatile boolean relayStarted;
    private volatile int relayTargetPort = WEB_PORT;
    private final List<Socket> relayClients = java.util.Collections.synchronizedList(new ArrayList<Socket>());

    /** 在 Fantnel 已监听之后调用：绑定 127.0.0.1:13521 并转发到 [::1]:targetPort。 */
    private synchronized void ensureLoopbackRelay(int targetPort) {
        if (relayStarted && relayTargetPort == targetPort) return;
        stopLoopbackRelay();
        relayTargetPort = targetPort;
        relayStarted = true;
        Thread t = new Thread(() -> {
            try {
                ServerSocket ss = new ServerSocket();
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress("127.0.0.1", WEB_PORT));
                synchronized (this) { relayServer = ss; }
                while (!ss.isClosed()) {
                    final Socket c = ss.accept();
                    relayClients.add(c);
                    Thread w = new Thread(() -> relayPipe(c), "relay-conn");
                    w.setDaemon(true);
                    w.start();
                }
            } catch (Throwable ignored) {
                // 端口已被占用（例如服务本身监听在 IPv4）则无需中继
            }
        }, "loopback-relay");
        t.setDaemon(true);
        t.start();
    }

    private synchronized void stopLoopbackRelay() {
        relayStarted = false;
        relayTargetPort = WEB_PORT;
        if (relayServer != null) {
            try { relayServer.close(); } catch (IOException ignored) {}
            relayServer = null;
        }
        synchronized (relayClients) {
            for (Socket s : relayClients) {
                try { s.close(); } catch (IOException ignored) {}
            }
            relayClients.clear();
        }
    }

    /** 从启动日志里取 "内置服务器: http://localhost:<port>/" 的实际端口。 */
    private static int parseServerPort(String line) {
        if (line == null) return 0;
        int i = line.indexOf("http://localhost:");
        if (i < 0) return 0;
        int j = i + "http://localhost:".length();
        int k = j;
        while (k < line.length() && Character.isDigit(line.charAt(k))) k++;
        if (k == j) return 0;
        try {
            int p = Integer.parseInt(line.substring(j, k));
            return (p > 0 && p < 65536) ? p : 0;
        } catch (Exception e) { return 0; }
    }

    private void relayPipe(final Socket client) {
        Socket backend = null;
        try {
            final int target = relayTargetPort;
            backend = new Socket();
            backend.connect(new InetSocketAddress(
                    InetAddress.getByAddress(new byte[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1}),
                    target), 1500);
            final Socket b = backend;
            Thread pump = new Thread(() -> copyStream(client, b), "relay-c2s");
            pump.setDaemon(true);
            pump.start();
            copyStream(b, client);
        } catch (Throwable ignored) {
        } finally {
            try { if (backend != null) backend.close(); } catch (IOException ignored) {}
            try { client.close(); } catch (IOException ignored) {}
            relayClients.remove(client);
        }
    }

    private static void copyStream(Socket from, Socket to) {
        try {
            byte[] buf = new byte[8192];
            InputStream in = from.getInputStream();
            OutputStream out = to.getOutputStream();
            int n;
            while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); out.flush(); }
            try { to.shutdownOutput(); } catch (IOException ignored) {}
        } catch (Throwable ignored) {}
    }

    /** 兜底：日志没解析到端口时，直接看 [::1]:13521 是否已响应，以启动中继。 */
    private static boolean probeDirectV6() {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("http://[::1]:13521/index.html").openConnection();
            c.setConnectTimeout(300);
            c.setReadTimeout(600);
            c.setInstanceFollowRedirects(false);
            c.setRequestMethod("GET");
            int code = c.getResponseCode();
            return code > 0 && code < 500;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private void onPortOpen() {
        styleTabs();
        append("# 端口 13521 已开放，控制台可用");
        Log2.i("Run", "port 13521 open");
        maybeAutoConsole();
    }

    /** 启动成功后自动切到控制台一次。 */
    private void maybeAutoConsole() {
        if (autoConsoleDone || !running || consoleOn || !portOpen) return;
        autoConsoleDone = true;
        if (!cfg.getBoolean("autoConsole", true)) return;
        showConsole(true);
    }

    private View dot(int color) {
        View v = new View(this);
        v.setBackground(Ui.solid(color, 100, this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 6), Ui.dp(this, 6));
        lp.rightMargin = Ui.dp(this, 5);
        v.setLayoutParams(lp);
        return v;
    }

    private View buildChips() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 10), 0, 0);

        row.addView(chip("dotnet --info", () -> submit("dotnet --info")));
        row.addView(chip("ls -la /root", () -> submit("ls -la /root")));
        row.addView(chip("cat /proc/net/tcp", () -> submit("cat /proc/net/tcp | head -5")));
        row.addView(chip("df -h", () -> submit("df -h")));
        row.addView(chip("apt update", () -> submit("apt-get update -qq")));
        row.addView(chip("open web", () -> openWeb()));
        hs.addView(row);
        return hs;
    }

    private View chip(String label, Runnable r) {
        TextView t = Ui.mono(this, label, 10.5f, Ui.TEXT2);
        t.setBackground(Ui.ripple(Ui.stroke(0x0AFFFFFF, 0x1AFFFFFF, 11, this), 0x33FFFFFF));
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Ui.dp(this, 8);
        t.setLayoutParams(lp);
        t.setOnClickListener(v -> r.run());
        return t;
    }

    private View buildInput() {
        LinearLayout row = Ui.row(this);
        row.setBackground(Ui.stroke(0x0FFFFFFF, 0x1FFFFFFF, 16, this));
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 2), Ui.dp(this, 5), Ui.dp(this, 2));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 50));
        rlp.topMargin = Ui.dp(this, 10);
        row.setLayoutParams(rlp);

        TextView prompt = Ui.mono(this, "❯", 15, Ui.MINT);
        prompt.setPadding(0, 0, Ui.dp(this, 9), 0);
        row.addView(prompt);

        input = new EditText(this);
        input.setBackground(null);
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.TEXT3);
        input.setHint("输入命令…");
        input.setTextSize(12.5f);
        input.setTypeface(Typeface.MONOSPACE);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, -1, 1f);
        row.addView(input, ilp);
        input.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                send();
                return true;
            }
            return false;
        });

        FrameLayout send = new FrameLayout(this);
        send.setBackground(Ui.ripple(Ui.gradient(0xFF6BF3C9, 0xFF8B7CFF, 100, this), 0x66FFFFFF));
        ImageView arrow = new ImageView(this);
        arrow.setImageDrawable(new ArrowDrawable(0xFF04140F, Ui.dp(this, 36)));
        arrow.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        send.addView(arrow, match());
        send.setOnClickListener(v -> send());
        row.addView(send, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));
        return row;
    }

    private View buildActions() {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 10), 0, 0);

        startBtn = actionBtn("启 动", 0xFF04140F, Ui.gradientH(0xFF5BF0C4, 0xFF8BE0A0, 13, this));
        stopBtn = actionBtn("停 止", Ui.RED, Ui.stroke(0x0DFFFFFF, Ui.alpha(Ui.RED, 0.30f), 13, this));
        restartBtn = actionBtn("重 启", Ui.TEXT, Ui.stroke(0x0DFFFFFF, 0x1AFFFFFF, 13, this));
        clearBtn = actionBtn("清 屏", Ui.TEXT2, Ui.stroke(0x0AFFFFFF, 0x14FFFFFF, 13, this));

        startBtn.setOnClickListener(v -> startFantnel());
        stopBtn.setOnClickListener(v -> stopFantnel());
        restartBtn.setOnClickListener(v -> { stopFantnel(); ui.postDelayed(this::startFantnel, 900); });
        clearBtn.setOnClickListener(v -> term.clear());

        row.addView(startBtn);
        row.addView(stopBtn);
        row.addView(restartBtn);
        row.addView(clearBtn);
        return row;
    }

    private TextView actionBtn(String label, int fg, Drawable bg) {
        TextView t = Ui.text(this, label, 12.5f, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setLetterSpacing(0.04f);
        t.setBackground(Ui.ripple(bg, 0x44FFFFFF));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1f);
        lp.leftMargin = Ui.dp(this, 3);
        lp.rightMargin = Ui.dp(this, 3);
        t.setLayoutParams(lp);
        return t;
    }

    private void buildOverlay(FrameLayout root) {
        overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0xFF05070D);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(Ui.dp(this, 40), 0, Ui.dp(this, 40), 0);

        FrameLayout logo = new FrameLayout(this);
        logo.setBackground(Ui.gradient(0xFF5BF0C4, 0xFF8B7CFF, 26, this));
        TextView lf = Ui.text(this, "F", 34, 0xFF04140F, true);
        lf.setGravity(Gravity.CENTER);
        logo.addView(lf, match());
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(Ui.dp(this, 84), Ui.dp(this, 84));
        llp.bottomMargin = Ui.dp(this, 26);
        box.addView(logo, llp);

        TextView title = Ui.text(this, "正在部署运行环境", 17, Ui.TEXT, true);
        box.addView(title);

        overlaySub = Ui.mono(this, "准备中…", 10, Ui.TEXT3);
        overlaySub.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 18));
        box.addView(overlaySub);

        overlayBar = new BarView(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 220), Ui.dp(this, 5));
        box.addView(overlayBar, blp);

        overlayPct = Ui.mono(this, "0%", 11, Ui.TEXT2);
        overlayPct.setPadding(0, Ui.dp(this, 12), 0, 0);
        box.addView(overlayPct);

        TextView note = Ui.text(this, "首次启动会解压 Ubuntu + .NET 10 运行环境\n约 800 MB，耗时 2–4 分钟，请保持前台", 10, Ui.TEXT3, false);
        note.setGravity(Gravity.CENTER);
        note.setLineSpacing(Ui.dp(this, 4), 1f);
        note.setPadding(0, Ui.dp(this, 26), 0, 0);
        box.addView(note);

        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        overlay.addView(box, bl);
        root.addView(overlay, match());
    }

    // ---------------------------------------------------------------- boot

    private void boot() {
        try {
            if (!Boot.ready(env)) {
                Boot.install(this, env, (ratio, entry) -> onProgress(ratio, entry));
            }
            if (!Boot.ready(env)) throw new IllegalStateException("引导文件不完整");
            ui.post(() -> {
                booted = true;
                hideOverlay();
                append("  \u001B[38;5;49m✓\u001B[0m 运行环境就绪  ·  " + relSize());
                if (autoRun) startFantnel();
            });
        } catch (Throwable t) {
            ui.post(() -> bootFailed(t));
        }
    }

    private String relSize() {
        long kb = 0;
        File[] kids = env.rootfs.listFiles();
        if (kids != null) {
            for (File k : kids) kb += dirKb(k);
        }
        return (kb / 1024 / 1024) + " MB";
    }

    private long dirKb(File f) {
        if (f == null) return 0;
        if (f.isFile()) return f.length() / 1024;
        long s = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) s += dirKb(k);
        return s;
    }

    private void hideOverlay() {
        overlay.animate().alpha(0f).setDuration(320).withEndAction(() -> overlay.setVisibility(View.GONE)).start();
    }

    private void bootFailed(Throwable t) {
        overlaySub.setText("部署失败：" + t.getClass().getSimpleName());
        overlayPct.setText(String.valueOf(t.getMessage()));
        status("失败", Ui.RED);
        append("✗ 部署失败: " + t);
        pendingRetry = v -> {
            overlay.setAlpha(1f);
            overlay.setVisibility(View.VISIBLE);
            new Thread(this::boot, "retry").start();
        };
    }

    /** 由 overlay 显示进度（供 Boot 调用）。 */
    void onProgress(final float p, final String entry) {
        if (p - lastPosted < 0.003f && p < 1f) return;
        lastPosted = p;
        ui.post(() -> {
            overlayBar.setRatio(p);
            overlayPct.setText(Math.round(p * 100) + "%  ·  " + trim(entry, 34));
        });
    }

    private static String trim(String s, int n) {
        if (s == null) return "";
        String t = s.replace("./", "");
        return t.length() <= n ? t : "…" + t.substring(t.length() - n);
    }

    // ---------------------------------------------------------------- run

    private void startFantnel() {
        if (running) return;
        if (!Boot.ready(env)) {
            toast("运行环境未就绪");
            return;
        }
        Boot.ensureStub(env);
        append("");
        append("❯ bash /root/fantnel.sh");
        status("启动中", Ui.AMBER);
        autoConsoleDone = false;
        portOpen = false;
        setRunning(true);
        startPortWatch();

        Sh.Sink sink = new Sh.Sink() {
            @Override public void onLine(String line) {
                ui.post(() -> append(line));
                if (!relayStarted) {
                    int p = parseServerPort(line);
                    if (p > 0) ensureLoopbackRelay(p);
                }
            }
            @Override public void onExit(int code) {
                ui.post(() -> {
                    portOpen = false;
                    stopPortWatch();
                    stopLoopbackRelay();
                    styleTabs();
                    setRunning(false);
                    append("");
                    append("—— Fantnel 已退出 (code " + code + ") ——");
                });
            }
        };

        String[] cmd = launchCmd();
        if (root) {
            File script = writeLaunchScript(cmd);
            fantnel = sh.run(env, new String[]{"/system/bin/sh", "-c",
                    "exec su -c 'sh " + script.getAbsolutePath() + "'"}, null, env.files, sink);
        } else {
            fantnel = sh.run(env, cmd, Sh.env(env, memLimit, tcpStub && !root), env.files, sink);
        }
    }

    /** root 模式下把整条启动命令写成脚本，再交给 su 执行，避免多层引号转义。 */
    private File writeLaunchScript(String[] cmd) {
        File script = new File(env.linux, "launch.sh");
        StringBuilder sb = new StringBuilder("#!/system/bin/sh\n");
        sb.append("export PROOT_TMP_DIR=").append(env.tmp.getAbsolutePath()).append("\n");
        sb.append("export PROOT_NO_SECCOMP=1\n");
        sb.append("export TMPDIR=").append(env.tmp.getAbsolutePath()).append("\n");
        sb.append("exec");
        for (String part : cmd) sb.append(' ').append(part);
        sb.append('\n');
        try {
            Boot.writeText(script, sb.toString());
            Boot.chmod(script, 0755);
        } catch (Throwable ignored) {}
        return script;
    }

    private void refreshMode() {
        if (subTitle != null) {
            subTitle.setText(root ? "LINUX · .NET 10 · 宿主 ROOT" : "LINUX · .NET 10 · 无 ROOT");
            subTitle.setTextColor(root ? Ui.MINT : Ui.TEXT3);
        }
        if (booted) append(root
                ? "  su 可用：以宿主 root 运行，/proc/net/tcp 使用真实数据"
                : "  未检测到 su：容器内 /proc/net/tcp 指向固定快照");
    }

    /** 只把关键日志落盘，避免刷屏。 */
    private static boolean interesting(String s) {
        String t = s.toLowerCase();
        return t.contains("ssl") || t.contains("登录") || t.contains("失败")
                || t.contains("成功") || t.contains("error") || t.contains("exception")
                || t.contains("listen") || t.contains("http://");
    }

    private String[] launchCmd() {
        List<String> c = new ArrayList<>();
        c.add(env.proot.getAbsolutePath());
        c.add("-0");
        c.add("-r");
        c.add(env.rootfs.getAbsolutePath());
        c.add("-b"); c.add("/dev");
        c.add("-b"); c.add("/proc");
        c.add("-b"); c.add("/sys");
        c.add("-b"); c.add("/dev/urandom:/dev/urandom");
        c.add("-b"); c.add("/dev/zero:/dev/zero");
        // 快照文件始终挂进容器；无 root 时再由 LD_PRELOAD 把 /proc/net/tcp 指过去
        c.add("-b");
        c.add(env.stub.getAbsolutePath() + ":" + Env.C_SNAPSHOT);
        c.add("-w");
        c.add(Env.C_HOME);
        c.add("/usr/bin/env");
        c.add("-i");
        for (String kv : Sh.env(env, memLimit, tcpStub && !root)) c.add(kv);
        c.add("/bin/bash");
        c.add("-lc");
        c.add("cd /root && exec bash ./fantnel.sh");
        return c.toArray(new String[0]);
    }

    private void stopFantnel() {
        stopPortWatch();
        stopLoopbackRelay();
        portOpen = false;
        showTerminal();
        if (fantnel == null && !running) return;
        status("停止中", Ui.AMBER);
        if (root) {
            Su.rootExec("pkill -9 -f FantNEL2.Desktop.dll; pkill -9 -f 'proot'");
            Kill.byCmdline("FantNEL2.Desktop.dll");
        } else {
            sh.stop(fantnel);
        }
        fantnel = null;
        ui.postDelayed(() -> {
            setRunning(false);
            append("—— 已停止 ——");
        }, 400);
    }

    private void submit(String cmd) {
        if (cmd == null || cmd.trim().isEmpty()) return;
        input.setText("");
        append("");
        append("❯ " + cmd);
        String[] c = new String[]{
                env.proot.getAbsolutePath(), "-0", "-r", env.rootfs.getAbsolutePath(),
                "-b", "/dev", "-b", "/proc", "-b", "/sys",
                "-b", env.stub.getAbsolutePath() + ":" + Env.C_SNAPSHOT,
                "-w", Env.C_HOME,
                "/usr/bin/env", "-i",
        };
        List<String> list = new ArrayList<>();
        for (String s : c) list.add(s);
        for (String kv : Sh.env(env, memLimit, tcpStub && !root)) list.add(kv);
        list.add("/bin/bash");
        list.add("-lc");
        list.add(cmd + " 2>&1");
        sh.run(env, list.toArray(new String[0]), null, env.files, new Sh.Sink() {
            @Override public void onLine(String line) { ui.post(() -> append(line)); }
            @Override public void onExit(int code) { ui.post(() -> { if (code != 0) append("[exit " + code + "]"); }); }
        });
    }

    private void send() {
        String s = input.getText().toString();
        if (s.trim().isEmpty()) return;
        submit(s);
    }

    private void openWeb() {
        if (!running) { toast("请先启动 Fantnel"); return; }
        openExternal(WEB_URL);
    }

    private void openExternal(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            toast("没有可用的浏览器");
        }
    }

    // ---------------------------------------------------------------- state

    private void status(String text, int color) {
        statusText.setText(text);
        statusText.setTextColor(color == Ui.TEXT3 ? Ui.TEXT2 : color);
        statusDot.setBackground(Ui.solid(color, 100, this));
        if (color == Ui.MINT) pulseDot(); else statusDot.setAlpha(1f);
    }

    private void pulseDot() {
        statusDot.setAlpha(1f);
        statusDot.animate().alpha(0.25f).setDuration(700).withEndAction(() ->
                statusDot.animate().alpha(1f).setDuration(700).withEndAction(this::pulseDot).start()).start();
    }

    private void setRunning(boolean r) {
        running = r;
        startBtn.setEnabled(!r);
        startBtn.setAlpha(r ? 0.45f : 1f);
        stopBtn.setEnabled(r);
        stopBtn.setAlpha(r ? 1f : 0.45f);
        restartBtn.setEnabled(r);
        restartBtn.setAlpha(r ? 1f : 0.45f);
        if (r) status("运行中", Ui.MINT);
        else if (booted) status("待机", Ui.TEXT3);
    }

    private final Runnable memTick = new Runnable() {
        @Override public void run() {
            long kb = Mem.usedKb();
            float ratio = memLimit <= 0 ? 0 : kb / (float) (memLimit * 1024L);
            memBar.setRatio(ratio);
            memValue.setText((kb / 1024) + " / " + memLimit + " MB");
            if (ratio >= 0.94f) memValue.setTextColor(Ui.RED);
            else if (ratio >= 0.75f) memValue.setTextColor(Ui.AMBER);
            else memValue.setTextColor(Ui.TEXT2);

            if (running && !warnedMem && kb > memLimit * 1024L) {
                warnedMem = true;
                append("");
                append("⚠ 内存占用超过 " + memLimit + " MB 上限，已终止 Fantnel 进程");
                stopFantnel();
            }
            if (!running) warnedMem = false;
            ui.postDelayed(this, 1500);
        }
    };

    // ---------------------------------------------------------------- menu

    private void showMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "控制台（内嵌）");
        m.getMenu().add(0, 5, 1, "刷新控制台");
        m.getMenu().add(0, 6, 2, "在浏览器中打开");
        m.getMenu().add(0, 2, 3, "设置");
        m.getMenu().add(0, 3, 4, "重建运行环境");
        m.getMenu().add(0, 4, 5, "关于");
        m.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: showConsole(true); return true;
                case 5: if (consoleOn) web.reload(); else showConsole(true); return true;
                case 6: openWeb(); return true;
                case 2: showSettings(); return true;
                case 3: confirmRebuild(); return true;
                case 4: showAbout(); return true;
            }
            return false;
        });
        m.show();
    }

    private void showSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 4));

        final int[] memDraft = {memLimit};
        TextView memLabel = Ui.text(this, "内存上限  " + memLimit + " MB", 13, Ui.TEXT, true);
        box.addView(memLabel);
        SeekBar sb = new SeekBar(this);
        sb.setMax(7);
        sb.setProgress(Math.max(0, (memLimit / 256) - 1));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                memDraft[0] = (p + 1) * 256;
                memLabel.setText("内存上限  " + memDraft[0] + " MB");
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(sb);

        final android.widget.CheckBox tcpCb = new android.widget.CheckBox(this);
        tcpCb.setText("无 root 时 /proc/net/tcp 使用固定快照");
        tcpCb.setTextColor(Ui.TEXT2);
        tcpCb.setTextSize(12);
        tcpCb.setChecked(tcpStub);
        tcpCb.setPadding(0, Ui.dp(this, 8), 0, 0);
        box.addView(tcpCb);

        final android.widget.CheckBox autoCb = new android.widget.CheckBox(this);
        autoCb.setText("打开应用后自动运行 Fantnel.sh");
        autoCb.setTextColor(Ui.TEXT2);
        autoCb.setTextSize(12);
        autoCb.setChecked(autoRun);
        box.addView(autoCb);

        TextView tip = Ui.text(this, "快照文件：" + env.stub.getAbsolutePath(), 9.5f, Ui.TEXT3, false);
        tip.setPadding(0, Ui.dp(this, 10), 0, 0);
        box.addView(tip);

        new AlertDialog.Builder(this)
                .setTitle("设置")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    memLimit = memDraft[0];
                    tcpStub = tcpCb.isChecked();
                    autoRun = autoCb.isChecked();
                    cfg.edit().putInt("mem", memLimit).putBoolean("tcp", tcpStub)
                            .putBoolean("auto", autoRun).apply();
                    memValue.setText("0 / " + memLimit + " MB");
                    append("# 设置已更新：内存上限 " + memLimit + " MB · TCP 快照 "
                            + (tcpStub ? "开" : "关"));
                    toast("已保存，重启后生效");
                })
                .show();
    }

    private void confirmRebuild() {
        new AlertDialog.Builder(this)
                .setTitle("重建运行环境")
                .setMessage("将删除已解压的 Ubuntu / .NET 环境并重新从安装包解压。当前正在运行的 Fantnel 会被停止。")
                .setNegativeButton("取消", null)
                .setPositiveButton("重建", (d, w) -> {
                    stopFantnel();
                    new Thread(() -> {
                        if (root) Su.rootExec("rm -rf '" + env.linux.getAbsolutePath() + "'");
                        Boot.deleteTree(env.linux);
                        ui.post(() -> {
                            booted = false;
                            overlay.setAlpha(1f);
                            overlay.setVisibility(View.VISIBLE);
                            overlayBar.setRatioNow(0);
                            new Thread(this::boot, "rebuild").start();
                        });
                    }, "clean").start();
                })
                .show();
    }

    private void showAbout() {
        String msg = "Fantnel Box 1.1.8\n\n"
                + "运行环境：Ubuntu 24.04 (arm64) + proot\n"
                + ".NET SDK：10.0.100\n"
                + "内存上限：" + memLimit + " MB\n"
                + "/proc/net/tcp：" + (tcpStub ? "固定快照" : "直通") + "\n\n"
                + "根目录：" + env.rootfs.getAbsolutePath() + "\n"
                + "快照：" + env.stub.getAbsolutePath() + "\n"
                + "Web：" + WEB_URL;
        new AlertDialog.Builder(this)
                .setTitle("关于")
                .setMessage(msg)
                .setPositiveButton("好", null)
                .show();
    }

    // ---------------------------------------------------------------- misc

    private void append(String s) {
        if (term == null) return;
        term.append(s);
        if (s.isEmpty()) return;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private static ViewGroup.LayoutParams match() {
        return new ViewGroup.LayoutParams(-1, -1);
    }

    private static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    private static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(-1, 0, 1f);
    }
}
