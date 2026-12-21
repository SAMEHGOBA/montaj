package com.samgoba.montaj;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.media.MediaMetadataRetriever;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The offline helpers behind the quick tools: silence detection, auto enhance, cover, photo export. */
public final class Tools {
    private Tools() {}

    /** Anything quieter than this counts as silence. */
    public static final int SILENCE_DB = -35;
    /** ...and it has to last this long before it is worth cutting. */
    public static final double SILENCE_MIN_SEC = 0.6;
    /** A little air kept on each side of a cut so words do not get clipped. */
    public static final long PAD_MS = 150;

    public static class Range {
        public final long startMs, endMs;
        public Range(long s, long e) { startMs = s; endMs = e; }
        public long len() { return Math.max(0, endMs - startMs); }
    }

    /** Silent stretches inside the clip, measured from the clip's own start. */
    public static List<Range> silences(Clip c) {
        List<Range> out = new ArrayList<>();
        if (!c.hasAudio) return out;
        String cmd = "-ss " + StudioExport.f(c.startMs / 1000.0)
                + " -t " + StudioExport.f(c.srcLen() / 1000.0)
                + " -i \"" + c.path + "\" -af silencedetect=noise=" + SILENCE_DB + "dB:d="
                + StudioExport.f(SILENCE_MIN_SEC) + " -f null -";
        String log = StudioExport.runCapture(cmd);
        if (log.isEmpty()) return out;
        Pattern ps = Pattern.compile("silence_start: (-?[0-9.]+)");
        Pattern pe = Pattern.compile("silence_end: (-?[0-9.]+)");
        long len = c.srcLen();
        long open = -1;
        for (String line : log.split("\n")) {
            Matcher ms = ps.matcher(line);
            Matcher me = pe.matcher(line);
            if (ms.find()) {
                open = (long) (Double.parseDouble(ms.group(1)) * 1000);
            } else if (me.find() && open >= 0) {
                long end = (long) (Double.parseDouble(me.group(1)) * 1000);
                long s = Math.max(0, open + PAD_MS);
                long e = Math.min(len, end - PAD_MS);
                if (e - s >= 250) out.add(new Range(s, e));
                open = -1;
            }
        }
        if (open >= 0) {
            long s = Math.max(0, open + PAD_MS);
            if (len - s >= 250) out.add(new Range(s, len));
        }
        return out;
    }

    /** What is left of the clip once the silent parts are gone. */
    public static List<Range> keepSegments(Clip c, List<Range> silences) {
        List<Range> keep = new ArrayList<>();
        long len = c.srcLen();
        long pos = 0;
        for (Range r : silences) {
            if (r.startMs - pos >= 300) keep.add(new Range(pos, r.startMs));
            pos = Math.max(pos, r.endMs);
        }
        if (len - pos >= 300) keep.add(new Range(pos, len));
        return keep;
    }

    /** One frame of the clip at a clip-relative time; maxSide 0 keeps the full size. */
    public static Bitmap frame(Clip c, long atMs, int maxSide) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(c.path);
            long us = (c.startMs + Math.max(0, Math.min(atMs, Math.max(0, c.srcLen() - 1)))) * 1000L;
            Bitmap b = r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (b == null) return null;
            if (maxSide > 0) {
                int w = b.getWidth(), h = b.getHeight();
                int big = Math.max(w, h);
                if (big > maxSide) {
                    float k = (float) maxSide / big;
                    Bitmap s = Bitmap.createScaledBitmap(b, Math.max(1, (int) (w * k)), Math.max(1, (int) (h * k)), true);
                    b.recycle();
                    b = s;
                }
            }
            return b;
        } catch (Throwable t) {
            return null;
        } finally {
            try { r.release(); } catch (Throwable ignored) {}
        }
    }

    /** Auto levels: brightness, contrast and saturation read from the picture itself. */
    public static int[] enhance(Clip c) {
        Bitmap b = frame(c, c.srcLen() / 3, 96);
        int bright = 0, contrast = 100, sat = 100;
        if (b != null) {
            int w = b.getWidth(), h = b.getHeight();
            int[] px = new int[w * h];
            b.getPixels(px, 0, w, 0, 0, w, h);
            b.recycle();
            double sumL = 0, sumS = 0;
            for (int p : px) {
                int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, bl = p & 0xFF;
                sumL += 0.2126 * r + 0.7152 * g + 0.0722 * bl;
                int mx = Math.max(r, Math.max(g, bl)), mn = Math.min(r, Math.min(g, bl));
                sumS += mx == 0 ? 0 : (mx - mn) * 100.0 / mx;
            }
            double meanL = sumL / Math.max(1, px.length);
            double meanS = sumS / Math.max(1, px.length);
            bright = (int) Math.round(Math.max(-35, Math.min(35, (124 - meanL) * 0.45)));
            contrast = (int) Math.round(Math.max(96, Math.min(126, 100 + (118 - meanL) * 0.22)));
            sat = (int) Math.round(Math.max(96, Math.min(128, 100 + (26 - meanS) * 1.6)));
        }
        return new int[]{bright, contrast, sat};
    }

    /** One frame plus text on it: the cover picture. */
    public static File cover(Clip c, long atMs, String text, int textColor, File out) {
        Bitmap src = frame(c, atMs, 0);
        if (src == null) return null;
        Bitmap bmp = src.copy(Bitmap.Config.ARGB_8888, true);
        src.recycle();
        if (bmp == null) return null;
        try {
            if (text != null && !text.trim().isEmpty()) {
                Canvas cv = new Canvas(bmp);
                int w = bmp.getWidth();
                int h = bmp.getHeight();
                int size = Math.max(24, (int) (w * 0.055));
                TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                tp.setTextSize(size);
                tp.setColor(textColor);
                tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                tp.setShadowLayer(size * 0.12f, 0, size * 0.05f, Color.BLACK);
                int pad = (int) (w * 0.06);
                StaticLayout sl = StaticLayout.Builder
                        .obtain(text.trim(), 0, text.trim().length(), tp, Math.max(32, w - pad * 2))
                        .setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setLineSpacing(0, 1.1f)
                        .build();
                cv.save();
                cv.translate(pad, (int) (h * 0.62));
                sl.draw(cv);
                cv.restore();
            }
            try (FileOutputStream os = new FileOutputStream(out)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, os);
            }
            return out;
        } catch (Throwable t) {
            return null;
        } finally {
            bmp.recycle();
        }
    }

    /** Rotate + crop + look for a still picture, as one ffmpeg pass. */
    public static String photoCmd(File in, int w, int h, int rotate, int cropMode, int lookIdx, File out) {
        StringBuilder vf = new StringBuilder();
        if (rotate == 90) vf.append("transpose=1");
        else if (rotate == 180) vf.append("transpose=1,transpose=1");
        else if (rotate == 270) vf.append("transpose=2");
        if (rotate == 90 || rotate == 270) { int t = w; w = h; h = t; }
        double ratio = 0;
        if (cropMode == 1) ratio = 1.0;
        else if (cropMode == 2) ratio = 4.0 / 5.0;
        else if (cropMode == 3) ratio = 16.0 / 9.0;
        else if (cropMode == 4) ratio = 9.0 / 16.0;
        if (ratio > 0 && w > 0 && h > 0) {
            int cw, ch;
            if ((double) w / h > ratio) { ch = h; cw = (int) (h * ratio); }
            else { cw = w; ch = (int) (w / ratio); }
            cw = Math.max(2, cw & ~1);
            ch = Math.max(2, ch & ~1);
            if (vf.length() > 0) vf.append(",");
            vf.append("crop=").append(cw).append(":").append(ch);
        }
        String look = Filters.LOOK_CHAIN[Math.max(0, Math.min(lookIdx, Filters.LOOK_CHAIN.length - 1))];
        if (!look.isEmpty()) {
            if (vf.length() > 0) vf.append(",");
            vf.append(look);
        }
        String v = vf.length() == 0 ? "" : " -vf \"" + vf + "\"";
        return "-y -i \"" + in.getAbsolutePath() + "\"" + v + " -q:v 2 \"" + out.getAbsolutePath() + "\"";
    }
}
