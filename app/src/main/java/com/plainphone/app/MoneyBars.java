package com.plainphone.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** One bar per day of the month, with the first, middle and last day numbered. */
final class MoneyBars extends View {

    private long[] values = new long[0];
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);

    MoneyBars(Context c) {
        super(c);
        bar.setColor(Skin.cur().stage ? 0xFF8F85FF : Skin.cur().ink);
        label.setColor(Skin.cur().dim);
        label.setTextSize(UiKit.dp(c, 11));
        label.setTextAlign(Paint.Align.CENTER);
    }

    void setValues(long[] v) { values = v; invalidate(); }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), UiKit.dp(getContext(), 110));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int n = values.length;
        if (n == 0) return;
        long max = 1;
        for (long v : values) max = Math.max(max, v);
        float pad = UiKit.dp(getContext(), 16);
        float labelH = UiKit.dp(getContext(), 16);
        float slot = (getWidth() - 2 * pad) / n;
        float top = UiKit.dp(getContext(), 4);
        float base = getHeight() - labelH;
        for (int i = 0; i < n; i++) {
            float x = pad + i * slot;
            float h = values[i] == 0 ? UiKit.dp(getContext(), 1.5f) : (base - top) * values[i] / max;
            canvas.drawRoundRect(x + slot * 0.15f, base - h, x + slot * 0.85f, base, 3, 3, bar);
            if (i == 0 || i == n - 1 || i == n / 2) canvas.drawText(String.valueOf(i + 1), x + slot / 2, getHeight() - 3, label);
        }
    }
}
