package com.samgoba.montaj;

import android.content.Context;
import android.os.StatFs;

import org.json.JSONArray;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** On-device Arabic speech recognition (Vosk) and SRT building. Model is downloaded once. */
public final class Captions {
    private Captions() {}

    public static final String URL_AR = "https://alphacephei.com/vosk/models/vosk-model-small-ar-0.3.zip";
    public static final long BYTES_AR = 104351896L;
    public static final String MODEL_FOLDER = "vosk-model-small-ar-0.3";

    public interface Dl {
        void onProgress(int pct, long got, long total);
        void onDone(boolean ok, String err);
    }

    static File base(Context c) { return new File(c.getFilesDir(), "captions"); }
    static File modelDir(Context c) { return new File(base(c), MODEL_FOLDER); }

    /** True when the recognition library is actually packaged in this build. */
    public static boolean available() {
        try {
            Class.forName("org.vosk.Model");
            Class.forName("com.sun.jna.Library");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean ready(Context c) {
        File d = modelDir(c);
        return new File(d, "am").exists() && new File(d, "conf").exists();
    }

    public static long freeBytes(Context c) {
        try {
            StatFs s = new StatFs(c.getFilesDir().getAbsolutePath());
            return s.getAvailableBlocksLong() * s.getBlockSizeLong();
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Downloads and unpacks the model. Runs on a background thread. */
    public static void download(final Context c, final Dl cb) {
        new Thread(() -> {
            File zip = new File(c.getCacheDir(), "model_ar.zip");
            try {
                File b = base(c);
                if (!b.exists()) b.mkdirs();
                HttpURLConnection con = (HttpURLConnection) new URL(URL_AR).openConnection();
                con.setConnectTimeout(20000);
                con.setReadTimeout(30000);
                con.setInstanceFollowRedirects(true);
                con.connect();
                long total = con.getContentLengthLong();
                if (total <= 0) total = BYTES_AR;
                if (freeBytes(c) > 0 && freeBytes(c) < total * 3) {
                    cb.onDone(false, "مساحة التخزين مش كفاية");
                    return;
                }
                try (InputStream in = con.getInputStream(); FileOutputStream os = new FileOutputStream(zip)) {
                    byte[] buf = new byte[1 << 16];
                    long got = 0;
                    int n;
                    int last = -1;
                    while ((n = in.read(buf)) > 0) {
                        os.write(buf, 0, n);
                        got += n;
                        int pct = (int) (got * 100 / total);
                        if (pct != last) { last = pct; cb.onProgress(pct, got, total); }
                    }
                }
                unzip(zip, b);
                zip.delete();
                cb.onDone(ready(c), ready(c) ? "" : "الملفات ناقصة بعد فك الضغط");
            } catch (Throwable t) {
                try { zip.delete(); } catch (Exception ignored) {}
                cb.onDone(false, "التحميل فشل: " + t.getClass().getSimpleName());
            }
        }).start();
    }

    private static void unzip(File zip, File out) throws Exception {
        try (ZipInputStream zis = new ZipInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(zip)))) {
            ZipEntry e;
            byte[] buf = new byte[1 << 16];
            while ((e = zis.getNextEntry()) != null) {
                File f = new File(out, e.getName());
                if (!f.getCanonicalPath().startsWith(out.getCanonicalPath())) continue;
                if (e.isDirectory()) { f.mkdirs(); continue; }
                File parent = f.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (FileOutputStream os = new FileOutputStream(f)) {
                    int n;
                    while ((n = zis.read(buf)) > 0) os.write(buf, 0, n);
                }
            }
        }
    }

    /** One cue of the finished subtitle file, in milliseconds from the start of the clip. */
    public static class Cue {
        public long startMs, endMs;
        public String text;
        Cue(long s, long e, String t) { startMs = s; endMs = e; text = t; }
    }

    /** What recognition produced, plus why it produced nothing when it failed. */
    public static class Result {
        public final List<Cue> cues = new ArrayList<>();
        public String error = "";
        public int words = 0;
    }

    /** Finds where the audio samples really start: ffmpeg may write extra chunks before "data". */
    static long wavDataOffset(File wav) {
        try (RandomAccessFile raf = new RandomAccessFile(wav, "r")) {
            byte[] h = new byte[12];
            if (raf.read(h) != 12) return -1;
            if (h[0] != 'R' || h[1] != 'I' || h[2] != 'F' || h[3] != 'F') return -1;
            long pos = 12;
            while (pos < 4L * 1024 * 1024) {
                raf.seek(pos);
                byte[] ck = new byte[8];
                if (raf.read(ck) != 8) return -1;
                String id = new String(ck, 0, 4, "US-ASCII");
                long size = (ck[4] & 0xFFL) | ((ck[5] & 0xFFL) << 8) | ((ck[6] & 0xFFL) << 16) | ((ck[7] & 0xFFL) << 24);
                if (id.equals("data")) return pos + 8;
                pos += 8 + size + (size & 1L);
            }
        } catch (Exception ignored) {}
        return -1;
    }

    /** Recognises a 16 kHz mono wav and returns caption cues relative to the file start. */
    public static Result recognize(Context c, File wav) {
        Result r = new Result();
        Model model = null;
        RandomAccessFile raf = null;
        Recognizer rec = null;
        try {
            File md = modelDir(c);
            if (!ready(c)) {
                r.error = "النموذج مش مكتمل على الموبايل. امسحه من الإعدادات ← المساحة والمخلفات ونزّله تاني.";
                return r;
            }
            try {
                model = new Model(md.getAbsolutePath());
            } catch (NoClassDefFoundError | ExceptionInInitializerError e) {
                r.error = "الترجمة مش متاحة في النسخة دي من التطبيق (مكتبة ناقصة في البناء). دي مش مشكلة في موبايلك ولا في النموذج.";
                return r;
            } catch (UnsatisfiedLinkError e) {
                r.error = "مكتبة التعرّف على الكلام مش موجودة للجهاز ده. جرّب نسخة تانية من التطبيق.";
                return r;
            } catch (Throwable t) {
                r.error = "النموذج مش قادر يتقرا. امسحه من الإعدادات ← المساحة والمخلفات ونزّله تاني.";
                return r;
            }
            rec = new Recognizer(model, 16000f);
            rec.setWords(true);

            long off = wavDataOffset(wav);
            if (off < 0) {
                r.error = "ملف الصوت المؤقت مش سليم";
                return r;
            }
            raf = new RandomAccessFile(wav, "r");
            raf.seek(off);

            byte[] buf = new byte[6400];
            int n;
            StringBuilder words = new StringBuilder();
            long firstStart = -1, lastEnd = -1;
            while ((n = raf.read(buf)) > 0) {
                if (!rec.acceptWaveForm(buf, n)) continue;
                JSONObject o = new JSONObject(rec.getResult());
                JSONArray arr = o.optJSONArray("result");
                if (arr == null) continue;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject w = arr.getJSONObject(i);
                    String word = w.optString("word", "");
                    if (word.isEmpty()) continue;
                    double st = w.optDouble("start", 0), en = w.optDouble("end", 0);
                    if (firstStart < 0) firstStart = (long) (st * 1000);
                    lastEnd = (long) (en * 1000);
                    words.append(word).append(' ');
                    r.words++;
                    if (words.length() > 42 || (lastEnd - firstStart) > 5000) {
                        r.cues.add(new Cue(firstStart, lastEnd, words.toString().trim()));
                        words.setLength(0);
                        firstStart = -1;
                    }
                }
            }
            JSONObject fin = new JSONObject(rec.getFinalResult());
            JSONArray arr = fin.optJSONArray("result");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject w = arr.getJSONObject(i);
                    String word = w.optString("word", "");
                    if (word.isEmpty()) continue;
                    double st = w.optDouble("start", 0), en = w.optDouble("end", 0);
                    if (firstStart < 0) firstStart = (long) (st * 1000);
                    lastEnd = (long) (en * 1000);
                    words.append(word).append(' ');
                    r.words++;
                }
            }
            if (words.length() > 0 && firstStart >= 0) {
                r.cues.add(new Cue(firstStart, Math.max(lastEnd, firstStart + 800), words.toString().trim()));
            }
        } catch (Throwable t) {
            r.error = "التعرّف وقف: " + t.getClass().getSimpleName();
        } finally {
            try { if (rec != null) rec.close(); } catch (Exception ignored) {}
            try { if (raf != null) raf.close(); } catch (Exception ignored) {}
            try { if (model != null) model.close(); } catch (Exception ignored) {}
        }
        return r;
    }

    /** Builds an SRT file, shifting every cue by offsetMs. */
    public static File writeSrt(List<Cue> cues, long offsetMs, File out) {
        StringBuilder sb = new StringBuilder();
        int i = 1;
        for (Cue q : cues) {
            if (q.text == null || q.text.trim().isEmpty()) continue;
            sb.append(i++).append('\n');
            sb.append(ts(q.startMs + offsetMs)).append(" --> ").append(ts(q.endMs + offsetMs)).append('\n');
            sb.append(q.text.trim()).append("\n\n");
        }
        try (FileOutputStream os = new FileOutputStream(out)) {
            os.write(sb.toString().getBytes("UTF-8"));
        } catch (Exception e) {
            return null;
        }
        return out;
    }

    static String ts(long ms) {
        if (ms < 0) ms = 0;
        long h = ms / 3600000, m = (ms % 3600000) / 60000, s = (ms % 60000) / 1000, r = ms % 1000;
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, r);
    }
}
