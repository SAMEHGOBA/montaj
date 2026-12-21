package com.samgoba.montaj;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.StatFs;

import org.tensorflow.lite.Interpreter;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** On-device person segmentation: the selfie segmenter model, 250 KB, downloaded once. */
public final class Seg {
    private Seg() {}

    public static final String URL = "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/1/selfie_segmenter.tflite";
    public static final long BYTES = 249537L;

    public interface Dl {
        void onProgress(int pct, long got, long total);
        void onDone(boolean ok, String err);
    }

    static File dir(Context c) { return new File(c.getFilesDir(), "seg"); }
    public static File modelFile(Context c) { return new File(dir(c), "selfie_segmenter.tflite"); }
    public static boolean ready(Context c) {
        File f = modelFile(c);
        return f.exists() && f.length() > 100000;
    }

    public static long freeBytes(Context c) {
        try {
            StatFs s = new StatFs(c.getFilesDir().getAbsolutePath());
            return s.getAvailableBlocksLong() * s.getBlockSizeLong();
        } catch (Throwable t) {
            return -1;
        }
    }

    public static void download(final Context c, final Dl cb) {
        new Thread(() -> {
            try {
                File d = dir(c);
                if (!d.exists()) d.mkdirs();
                File tmp = new File(d, "model.tmp");
                HttpURLConnection con = (HttpURLConnection) new URL(URL).openConnection();
                con.setConnectTimeout(20000);
                con.setReadTimeout(30000);
                con.connect();
                long total = con.getContentLengthLong();
                if (total <= 0) total = BYTES;
                try (InputStream in = con.getInputStream(); FileOutputStream os = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[1 << 14];
                    long got = 0;
                    int n, last = -1;
                    while ((n = in.read(buf)) > 0) {
                        os.write(buf, 0, n);
                        got += n;
                        int pct = (int) (got * 100 / total);
                        if (pct != last) { last = pct; cb.onProgress(pct, got, total); }
                    }
                }
                if (modelFile(c).exists()) modelFile(c).delete();
                boolean moved = tmp.renameTo(modelFile(c));
                if (!moved) { cb.onDone(false, "مش قادر أحفظ النموذج"); return; }
                cb.onDone(ready(c), ready(c) ? "" : "النموذج ناقص");
            } catch (Throwable t) {
                cb.onDone(false, "التحميل فشل: " + t.getClass().getSimpleName());
            }
        }).start();
    }

    /** Holds the interpreter and turns one bitmap into an alpha mask. */
    public static class Engine {
        private final Interpreter tfl;
        private final int inW, inH;
        private boolean unitRange = true;   // most MediaPipe float models want 0..1

        public Engine(Context c) {
            tfl = new Interpreter(modelFile(c));
            int[] shape = tfl.getInputTensor(0).shape();
            inH = shape.length >= 3 ? shape[1] : 256;
            inW = shape.length >= 3 ? shape[2] : 256;
        }

        public void close() {
            try { tfl.close(); } catch (Exception ignored) {}
        }

        /** Returns a mask of inW x inH with 0..1 per pixel. */
        public float[] mask(Bitmap src) {
            Bitmap small = Bitmap.createScaledBitmap(src, inW, inH, true);
            int[] px = new int[inW * inH];
            small.getPixels(px, 0, inW, 0, 0, inW, inH);
            if (small != src) small.recycle();
            float[][][][] in = new float[1][inH][inW][3];
            for (int y = 0; y < inH; y++) {
                for (int x = 0; x < inW; x++) {
                    int p = px[y * inW + x];
                    float div = unitRange ? 255f : 1f;
                    in[0][y][x][0] = ((p >> 16) & 0xFF) / div;
                    in[0][y][x][1] = ((p >> 8) & 0xFF) / div;
                    in[0][y][x][2] = (p & 0xFF) / div;
                }
            }
            float[][][][] out = new float[1][inH][inW][1];
            tfl.run(in, out);
            float[] m = new float[inW * inH];
            double sum = 0;
            for (int y = 0; y < inH; y++) {
                for (int x = 0; x < inW; x++) {
                    float v = out[0][y][x][0];
                    if (v < 0) v = 0;
                    if (v > 1) v = 1;
                    m[y * inW + x] = v;
                    sum += v;
                }
            }
            // sanity: if the mask is empty or completely full, the input range is probably wrong
            double mean = sum / (inW * inH);
            if (mean < 0.01 || mean > 0.995) {
                unitRange = !unitRange;
                return mask2(src);
            }
            return m;
        }

        private float[] mask2(Bitmap src) {
            Bitmap small = Bitmap.createScaledBitmap(src, inW, inH, true);
            int[] px = new int[inW * inH];
            small.getPixels(px, 0, inW, 0, 0, inW, inH);
            if (small != src) small.recycle();
            float[][][][] in = new float[1][inH][inW][3];
            for (int y = 0; y < inH; y++) {
                for (int x = 0; x < inW; x++) {
                    int p = px[y * inW + x];
                    float div = unitRange ? 255f : 1f;
                    in[0][y][x][0] = ((p >> 16) & 0xFF) / div;
                    in[0][y][x][1] = ((p >> 8) & 0xFF) / div;
                    in[0][y][x][2] = (p & 0xFF) / div;
                }
            }
            float[][][][] out = new float[1][inH][inW][1];
            tfl.run(in, out);
            float[] m = new float[inW * inH];
            for (int y = 0; y < inH; y++) {
                for (int x = 0; x < inW; x++) {
                    float v = out[0][y][x][0];
                    if (v < 0) v = 0;
                    if (v > 1) v = 1;
                    m[y * inW + x] = v;
                }
            }
            return m;
        }

        /** Composites the person over a solid colour and returns the new frame. */
        public Bitmap apply(Bitmap src, int bgColor) {
            float[] m = mask(src);
            int w = src.getWidth(), h = src.getHeight();
            int[] px = new int[w * h];
            src.getPixels(px, 0, w, 0, 0, w, h);
            int br = (bgColor >> 16) & 0xFF, bg = (bgColor >> 8) & 0xFF, bb = bgColor & 0xFF;
            for (int y = 0; y < h; y++) {
                int my = y * inH / Math.max(1, h);
                for (int x = 0; x < w; x++) {
                    int mx = x * inW / Math.max(1, w);
                    float a = m[my * inW + mx];
                    int p = px[y * w + x];
                    int r = (int) (((p >> 16) & 0xFF) * a + br * (1 - a));
                    int g = (int) (((p >> 8) & 0xFF) * a + bg * (1 - a));
                    int b = (int) ((p & 0xFF) * a + bb * (1 - a));
                    px[y * w + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
                }
            }
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            out.setPixels(px, 0, w, 0, 0, w, h);
            return out;
        }
    }

    /** Cuts the person out of one clip and writes a new video with a solid background. */
    public interface Cb {
        void onProgress(int pct);
        void onDone(boolean ok, String msg, File out);
    }

    public static void processClip(final Context c, final Clip clip, final int bgColor, final int fps,
                                   final File framesDir, final Cb cb) {
        new Thread(() -> {
            Engine eng = null;
            try {
                if (!framesDir.exists()) framesDir.mkdirs();
                double dur = clip.srcLen() / 1000.0;
                if (dur > 120.0) {
                    cb.onDone(false, "المقطع أطول من دقيقتين. إزالة الخلفية على الموبايل هتاخد وقت طويل جدًا، قصّر المقطع الأول.", null);
                    return;
                }
                // keep the frame count sane on long clips: 900 frames is already slow on a phone
                int useFps = fps;
                if (dur > 0 && dur * fps > 900) useFps = Math.max(4, (int) Math.round(900 / dur));
                String extract = "-y -ss " + StudioExport.f(clip.startMs / 1000.0) + " -t " + StudioExport.f(dur)
                        + " -i \"" + clip.path + "\" -vf fps=" + useFps + " -q:v 2 \""
                        + new File(framesDir, "f_%05d.jpg").getAbsolutePath() + "\"";
                if (!StudioExport.runSync(extract, clip.srcLen(), null)) {
                    cb.onDone(false, "مش قادر أطلع فريمات المقطع", null);
                    return;
                }
                File[] frames = framesDir.listFiles((d, n) -> n.startsWith("f_") && n.endsWith(".jpg"));
                if (frames == null || frames.length == 0) {
                    cb.onDone(false, "مفيش فريمات", null);
                    return;
                }
                java.util.Arrays.sort(frames);
                eng = new Engine(c);
                File outDir = new File(framesDir, "out");
                if (!outDir.exists()) outDir.mkdirs();
                int i = 0;
                for (File f : frames) {
                    if (StudioExport.isCancelled()) {
                        cb.onDone(false, StudioExport.CANCELLED, null);
                        return;
                    }
                    Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
                    if (bmp == null) continue;
                    Bitmap res = eng.apply(bmp, bgColor);
                    bmp.recycle();
                    String name = String.format(java.util.Locale.US, "o_%05d.jpg", i + 1);
                    File dst = new File(outDir, name);
                    try (FileOutputStream os = new FileOutputStream(dst)) {
                        res.compress(Bitmap.CompressFormat.JPEG, 92, os);
                    }
                    res.recycle();
                    i++;
                    cb.onProgress(10 + (int) (80L * i / frames.length));
                }
                File out = new File(c.getCacheDir(), "nobg_" + System.currentTimeMillis() + ".mp4");
                String assemble = "-y -framerate " + useFps + " -i \"" + new File(outDir, "o_%05d.jpg").getAbsolutePath()
                        + "\" -ss " + StudioExport.f(clip.startMs / 1000.0) + " -t " + StudioExport.f(dur)
                        + " -i \"" + clip.path + "\" -map 0:v -map 1:a? -c:v mpeg4 -q:v 3 -pix_fmt yuv420p"
                        + " -c:a aac -b:a 128k -shortest -movflags +faststart \"" + out.getAbsolutePath() + "\"";
                boolean ok = StudioExport.runSync(assemble, clip.srcLen(), pct -> cb.onProgress(90 + pct / 10));
                if (!ok || !out.exists() || out.length() < 1000) {
                    cb.onDone(false, "مش قادر أجمع الفيديو", null);
                    return;
                }
                cb.onProgress(100);
                cb.onDone(true, "", out);
            } catch (Throwable t) {
                cb.onDone(false, "خطأ: " + t.getClass().getSimpleName(), null);
            } finally {
                if (eng != null) eng.close();
            }
        }).start();
    }
}
