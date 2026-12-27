package com.plainphone.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/** Draws a QR code (dark modules on white, so any scanner reads it, whatever the home style). */
final class QrView extends View {

    private boolean[][] modules;
    private final Paint paint = new Paint();

    QrView(Context c) { super(c); }

    void setText(String text) {
        modules = text == null ? null : QrCodec.encode(text);
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int size = Math.min(MeasureSpec.getSize(w), UiKit.dp(getContext(), 280));
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        paint.setColor(Color.WHITE);
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        if (modules == null) return;
        int n = modules.length;
        float cell = Math.min(getWidth(), getHeight()) / (float) n;
        paint.setColor(Color.BLACK);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if (modules[y][x]) canvas.drawRect(x * cell, y * cell, (x + 1) * cell + 0.5f, (y + 1) * cell + 0.5f, paint);
            }
        }
    }
}
