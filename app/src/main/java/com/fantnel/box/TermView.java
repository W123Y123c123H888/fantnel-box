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
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;

/** 终端显示区：等宽字体、自动换行、拖拽滚动、按日志级别着色。 */
public class TermView extends View {

    private static final int MAX_LINES = 4000;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fadePaint = new Paint();
    private final ArrayList<String> lines = new ArrayList<>();
    private final ArrayList<Integer> colors = new ArrayList<>();

    private float lineH;
    private float charW;
    private int scroll;          // 距离底部的行数
    private boolean follow = true;
    private float lastY;
    private int lastScroll;

    public TermView(Context c) { this(c, null); }

    public TermView(Context c, AttributeSet a) {
        super(c, a);
        paint.setTypeface(Typeface.MONOSPACE);
        paint.setTextSize(Ui.sp(c, 12f));
        lineH = paint.getTextSize() * 1.55f;
        charW = paint.measureText("M");
        setBackground(null);
    }

    public void setTextSizeSp(float sp) {
        paint.setTextSize(Ui.sp(getContext(), sp));
        lineH = paint.getTextSize() * 1.55f;
        charW = paint.measureText("M");
        invalidate();
    }

    public void append(String text) {
        if (text == null) return;
        String clean = clean(text);
        if (clean.isEmpty()) return;
        for (String raw : clean.split("\n", -1)) {
            wrapInto(raw);
        }
        trim();
        if (follow) scroll = 0;
        invalidate();
    }

    public void appendRaw(String s, int color) {
        lines.add(s);
        colors.add(color);
        trim();
        if (follow) scroll = 0;
        invalidate();
    }

    public void clear() {
        lines.clear();
        colors.clear();
        scroll = 0;
        follow = true;
        invalidate();
    }

    public int lineCount() { return lines.size(); }

    private void trim() {
        while (lines.size() > MAX_LINES) {
            lines.remove(0);
            colors.remove(0);
        }
    }

    private void wrapInto(String raw) {
        int avail = getWidth() - getPaddingLeft() - getPaddingRight();
        if (avail <= 0) {
            lines.add(raw);
            colors.add(colorOf(raw));
            return;
        }
        int per = Math.max(8, (int) Math.floor(avail / Math.max(1f, charW)));
        if (raw.length() <= per) {
            lines.add(raw);
            colors.add(colorOf(raw));
            return;
        }
        int i = 0;
        while (i < raw.length()) {
            int end = Math.min(raw.length(), i + per);
            lines.add(raw.substring(i, end));
            colors.add(colorOf(raw));
            i = end;
        }
    }

    /** 极度简化：去掉 ANSI 转义，处理 \r。 */
    private static String clean(String s) {
        s = s.replace("\r\n", "\n");
        s = s.replaceAll("\u001B\\[[0-9;?]*[ -/]*[@-~]", "");
        s = s.replaceAll("\u001B\\][^\u0007]*\u0007", "");
        if (s.indexOf('\r') >= 0) {
            String[] parts = s.split("\n", -1);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.length; i++) {
                String p = parts[i];
                int r = p.lastIndexOf('\r');
                sb.append(r >= 0 ? p.substring(r + 1) : p);
                if (i < parts.length - 1) sb.append('\n');
            }
            s = sb.toString();
        }
        return s;
    }

    private static int colorOf(String s) {
        String t = s.toLowerCase();
        if (t.startsWith("❯") || s.startsWith("$ ")) return Ui.MINT;
        if (t.contains("fail") || t.contains("error") || t.contains("exception")
                || t.contains("失败") || t.contains("致命") || t.contains("未找到")) return Ui.RED;
        if (t.contains("warn") || t.contains("警告")) return Ui.AMBER;
        if (t.startsWith("info:") || t.startsWith("      ") || t.startsWith("──")) return Ui.TEXT2;
        if (t.startsWith("#") || t.startsWith("===")) return Ui.VIOLET;
        return Ui.TEXT;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int padL = getPaddingLeft(), padT = getPaddingTop();
        int h = getHeight() - getPaddingTop() - getPaddingBottom();
        int visible = Math.max(1, (int) (h / lineH));
        int total = lines.size();
        int first = Math.max(0, total - visible - scroll);
        int y = padT + (int) paint.getTextSize();

        for (int i = first; i < total && y <= getHeight(); i++) {
            paint.setColor(colors.get(i));
            canvas.drawText(lines.get(i), padL, y, paint);
            y += lineH;
        }

        if (scroll > 0) {
            float bh = Ui.dp(getContext(), 18);
            fadePaint.setShader(new LinearGradient(0, getHeight() - bh, 0, getHeight(),
                    new int[]{0x0005070D, 0xCC05070D}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, getHeight() - bh, getWidth(), getHeight(), fadePaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastY = e.getY();
                lastScroll = scroll;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                int delta = (int) ((e.getY() - lastY) / lineH);
                int max = Math.max(0, lines.size() - 1);
                scroll = Math.max(0, Math.min(max, lastScroll + delta));
                follow = scroll == 0;
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
        }
        return super.onTouchEvent(e);
    }

    public void stickToBottom() {
        follow = true;
        scroll = 0;
        invalidate();
    }
}
