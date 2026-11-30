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
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/** 颜色 / 尺寸 / 背景等 UI 工具。全部使用系统控件，不依赖 AndroidX。 */
public final class Ui {

    public static final int BG        = 0xFF05070D;
    public static final int BG2       = 0xFF0A0F1A;
    public static final int PANEL     = 0xE60B1220;
    public static final int PANEL_2   = 0x990D1526;
    public static final int STROKE    = 0x1AFFFFFF;
    public static final int TEXT      = 0xFFE9F0FA;
    public static final int TEXT2     = 0xFF8494AC;
    public static final int TEXT3     = 0xFF4D5B73;
    public static final int MINT      = 0xFF5BF0C4;
    public static final int VIOLET    = 0xFF8B7CFF;
    public static final int AMBER     = 0xFFFFBE6B;
    public static final int RED       = 0xFFFF6E86;
    public static final int BLUE      = 0xFF6FB4FF;

    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    public static float sp(Context c, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v,
                c.getResources().getDisplayMetrics());
    }

    public static GradientDrawable solid(int color, int radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable gradient(int top, int bottom, int radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable gradientH(int left, int right, int radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{left, right});
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    /** 毛玻璃感的卡片背景：深色填充 + 1dp 描边 + 大圆角。 */
    public static GradientDrawable card(Context c) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xE60C1322, 0xD9070C16});
        d.setCornerRadius(dp(c, 22));
        d.setStroke(dp(c, 1), STROKE);
        return d;
    }

    public static GradientDrawable stroke(int fill, int strokeColor, int radiusDp, Context c) {
        GradientDrawable d = solid(fill, radiusDp, c);
        d.setStroke(dp(c, 1), strokeColor);
        return d;
    }

    public static Drawable ripple(Drawable content, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    public static TextView text(Context c, CharSequence s, float sizeSp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setTypeface(medium
                ? android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                : android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL));
        return t;
    }

    public static TextView mono(Context c, CharSequence s, float sizeSp, int color) {
        TextView t = text(c, s, sizeSp, color, false);
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        return t;
    }

    public static View spacer(Context c, int hDp) {
        View v = new View(c);
        v.setLayoutParams(new android.widget.LinearLayout.LayoutParams(1, dp(c, hDp)));
        return v;
    }

    public static int alpha(int color, float a) {
        return (color & 0x00FFFFFF) | (Math.round(255 * Math.min(1f, Math.max(0f, a))) << 24);
    }

    public static void pad(View v, Context c, float l, float t, float r, float b) {
        v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    }

    public static android.widget.LinearLayout row(Context c) {
        android.widget.LinearLayout l = new android.widget.LinearLayout(c);
        l.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
}
