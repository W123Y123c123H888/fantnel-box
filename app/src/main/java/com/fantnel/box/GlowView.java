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
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** 背景：深色底 + 两团柔光 + 极淡的网格，营造“玻璃 + 霓虹”的观感。 */
public class GlowView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);

    public GlowView(Context c) {
        super(c);
        setBackgroundColor(Ui.BG);
        grid.setColor(0x08FFFFFF);
        grid.setStrokeWidth(1f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        paint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xFF070B14, 0xFF05070D, 0xFF04060B}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        paint.setShader(new RadialGradient(w * 0.12f, h * 0.06f, w * 0.85f,
                new int[]{0x2E5BF0C4, 0x0A5BF0C4, 0x00000000}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        paint.setShader(new RadialGradient(w * 0.95f, h * 0.72f, w * 0.9f,
                new int[]{0x2A8B7CFF, 0x088B7CFF, 0x00000000}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        paint.setShader(null);
        float step = Ui.dp(getContext(), 26);
        for (float y = 0; y < h; y += step) {
            canvas.drawLine(0, y, w, y, grid);
        }
    }
}
