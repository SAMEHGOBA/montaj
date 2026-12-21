package com.samgoba.montaj;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.File;
import java.io.FileOutputStream;

/** Draws the text / sticker / shape of one clip into a full-frame transparent PNG. */
public final class Overlay {
    private Overlay() {}

    static File render(Context ctx, Clip c, int W, int H) {
        if (!c.hasOverlay()) return null;
        try {
            Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bmp);

            int margin = (int) (H * 0.045);

            // shape first (sits behind everything)
            if (c.shape != 0) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(Filters.COLORS[Math.max(0, Math.min(c.shapeColor, Filters.COLORS.length - 1))]);
                p.setStyle(Paint.Style.FILL);
                float size = H * 0.22f * (c.shapeSize / 100f);
                Rect r = area(W, H, margin, Filters.POS_GRAV[Math.max(0, Math.min(c.shapePos, 6))], (int) size, (int) size);
                drawShape(cv, c.shape, new RectF(r), p);
            }

            // sticker
            if (!c.sticker.trim().isEmpty()) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setTextSize(H * 0.16f * (c.stickerSize / 100f));
                p.setColor(Color.WHITE);
                p.setTextAlign(Paint.Align.CENTER);
                String s = c.sticker.trim();
                float tw = p.measureText(s);
                Rect r = area(W, H, margin, Filters.POS_GRAV[Math.max(0, Math.min(c.stickerPos, 6))],
                        (int) tw + 8, (int) (p.getTextSize() * 1.4f));
                float x = r.centerX();
                float y = r.centerY() + p.getTextSize() * 0.36f;
                cv.drawText(s, x, y, p);
            }

            // text (drawn twice: dark outline first, colour on top)
            String txt = c.text.trim();
            if (!txt.isEmpty()) {
                String fp = Filters.fontPath(c.textFont);
                Typeface tf = null;
                if (!fp.isEmpty()) {
                    try { tf = Typeface.createFromFile(new File(fp)); } catch (Exception ignored) {}
                }
                java.util.Locale loc = Sx.ar(ctx) ? new java.util.Locale("ar") : java.util.Locale.US;
                TextPaint fill = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                fill.setTextSize(H * 0.055f * (c.textSize / 100f));
                fill.setColor(Filters.COLORS[Math.max(0, Math.min(c.textColor, Filters.COLORS.length - 1))]);
                fill.setTextAlign(Paint.Align.CENTER);
                fill.setTextLocale(loc);
                if (tf != null) fill.setTypeface(tf);

                TextPaint stroke = new TextPaint(fill);
                stroke.setColor(Color.argb(200, 0, 0, 0));
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeWidth(Math.max(2f, fill.getTextSize() * 0.07f));
                stroke.setStrokeJoin(Paint.Join.ROUND);

                int maxW = (int) (W * 0.9f);
                StaticLayout slFill = StaticLayout.Builder.obtain(txt, 0, txt.length(), fill, maxW)
                        .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build();
                StaticLayout slStroke = StaticLayout.Builder.obtain(txt, 0, txt.length(), stroke, maxW)
                        .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build();
                int bw = Math.max(slFill.getWidth(), 10);
                int bh = Math.max(slFill.getHeight(), 10);
                Rect r = area(W, H, margin, Filters.POS_GRAV[Math.max(0, Math.min(c.textPos, 6))], bw, bh);
                cv.save();
                cv.translate(r.left, r.top);
                slStroke.draw(cv);
                slFill.draw(cv);
                cv.restore();
            }

            File f = new File(ctx.getCacheDir(), "ov_" + System.currentTimeMillis() + ".png");
            try (FileOutputStream os = new FileOutputStream(f)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
            }
            bmp.recycle();
            return f;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Rect area(int W, int H, int margin, int gravity, int w, int h) {
        int left, top;
        int horiz = gravity & android.view.Gravity.HORIZONTAL_GRAVITY_MASK;
        int vert = gravity & android.view.Gravity.VERTICAL_GRAVITY_MASK;
        if (horiz == android.view.Gravity.CENTER_HORIZONTAL) left = (W - w) / 2;
        else if (horiz == android.view.Gravity.LEFT) left = margin;
        else left = W - w - margin;
        if (vert == android.view.Gravity.TOP) top = margin;
        else if (vert == android.view.Gravity.BOTTOM) top = H - h - margin;
        else top = (H - h) / 2;
        left = Math.max(0, Math.min(left, W - w));
        top = Math.max(0, Math.min(top, H - h));
        return new Rect(left, top, left + w, top + h);
    }

    private static void drawShape(Canvas cv, int shape, RectF r, Paint p) {
        switch (shape) {
            case 1:
                cv.drawOval(r, p);
                break;
            case 2:
                cv.drawRoundRect(r, r.width() * 0.12f, r.width() * 0.12f, p);
                break;
            case 3: {
                Path path = new Path();
                path.moveTo(r.centerX(), r.top);
                path.lineTo(r.right, r.bottom);
                path.lineTo(r.left, r.bottom);
                path.close();
                cv.drawPath(path, p);
                break;
            }
            case 4: {
                Path path = new Path();
                float cx = r.centerX(), cy = r.centerY();
                float outer = Math.min(r.width(), r.height()) / 2f;
                float inner = outer * 0.42f;
                for (int i = 0; i < 10; i++) {
                    double ang = -Math.PI / 2 + i * Math.PI / 5;
                    float rad = (i % 2 == 0) ? outer : inner;
                    float x = (float) (cx + rad * Math.cos(ang));
                    float y = (float) (cy + rad * Math.sin(ang));
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.close();
                cv.drawPath(path, p);
                break;
            }
            case 5: {
                Path path = new Path();
                float w = r.width(), h = r.height();
                path.moveTo(r.left + w / 2, r.bottom);
                path.cubicTo(r.left - w * 0.25f, r.top + h * 0.55f, r.left + w * 0.15f, r.top - h * 0.15f, r.left + w / 2, r.top + h * 0.28f);
                path.cubicTo(r.left + w * 0.85f, r.top - h * 0.15f, r.right + w * 0.25f, r.top + h * 0.55f, r.left + w / 2, r.bottom);
                path.close();
                cv.drawPath(path, p);
                break;
            }
            case 6: {
                Path path = new Path();
                path.moveTo(r.left, r.top + r.height() * 0.3f);
                path.lineTo(r.left + r.width() * 0.55f, r.top + r.height() * 0.3f);
                path.lineTo(r.left + r.width() * 0.55f, r.top);
                path.lineTo(r.right, r.centerY());
                path.lineTo(r.left + r.width() * 0.55f, r.bottom);
                path.lineTo(r.left + r.width() * 0.55f, r.top + r.height() * 0.7f);
                path.lineTo(r.left, r.top + r.height() * 0.7f);
                path.close();
                cv.drawPath(path, p);
                break;
            }
            default:
                break;
        }
    }
}
