package com.samgoba.montaj;

import android.app.Activity;
import android.content.Intent;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.Effect;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.ProgressHolder;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.VideoEncoderSettings;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class VidMain extends Activity {
    private static final int REQ = 5;

    private final List<Uri> items = new ArrayList<>();
    private int mode = 1;      // 0 max, 1 balanced, 2 target size
    private int target = 0;    // 0 medium 50%, 1 low 25%
    private int codec = 0;     // 0 H.265, 1 H.264
    private int resChoice = 0; // 0 keep source, 1 = 1080p, 2 = 720p, 3 = 480p
    private String customMb = "";
    private boolean running = false;
    private int cur = 0;
    private Transformer transformer;
    private File curOut;
    private long totalIn, totalOut;
    private int okCount, failCount;
    private String status = "";
    private int pct = 0;
    private String stamp;
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView txtStatus;
    private ProgressBar bar;
    private EditText edMb;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); build(); handleShare(getIntent()); }

    @Override protected void onResume() {
        super.onResume();
        if (!running && !Sx.stamp(this).equals(stamp)) build();
    }

    private void build() {
        stamp = Sx.stamp(this);
        Sx.Page p = new Sx.Page(this, Sx.t(this, "ضاغط الفيديو", "Video Compressor"), true, !isTaskRoot());
        LinearLayout body = p.body;

        Sx.add(body, Sx.header(this, Sx.t(this, "١) اختار الفيديوهات", "1) Choose videos")));
        Sx.add(body, Sx.button(this, Sx.t(this, "اختار فيديو أو أكتر", "Pick one or more videos"), false, v -> pick()));
        TextView c = Sx.note(this, items.isEmpty() ? Sx.t(this, "لسه مفيش فيديو مختار", "No video selected yet")
                : Sx.t(this, "الفيديوهات المختارة: ", "Selected videos: ") + items.size());
        c.setPadding(0, Sx.dp(this, 8), 0, 0);
        Sx.add(body, c);

        Sx.add(body, Sx.header(this, Sx.t(this, "٢) الوضع", "2) Mode")));
        Sx.add(body, Sx.choices(this, new String[]{
                Sx.t(this, "أقصى ضغط: أصغر حجم ممكن والجودة مش مهمة", "Maximum compression: smallest possible, quality does not matter"),
                Sx.t(this, "متوازن: أقل حجم ممكن مع الحفاظ على الجودة", "Balanced: as small as possible while keeping quality"),
                Sx.t(this, "حجم مستهدف: متوسط أو صغير مع أحسن جودة ممكنة", "Target size: medium or small with the best quality possible")},
                mode, i -> { mode = i; build(); }));

        if (mode == 2) {
            Sx.add(body, Sx.header(this, Sx.t(this, "الحجم المستهدف", "Target size")));
            Sx.add(body, Sx.choices(this, new String[]{
                    Sx.t(this, "متوسط: حوالي نص حجم الأصل (50%)", "Medium: about half the original (50%)"),
                    Sx.t(this, "صغير: حوالي ربع حجم الأصل (25%)", "Small: about a quarter of the original (25%)")},
                    target, i -> target = i));
            edMb = new EditText(this);
            edMb.setHint(Sx.t(this, "أو اكتب حجم بالميجا لكل فيديو (اختياري)", "Or type a size in MB per video (optional)"));
            edMb.setHintTextColor(Sx.sub(this));
            edMb.setTextColor(Sx.fg(this));
            edMb.setInputType(InputType.TYPE_CLASS_NUMBER);
            edMb.setText(customMb);
            Sx.add(body, edMb);
        }

        Sx.add(body, Sx.header(this, Sx.t(this, "الكودك", "Codec")));
        Sx.add(body, Sx.choices(this, new String[]{
                Sx.t(this, "H.265 (حجم أصغر، لو الموبايل مش بيدعمه بيرجع H.264 لوحده)", "H.265 (smaller; falls back to H.264 on phones that cannot encode it)"),
                Sx.t(this, "H.264 (بيشتغل على أي جهاز)", "H.264 (plays everywhere)")},
                codec, i -> codec = i));

        Sx.add(body, Sx.header(this, Sx.t(this, "المقاس", "Resolution")));
        Sx.add(body, Sx.choices(this, new String[]{
                Sx.t(this, "زي ما هي (نفس مقاس الأصل، والضغط في البت ريت بس)", "As it is (source resolution; bitrate is what gets compressed)"),
                "1080p", "720p", "480p"}, resChoice, i -> { resChoice = i; build(); }));
        Sx.add(body, Sx.note(this, resNote()));

        Sx.add(body, Sx.header(this, Sx.t(this, "٣) ابدأ", "3) Start")));
        Sx.add(body, Sx.button(this, Sx.t(this, "ابدأ الضغط", "Start compressing"), true, v -> start()));
        Sx.add(body, Sx.button(this, Sx.t(this, "إيقاف", "Stop"), false, v -> stop()));
        bar = Sx.progress(this);
        ((LinearLayout.LayoutParams) bar.getLayoutParams()).topMargin = Sx.dp(this, 14);
        bar.setProgress(pct);
        Sx.add(body, bar);
        txtStatus = Sx.text(this, status, 14, false);
        txtStatus.setPadding(0, Sx.dp(this, 8), 0, 0);
        Sx.add(body, txtStatus);
        Sx.add(body, Sx.note(this, Sx.t(this,
                "الناتج بيتحفظ في: Movies/VideoCompressor . الأصل مبيتمسحش. سيب الشاشة شغالة أثناء الضغط. الحجم النهائي تقريبي (الموبايل بيضغط بالهاردوير) وبيتعرض بعد كل فيديو.",
                "Output goes to: Movies/VideoCompressor . Originals are kept. Keep the screen on while compressing. Final size is approximate (the phone uses its hardware encoder) and shown after each video.")));
    }


    /** What the chosen size will actually do to the first selected video, in plain words. */
    private String resNote() {
        if (items.isEmpty()) {
            return Sx.t(this,
                    "الاختيار بيطبق على كل الفيديوهات اللي هتختارها. لو الأصل أصغر من المقاس اللي اخترته، بيفضل زي ما هو — مفيش تكبير خالص.",
                    "The choice applies to every video you pick. If the source is smaller than the size you chose it stays as it is - nothing is ever upscaled.");
        }
        int w = 0, h = 0;
        try {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(this, items.get(0));
            w = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            h = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            String ro = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if (ro != null) {
                int rr = Integer.parseInt(ro);
                if (rr == 90 || rr == 270) { int t = w; w = h; h = t; }
            }
            r.release();
        } catch (Exception ignored) {}
        if (w <= 0 || h <= 0) return "";
        int shortSide = Math.min(w, h);
        String src = w + "×" + h;
        if (resChoice == 0) {
            return Sx.t(this, "الأول: " + src + ". الناتج هيفضل بنفس المقاس، والضغط في البت ريت.",
                    "First video: " + src + ". The output keeps that size; only the bitrate is compressed.");
        }
        int want = resChoice == 1 ? 1080 : resChoice == 2 ? 720 : 480;
        if (want >= shortSide) {
            return Sx.t(this, "الأول: " + src + "، وهو أصغر من " + want + "p، فالناتج هيفضل " + shortSide + "p — مفيش تكبير.",
                    "First video: " + src + ", which is smaller than " + want + "p, so the output stays " + shortSide + "p - nothing is upscaled.");
        }
        return Sx.t(this, "الأول: " + src + ". الناتج هيبقى " + want + "p.",
                "First video: " + src + ". The output will be " + want + "p.");
    }

    private void handleShare(Intent in) {
        if (in == null) return;
        String a = in.getAction();
        java.util.ArrayList<Uri> got = new java.util.ArrayList<>();
        if (Intent.ACTION_SEND.equals(a)) {
            Uri u = in.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) got.add(u);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(a)) {
            java.util.ArrayList<Uri> l = in.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (l != null) got.addAll(l);
        }
        if (got.isEmpty()) return;
        if (running) return;
        items.clear();
        items.addAll(got);
        totalIn = totalOut = 0; okCount = failCount = 0; status = ""; pct = 0;
        build();
    }

    @Override protected void onNewIntent(Intent in) { super.onNewIntent(in); setIntent(in); handleShare(in); }

    private void pick() {
        if (running) return;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("video/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, REQ);
    }

    @Override protected void onActivityResult(int req, int res, Intent d) {
        super.onActivityResult(req, res, d);
        if (req != REQ || res != RESULT_OK || d == null) return;
        items.clear();
        if (d.getClipData() != null) {
            for (int i = 0; i < d.getClipData().getItemCount(); i++) items.add(d.getClipData().getItemAt(i).getUri());
        } else if (d.getData() != null) items.add(d.getData());
        totalIn = totalOut = 0; okCount = failCount = 0; status = ""; pct = 0;
        build();
    }

    private void stop() {
        if (running && transformer != null) {
            try { transformer.cancel(); } catch (Exception ignored) {}
            running = false;
            items.clear();
            status = Sx.t(this, "اتوقف.", "Stopped.");
            if (curOut != null) curOut.delete();
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            build();
        }
    }

    private void start() {
        if (running) return;
        if (items.isEmpty()) { Toast.makeText(this, Sx.t(this, "اختار فيديو الأول", "Pick a video first"), Toast.LENGTH_LONG).show(); return; }
        if (android.os.Build.VERSION.SDK_INT <= 28 && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
            return;
        }
        if (edMb != null) customMb = edMb.getText().toString().trim();
        running = true; cur = 0; totalIn = totalOut = 0; okCount = failCount = 0;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        runNext();
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        super.onRequestPermissionsResult(rc, p, r);
        if (r.length > 0 && r[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) start();
    }

    private void runNext() {
        if (cur >= items.size()) { finishAll(); return; }
        final Uri u = items.get(cur);
        final String name = Sx.displayName(this, u);
        final long inSize = Sx.sizeOf(this, u);

        long durMs = 0, srcBr = 0; int w = 0, hgt = 0, rot = 0;
        try {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(this, u);
            durMs = Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            w = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            hgt = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            String ro = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if (ro != null) rot = Integer.parseInt(ro);
            String br = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE);
            if (br != null) srcBr = Long.parseLong(br);
            r.release();
        } catch (Exception e) {
            failCount++; cur++; runNext(); return;
        }
        if (rot == 90 || rot == 270) { int t = w; w = hgt; hgt = t; }

        // ---- plan ----
        double sec = Math.max(1, durMs / 1000.0);
        double bpp = codec == 0 ? 0.06 : 0.085;     // bits per pixel per frame at 30 fps, hardware encoder
        int audioBr = 96000;
        int shortSide = Math.min(w, hgt);
        int newShort = shortSide;
        int chosen = resChoice == 0 ? 0 : (resChoice == 1 ? 1080 : resChoice == 2 ? 720 : 480);
        long vbr;
        if (chosen > 0) {
            // the chosen size wins, but a smaller source is never blown up
            newShort = Math.min(shortSide, chosen);
            if (mode == 2) {
                double wantBytes;
                if (!customMb.isEmpty()) {
                    try { wantBytes = Double.parseDouble(customMb) * 1048576.0; } catch (Exception e) { wantBytes = inSize * 0.5; }
                } else wantBytes = inSize * (target == 0 ? 0.5 : 0.25);
                vbr = Math.max(100000, (long) (wantBytes * 8 / sec - audioBr));
            } else {
                double px = (double) newShort * newShort * ((double) Math.max(w, hgt) / shortSide);
                double bp = codec == 0 ? (mode == 0 ? 0.04 : 0.06) : (mode == 0 ? 0.055 : 0.085);
                vbr = (long) Math.max(120000, px * 30 * bp);
                if (mode == 1 && srcBr > 0) vbr = Math.min(vbr, (long) (srcBr * 0.8));
            }
        } else if (mode == 0) {
            newShort = Math.min(shortSide, 360);
            double px = (double) newShort * newShort * ((double) Math.max(w, hgt) / shortSide);
            vbr = (long) Math.max(120000, px * 30 * (codec == 0 ? 0.04 : 0.055));
        } else if (mode == 1) {
            newShort = Math.min(shortSide, 1080);
            double px = (double) newShort * newShort * ((double) Math.max(w, hgt) / shortSide);
            vbr = (long) (px * 30 * bpp);
            if (srcBr > 0) vbr = Math.min(vbr, (long) (srcBr * 0.8));
        } else {
            double wantBytes;
            if (!customMb.isEmpty()) {
                try { wantBytes = Double.parseDouble(customMb) * 1048576.0; } catch (Exception e) { wantBytes = inSize * 0.5; }
            } else wantBytes = inSize * (target == 0 ? 0.5 : 0.25);
            vbr = (long) (wantBytes * 8 / sec - audioBr);
            vbr = Math.max(vbr, 100000);
            // choose resolution so bits per pixel stays reasonable
            double pxWanted = vbr / (30 * (codec == 0 ? 0.05 : 0.07));
            double aspect = (double) Math.max(w, hgt) / shortSide;
            int s = (int) Math.sqrt(pxWanted / aspect);
            int[] ladder = {1080, 720, 540, 480, 360, 270, 240};
            newShort = shortSide;
            if (s < shortSide) {
                newShort = 240;
                for (int L : ladder) if (L <= s + 20 && L <= shortSide) { newShort = L; break; }
            }
        }
        if (srcBr > 0 && vbr > srcBr) { vbr = srcBr; }
        double scale = Math.min(1.0, (double) newShort / shortSide);
        int outH = (int) (Math.max(w, hgt) == hgt ? Math.round(hgt * scale) : Math.round(hgt * scale));
        outH = outH / 2 * 2;
        long estBytes = (long) ((vbr + audioBr) * sec / 8);

        final String planTxt = Sx.t(this, "بيضغط ", "Compressing ") + (cur + 1) + "/" + items.size() + " : " + name
                + "\n" + Sx.t(this, "المقاس: ", "Size: ") + (scale < 1 ? newShort + "p" : Sx.t(this, "نفس الأصل", "same as source"))
                + (chosen > 0 && chosen > shortSide ? Sx.t(this, " (الأصل أصغر من الاختيار، فمفيش تكبير)", " (source is smaller than the choice, so no upscaling)") : "")
                + Sx.t(this, " | بت ريت الفيديو: ", " | video bitrate: ") + (vbr / 1000) + " kbps"
                + Sx.t(this, " | تقدير الحجم: ", " | estimated size: ") + Sx.mb(estBytes);
        status = planTxt;
        if (txtStatus != null) txtStatus.setText(status);

        curOut = new File(getCacheDir(), "vc_" + System.nanoTime() + ".mp4");
        VideoEncoderSettings ves = new VideoEncoderSettings.Builder().setBitrate((int) Math.min(vbr, Integer.MAX_VALUE)).build();
        List<Effect> vfx = new ArrayList<>();
        if (scale < 1.0) vfx.add(Presentation.createForHeight(outH));
        EditedMediaItem em = new EditedMediaItem.Builder(MediaItem.fromUri(u))
                .setEffects(new Effects(Collections.<AudioProcessor>emptyList(), vfx)).build();
        transformer = new Transformer.Builder(this)
                .setVideoMimeType(codec == 0 ? MimeTypes.VIDEO_H265 : MimeTypes.VIDEO_H264)
                .setEncoderFactory(new DefaultEncoderFactory.Builder(this).setRequestedVideoEncoderSettings(ves).build())
                .addListener(new Transformer.Listener() {
                    @Override public void onCompleted(Composition c, ExportResult r) { done(true, name, inSize, null); }
                    @Override public void onError(Composition c, ExportResult r, ExportException e) { done(false, name, inSize, e.getMessage()); }
                }).build();
        transformer.start(em, curOut.getAbsolutePath());
        poll();
    }

    private void poll() {
        h.postDelayed(() -> {
            if (!running || transformer == null) return;
            ProgressHolder ph = new ProgressHolder();
            int st = transformer.getProgress(ph);
            if (st == Transformer.PROGRESS_STATE_AVAILABLE) {
                pct = ph.progress;
                if (bar != null) bar.setProgress(pct);
            }
            poll();
        }, 500);
    }

    private void done(boolean ok, String name, long inSize, String err) {
        if (!running) return;
        File out = curOut;
        if (ok && out != null && out.exists()) {
            long outSize = out.length();
            if (inSize > 0 && outSize >= inSize) {
                out.delete();
                status = Sx.t(this, "الناتج طلع أكبر من الأصل فاتساب زي ما هو: ", "Result was bigger than the original, so it was left as is: ") + name;
            } else {
                String base = name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name;
                boolean saved = Sx.saveToGallery(this, out, base + "_c.mp4", "video/mp4", true, "VideoCompressor");
                out.delete();
                if (saved) { okCount++; totalIn += Math.max(0, inSize); totalOut += outSize; }
                else failCount++;
            }
        } else {
            if (out != null) out.delete();
            failCount++;
            status = Sx.t(this, "فشل: ", "Failed: ") + name + (err == null ? "" : " (" + err + ")");
        }
        cur++;
        pct = 0;
        runNext();
    }

    private void finishAll() {
        running = false;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        String saved = totalIn > 0 ? String.format(Locale.US, "%.0f%%", 100.0 * (totalIn - totalOut) / totalIn) : "0%";
        status = Sx.t(this, "✅ خلص. اتضغط: ", "✅ Done. Compressed: ") + okCount
                + Sx.t(this, " | فشل/اتساب: ", " | failed/left: ") + failCount
                + "\n" + Sx.t(this, "قبل: ", "Before: ") + Sx.mb(totalIn) + Sx.t(this, "  بعد: ", "  After: ") + Sx.mb(totalOut)
                + Sx.t(this, "  توفير: ", "  Saved: ") + saved;
        items.clear();
        pct = 100;
        build();
    }
}
