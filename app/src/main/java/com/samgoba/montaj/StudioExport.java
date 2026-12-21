package com.samgoba.montaj;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import com.arthenica.ffmpegkit.FFmpegKit;
import com.arthenica.ffmpegkit.ReturnCode;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;

/** Turns the studio timeline into one video, a GIF or a still picture. */
public final class StudioExport {
    private StudioExport() {}

    public static final int[] RES_H = {720, 1080, 1440, 2160};
    public static final String[] RES_LABELS = {"720p", "1080p", "1440p", "4K 2160p"};
    public static final int[] FPS = {24, 30, 60};
    public static final String[] QUAL_AR = {"عالي", "متوسط", "اقتصادي"};
    public static final String[] QUAL_EN = {"High", "Medium", "Light"};
    public static final float[] QUAL_MUL = {1.5f, 1.0f, 0.55f};

    public static final int MODE_VIDEO = 0, MODE_GIF = 1, MODE_STILL = 2;

    /** The hardware encoder is tried first and switched off for good if this phone refuses it. */
    private static boolean hw = true;
    private static String lastLog = "";

    /** Set when the user presses stop; every stage checks it and the partial files are deleted. */
    public static final String CANCELLED = "cancelled";
    private static volatile boolean cancelled = false;

    public static boolean isCancelled() { return cancelled; }

    /** Clears a previous stop before a new long job starts. */
    public static void reset() { cancelled = false; }

    public static void cancel() {
        cancelled = true;
        try { FFmpegKit.cancel(); } catch (Throwable ignored) {}
    }

    public interface Cb {
        void status(String s);
        void progress(int pct);
        void done(boolean ok, String msg, File out, boolean image);
    }

    interface Prog { void on(int pct); }
    interface BuildCmd { String build(boolean hardware); }

    private static final Handler H = new Handler(Looper.getMainLooper());

    // ------------------------------------------------------------------ public

    public static void exportVideo(final Activity a, final List<Clip> clips, final int resIdx, final int fpsIdx,
                                   final int qualIdx, final int mode, final int gifStart, final int gifDur,
                                   final int gifW, final Cb cb) {
        exportVideo(a, clips, resIdx, fpsIdx, qualIdx, mode, gifStart, gifDur, gifW, null, 22, 2, 0xFFFFFF, 2, cb);
    }

    /** Same export, but burns an SRT subtitle file into the finished video. */
    public static void exportVideo(final Activity a, final List<Clip> clips, final int resIdx, final int fpsIdx,
                                   final int qualIdx, final int mode, final int gifStart, final int gifDur,
                                   final int gifW, final File srt, final int capSize, final int capAlign,
                                   final int capColor, final int capOutline, final Cb cb) {
        cancelled = false;
        new Thread(() -> {
            try {
                if (clips.isEmpty()) { done(cb, false, "مفيش مقاطع", null, false); return; }
                final int fps = FPS[fpsIdx];
                int[] size = target(clips.get(0), RES_H[resIdx]);
                final int W = size[0], H = size[1];
                final long bps = bitrate(W, H, fps, qualIdx);
                List<File> parts = new ArrayList<>();
                long totalMs = 0;
                for (Clip c : clips) totalMs += Math.max(1, c.effMs());
                long doneMs = 0;

                for (int i = 0; i < clips.size(); i++) {
                    Clip c = clips.get(i);
                    status(cb, "بنصدّر مقطع " + (i + 1) + " من " + clips.size() + " ...");
                    File ov = Overlay.render(a, c, W, H);
                    File out = new File(a.getCacheDir(), "p" + i + "_" + System.currentTimeMillis() + ".mp4");
                    final long base = doneMs, span = Math.max(1, c.effMs()), tot = totalMs;
                    final File fout = out;
                    boolean ok = runWithFallback(hwf -> clipCmd(c, W, H, fps, bps, ov, fout, hwf),
                            span, pct -> progress(cb, (int) ((base + span * pct / 100) * 90 / tot)));
                    if (ov != null) ov.delete();
                    if (!ok) {
                        cleanup(parts);
                        out.delete();
                        if (cancelled) { done(cb, false, CANCELLED, null, false); return; }
                        done(cb, false, "التصدير وقف عند مقطع " + (i + 1) + ". جرّب تقصّر المقطع أو تشيل العكس/الزوم.", null, false);
                        return;
                    }
                    if (cancelled) { cleanup(parts); out.delete(); done(cb, false, CANCELLED, null, false); return; }
                    parts.add(out);
                    doneMs += c.effMs();
                }

                File finalFile = new File(a.getCacheDir(), "final_" + System.currentTimeMillis() + ".mp4");
                status(cb, "بنجمع المقاطع ...");
                boolean needTrans = false;
                for (int i = 0; i < clips.size() - 1; i++) if (clips.get(i).trans != 0) needTrans = true;

                final File joinOut = finalFile;
                boolean ok = needTrans
                        ? runWithFallback(hwf -> xfadeCmd(clips, parts, joinOut, W, H, fps, bps, hwf), totalMs, pct -> progress(cb, 90 + pct / 20))
                        : runWithFallback(hwf -> concatCmd(parts, joinOut), totalMs, pct -> progress(cb, 90 + pct / 20));
                cleanup(parts);
                if (!ok) {
                    finalFile.delete();
                    if (cancelled) { done(cb, false, CANCELLED, null, false); return; }
                    done(cb, false, "مشكلة في دمج المقاطع: " + tail(), null, false);
                    return;
                }
                if (cancelled) { finalFile.delete(); done(cb, false, CANCELLED, null, false); return; }

                if (srt != null && srt.exists() && srt.length() > 0) {
                    status(cb, "بنحط الترجمة على الفيديو ...");
                    File burned = new File(a.getCacheDir(), "final_sub_" + System.currentTimeMillis() + ".mp4");
                    String style = "FontName=Noto Naskh Arabic,FontSize=" + capSize
                            + ",PrimaryColour=&H00" + bgr(capColor)
                            + ",OutlineColour=&H00000000,BorderStyle=1,Outline=" + capOutline
                            + ",Shadow=0,Alignment=" + capAlign + ",MarginV=42";
                    String cmd = "-y -i \"" + finalFile.getAbsolutePath() + "\" -vf \"subtitles='"
                            + srt.getAbsolutePath().replace("'", "") + "':fontsdir=/system/fonts:force_style='" + style + "'\""
                            + " -c:v " + (hw ? "h264_mediacodec -b:v " + Math.max(400, bps / 1000) + "k" : "mpeg4 -q:v 3")
                            + " -pix_fmt yuv420p -c:a copy -movflags +faststart \"" + burned.getAbsolutePath() + "\"";
                    boolean b = runSync(cmd, totalMs, null);
                    if (!b && hw) { hw = false; b = runSync(cmd.replace("h264_mediacodec -b:v " + Math.max(400, bps / 1000) + "k", "mpeg4 -q:v 3"), totalMs, null); }
                    if (b) {
                        finalFile.delete();
                        finalFile = burned;
                    } else {
                        burned.delete();
                        finalFile.delete();
                        if (cancelled) { done(cb, false, CANCELLED, null, false); return; }
                        done(cb, false, "الترجمة مش اتحرقت على الفيديو: " + tail(), null, false);
                        return;
                    }
                }

                if (mode == MODE_GIF) {
                    status(cb, "بنعمل GIF ...");
                    File gif = new File(a.getCacheDir(), "gif_" + System.currentTimeMillis() + ".gif");
                    String cmd = "-y -ss " + gifStart + " -t " + gifDur + " -i \"" + finalFile.getAbsolutePath() + "\""
                            + " -vf \"fps=12,scale=" + gifW + ":-1:flags=lanczos,split[a][b];[a]palettegen=stats_mode=diff[p];[b][p]paletteuse=dither=bayer:bayer_scale=3\""
                            + " -loop 0 \"" + gif.getAbsolutePath() + "\"";
                    boolean g = runSync(cmd, gifDur * 1000L, null);
                    finalFile.delete();
                    if (cancelled) { gif.delete(); done(cb, false, CANCELLED, null, false); return; }
                    if (!g) { gif.delete(); done(cb, false, "الـ GIF فشل: " + tail(), null, false); return; }
                    done(cb, true, "", gif, true);
                    return;
                }

                if (mode == MODE_STILL) {
                    status(cb, "بنطلع الصورة ...");
                    File jpg = new File(a.getCacheDir(), "still_" + System.currentTimeMillis() + ".jpg");
                    String cmd = "-y -ss " + gifStart + " -i \"" + finalFile.getAbsolutePath() + "\" -frames:v 1 -q:v 2 \"" + jpg.getAbsolutePath() + "\"";
                    boolean s = runSync(cmd, 3000, null);
                    finalFile.delete();
                    if (cancelled) { jpg.delete(); done(cb, false, CANCELLED, null, false); return; }
                    if (!s) { jpg.delete(); done(cb, false, "الصورة فشلت: " + tail(), null, false); return; }
                    done(cb, true, "", jpg, true);
                    return;
                }

                done(cb, true, "", finalFile, false);
            } catch (Throwable t) {
                done(cb, false, cancelled ? CANCELLED : "خطأ: " + t.getClass().getSimpleName(), null, false);
            }
        }).start();
    }

    /** Mixes a recorded voice over a video, keeping the original sound underneath. */
    public static void muxVoice(final Activity a, final File video, final File voice, final int delayMs,
                                final int volPct, final Cb cb) {
        new Thread(() -> {
            try {
                File out = new File(a.getCacheDir(), "voice_" + System.currentTimeMillis() + ".mp4");
                String d = String.valueOf(Math.max(0, delayMs));
                String fc = "[1:a]adelay=" + d + "|" + d + ",volume=" + f(volPct / 100.0) + "[v];"
                        + "[0:a][v]amix=inputs=2:duration=first:dropout_transition=0[a]";
                String cmd = "-y -i \"" + video.getAbsolutePath() + "\" -i \"" + voice.getAbsolutePath() + "\""
                        + " -filter_complex \"" + fc + "\" -map 0:v -map \"[a]\" -c:v copy -c:a aac -b:a 160k"
                        + " -movflags +faststart \"" + out.getAbsolutePath() + "\"";
                boolean ok = runSync(cmd, 5000, null);
                if (!ok) { done(cb, false, "مش قادر أضيف التعليق: " + tail(), null, false); return; }
                done(cb, true, "", out, false);
            } catch (Throwable t) {
                done(cb, false, "خطأ: " + t.getClass().getSimpleName(), null, false);
            }
        }).start();
    }

    // ------------------------------------------------------------------ commands

    static String clipCmd(Clip c, int W, int H, int fps, long bps, File ov, File out, boolean hardware) {
        double ss = c.startMs / 1000.0;
        double t = c.srcLen() / 1000.0;
        double eff = c.effMs() / 1000.0;

        StringBuilder cmd = new StringBuilder();
        cmd.append("-y -ss ").append(f(ss)).append(" -t ").append(f(t)).append(" -i \"").append(c.path).append("\"");
        int aIdx = -1, oIdx = -1;
        if (!c.hasAudio) {
            cmd.append(" -f lavfi -t ").append(f(eff)).append(" -i anullsrc=r=44100:cl=stereo");
            aIdx = 1;
        }
        if (ov != null) {
            cmd.append(" -loop 1 -i \"").append(ov.getAbsolutePath()).append("\"");
            oIdx = c.hasAudio ? 1 : 2;
        }

        StringBuilder v = new StringBuilder("setpts=PTS-STARTPTS");
        if (c.reverse) v.append(",reverse,setpts=PTS-STARTPTS");
        if (c.speed != 1f) v.append(",setpts=PTS/").append(f(c.speed));
        v.append(",fps=").append(fps);
        if (c.rotate == 90) v.append(",transpose=1");
        else if (c.rotate == 180) v.append(",transpose=1,transpose=1");
        else if (c.rotate == 270) v.append(",transpose=2");
        v.append(",scale=").append(W).append(":").append(H).append(":force_original_aspect_ratio=decrease");
        v.append(",pad=").append(W).append(":").append(H).append(":(ow-iw)/2:(oh-ih)/2:color=black");
        v.append(",setsar=1");
        String mo = motion(c, W, H, fps, eff);
        if (!mo.isEmpty()) v.append(",").append(mo).append(",fps=").append(fps);
        String look = lookChain(c);
        if (!look.isEmpty()) v.append(",").append(look);
        v.append(",format=yuv420p");
        if (c.freezeMs > 0) v.append(",tpad=stop_mode=clone:stop_duration=").append(f(c.freezeMs / 1000.0));

        StringBuilder ab = new StringBuilder();
        if (c.hasAudio) {
            ab.append("[0:a]asetpts=PTS-STARTPTS");
            if (c.reverse) ab.append(",areverse");
            String at = atempo(c.speed);
            if (!at.isEmpty()) ab.append(",").append(at);
            if (c.volume != 100) ab.append(",volume=").append(f(c.volume / 100.0));
            if (c.normalizeAudio) ab.append(",dynaudnorm=f=200:g=15:p=0.9");
            if (c.freezeMs > 0) ab.append(",apad=pad_dur=").append(f(c.freezeMs / 1000.0));
        } else {
            ab.append("[").append(aIdx).append(":a]anull");
        }

        StringBuilder fc = new StringBuilder();
        fc.append("[0:v]").append(v).append("[vb]");
        if (ov != null) {
            fc.append(";[").append(oIdx).append(":v]format=rgba[ovp]");
            fc.append(";[vb][ovp]overlay=0:0:shortest=1[v]");
        } else {
            fc.append(";[vb]null[v]");
        }
        fc.append(";").append(ab).append("[a]");

        cmd.append(" -filter_complex \"").append(fc).append("\" -map \"[v]\" -map \"[a]\"");
        cmd.append(" ").append(venc(hardware, bps));
        cmd.append(" -c:a aac -b:a 128k -ar 44100");
        cmd.append(" -t ").append(f(eff));
        cmd.append(" -movflags +faststart \"").append(out.getAbsolutePath()).append("\"");
        return cmd.toString();
    }

    static String concatCmd(List<File> parts, File out) {
        StringBuilder list = new StringBuilder();
        for (File p : parts) list.append("file '").append(p.getAbsolutePath()).append("'\n");
        File lf = new File(out.getParentFile(), "list_" + System.currentTimeMillis() + ".txt");
        try (FileOutputStream os = new FileOutputStream(lf)) {
            os.write(list.toString().getBytes("UTF-8"));
        } catch (Exception e) {
            return "-y -version";
        }
        return "-y -f concat -safe 0 -i \"" + lf.getAbsolutePath() + "\" -c copy -movflags +faststart \""
                + out.getAbsolutePath() + "\"";
    }

    static String xfadeCmd(List<Clip> clips, List<File> parts, File out, int W, int H, int fps, long bps, boolean hardware) {
        int n = parts.size();
        StringBuilder cmd = new StringBuilder("-y");
        for (File p : parts) cmd.append(" -i \"").append(p.getAbsolutePath()).append("\"");
        StringBuilder fc = new StringBuilder();
        double acc = clips.get(0).effMs() / 1000.0;
        String lastV = "[0:v]", lastA = "[0:a]";
        for (int i = 1; i < n; i++) {
            double d = Math.max(0.05, clips.get(i - 1).transMs / 1000.0);
            if (clips.get(i - 1).trans == 0) d = 0.05;
            double offset = Math.max(0.02, acc - d);
            String tv = "[v" + i + "]", ta = "[a" + i + "]";
            String tr = Filters.TRANS_ID[Math.max(0, Math.min(clips.get(i - 1).trans, Filters.TRANS_ID.length - 1))];
            if (tr.equals("none")) tr = "fade";
            fc.append(lastV).append("[").append(i).append(":v]xfade=transition=").append(tr)
                    .append(":duration=").append(f(d)).append(":offset=").append(f(offset)).append(tv).append(";");
            fc.append(lastA).append("[").append(i).append(":a]acrossfade=d=").append(f(d)).append(":c1=tri:c2=tri").append(ta).append(";");
            acc = offset + d + clips.get(i).effMs() / 1000.0;
            lastV = tv; lastA = ta;
        }
        String graph = fc.substring(0, fc.length() - 1);
        cmd.append(" -filter_complex \"").append(graph).append("\" -map \"").append(lastV).append("\" -map \"").append(lastA).append("\"");
        cmd.append(" ").append(venc(hardware, bps));
        cmd.append(" -c:a aac -b:a 128k -ar 44100 -movflags +faststart \"").append(out.getAbsolutePath()).append("\"");
        return cmd.toString();
    }

    static String venc(boolean hardware, long bps) {
        if (hardware) return "-c:v h264_mediacodec -b:v " + Math.max(400, bps / 1000) + "k -pix_fmt yuv420p";
        return "-c:v mpeg4 -q:v 3 -pix_fmt yuv420p";
    }

    static String motion(Clip c, int W, int H, int fps, double effSec) {
        if (c.motion == 0) return "";
        long n = Math.max(2, (long) (effSec * fps));
        String base = "d=1:s=" + W + "x" + H + ":fps=" + fps;
        switch (c.motion) {
            case 1: return "zoompan=z='min(1+0.35*on/" + n + ",1.35)':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':" + base;
            case 2: return "zoompan=z='max(1.35-0.35*on/" + n + ",1.0)':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':" + base;
            case 3: return "zoompan=z='1.2':x='(iw-iw/zoom)*on/" + n + "':y='(ih-ih/zoom)/2':" + base;
            case 4: return "zoompan=z='1.2':x='(iw-iw/zoom)*(1-on/" + n + ")':y='(ih-ih/zoom)/2':" + base;
            case 5: return "zoompan=z='1.2':x='(iw-iw/zoom)/2':y='(ih-ih/zoom)*on/" + n + "':" + base;
            default: return "";
        }
    }

    static String lookChain(Clip c) {
        StringBuilder sb = new StringBuilder();
        String base = Filters.LOOK_CHAIN[Math.max(0, Math.min(c.filter, Filters.LOOK_CHAIN.length - 1))];
        if (!base.isEmpty()) sb.append(base);
        if (c.hue != 0 || c.sat != 100) {
            if (sb.length() > 0) sb.append(",");
            sb.append("hue=h=").append(c.hue).append(":s=").append(f(c.sat / 100.0));
        }
        if (c.bright != 0 || c.contrast != 100 || c.gamma != 100) {
            if (sb.length() > 0) sb.append(",");
            sb.append("eq=brightness=").append(f(c.bright / 200.0))
                    .append(":contrast=").append(f(c.contrast / 100.0))
                    .append(":gamma=").append(f(c.gamma / 100.0));
        }
        if (c.rSh != 0 || c.gSh != 0 || c.bSh != 0) {
            if (sb.length() > 0) sb.append(",");
            sb.append("colorbalance=rs=").append(f(c.rSh / 100.0))
                    .append(":gs=").append(f(c.gSh / 100.0))
                    .append(":bs=").append(f(c.bSh / 100.0));
        }
        return sb.toString();
    }

    static String atempo(float s) {
        if (Math.abs(s - 1f) < 0.001f) return "";
        StringBuilder sb = new StringBuilder();
        float v = s;
        while (v > 2f) { sb.append("atempo=2.0,"); v /= 2f; }
        while (v < 0.5f) { sb.append("atempo=0.5,"); v /= 0.5f; }
        sb.append("atempo=").append(f(v));
        return sb.toString();
    }

    // ------------------------------------------------------------------ sizes

    static int[] target(Clip first, int base) {
        int w = first.srcW, h = first.srcH;
        if (first.rotation == 90 || first.rotation == 270) { int t = w; w = h; h = t; }
        if (w <= 0 || h <= 0) { w = 1080; h = 1920; }
        double aspect = (double) w / (double) h;
        int W, H;
        if (aspect >= 1) { H = base; W = (int) Math.round(base * aspect); }
        else { W = base; H = (int) Math.round(base / aspect); }
        W = Math.max(2, W) & ~1;
        H = Math.max(2, H) & ~1;
        return new int[]{W, H};
    }

    static long bitrate(int W, int H, int fps, int qualIdx) {
        double raw = (double) W * H * fps * 0.10;
        double mul = QUAL_MUL[Math.max(0, Math.min(qualIdx, QUAL_MUL.length - 1))];
        long b = (long) (raw * mul);
        return Math.max(1_000_000L, Math.min(45_000_000L, b));
    }

    // ------------------------------------------------------------------ running

    /** Runs a command and hands back the full ffmpeg log (used by the silence detector). */
    static String runCapture(String cmd) {
        final CountDownLatch latch = new CountDownLatch(1);
        final String[] logs = {""};
        try {
            FFmpegKit.executeAsync(cmd,
                    session -> {
                        try {
                            String l = session.getAllLogsAsString();
                            logs[0] = l == null ? "" : l;
                        } catch (Exception ignored) {}
                        latch.countDown();
                    }, null, null);
            latch.await();
        } catch (Throwable t) {
            return "";
        }
        return logs[0];
    }

    static boolean runWithFallback(BuildCmd b, long durMs, Prog p) {
        if (cancelled) return false;
        boolean ok = runSync(b.build(hw), durMs, p);
        if (!ok && hw && !cancelled) {
            hw = false;
            ok = runSync(b.build(false), durMs, p);
        }
        return ok;
    }

    static boolean runSync(String cmd, long durMs, Prog p) {
        if (cancelled) return false;
        final CountDownLatch latch = new CountDownLatch(1);
        final boolean[] ok = {false};
        try {
            FFmpegKit.executeAsync(cmd,
                    session -> {
                        ok[0] = ReturnCode.isSuccess(session.getReturnCode());
                        try {
                            String l = session.getAllLogsAsString();
                            lastLog = l == null ? "" : (l.length() > 400 ? l.substring(l.length() - 400) : l);
                        } catch (Exception ignored) {}
                        latch.countDown();
                    },
                    log -> {},
                    stats -> {
                        if (p != null && durMs > 0) {
                            int pct = (int) Math.min(100, Math.max(0, stats.getTime() * 100 / durMs));
                            p.on(pct);
                        }
                    });
            latch.await();
        } catch (Throwable t) {
            return false;
        }
        if (cancelled) return false;
        return ok[0];
    }

    static String tail() {
        String l = lastLog;
        if (l == null) l = "";
        l = l.replace("\n", " ");
        return l.length() > 160 ? l.substring(l.length() - 160) : l;
    }

    private static void cleanup(List<File> parts) {
        for (File f : parts) f.delete();
    }

    private static void status(final Cb cb, final String s) { H.post(() -> cb.status(s)); }
    private static void progress(final Cb cb, final int p) { H.post(() -> cb.progress(Math.min(100, Math.max(0, p)))); }
    private static void done(final Cb cb, final boolean ok, final String msg, final File f, final boolean img) {
        H.post(() -> cb.done(ok, msg, f, img));
    }

    static String f(double v) { return String.format(Locale.US, "%.3f", v); }

    /** Android colour int to the BBGGRR order libass wants. */
    static String bgr(int color) {
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        return String.format(Locale.US, "%02X%02X%02X", b, g, r);
    }
}
