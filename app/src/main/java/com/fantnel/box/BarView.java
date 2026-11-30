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

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** 细长的渐变进度条。 */
public class BarView extends View {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float ratio = 0f;
    private float shown = 0f;
    private int c1 = Ui.MINT, c2 = Ui.VIOLET;

    public BarView(Context c) {
        super(c);
        p.setStyle(Paint.Style.FILL);
    }

    public void setColors(int a, int b) { c1 = a; c2 = b; invalidate(); }

    public void setRatio(float v) {
        v = Math.max(0f, Math.min(1f, v));
        if (Math.abs(v - ratio) < 0.001f) return;
        ratio = v;
        ValueAnimator a = ValueAnimator.ofFloat(shown, ratio).setDuration(420);
        a.addUpdateListener(an -> { shown = (float) an.getAnimatedValue(); invalidate(); });
        a.start();
    }

    public void setRatioNow(float v) {
        shown = ratio = Math.max(0f, Math.min(1f, v));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float h = getHeight();
        float rad = h / 2f;
        r.set(0, 0, getWidth(), h);
        p.setShader(null);
        p.setColor(0x1AFFFFFF);
        c.drawRoundRect(r, rad, rad, p);
        if (shown <= 0.001f) return;
        r.set(0, 0, Math.max(h, getWidth() * shown), h);
        p.setShader(new LinearGradient(0, 0, getWidth(), 0,
                new int[]{c1, c2}, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, p);
        p.setShader(null);
    }
}
