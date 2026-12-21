package com.samgoba.montaj;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** GIF to MP4. Also opens from the share sheet (image/gif). */
public class GifActivity extends Activity {
    private static final int REQ = 61;
    private static final int REQ2 = 62;
    private Uri gif;
    private boolean running;
    private String status = "";
    private int pct;
    private String stamp;
    private TextView txt;
    private ProgressBar bar;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
        handleShare(getIntent());
    }

    @Override protected void onNewIntent(Intent in) { super.onNewIntent(in); setIntent(in); handleShare(in); }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (gif != null) out.putString("gif", gif.toString());
    }

    @Override protected void onRestoreInstanceState(Bundle in) {
        super.onRestoreInstanceState(in);
        String g = in == null ? null : in.getString("gif");
        if (g != null && gif == null) gif = Uri.parse(g);
    }

    @Override protected void onResume() { super.onResume(); if (!Sx.stamp(this).equals(stamp)) build(); }

    private void handleShare(Intent in) {
        if (in == null || running) return;
        if (Intent.ACTION_SEND.equals(in.getAction())) {
            Uri u = in.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) { gif = u; status = ""; build(); }
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(in.getAction())) {
            java.util.ArrayList<Uri> l = in.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (l != null && !l.isEmpty()) { gif = l.get(0); status = ""; build(); }
        }
    }

    private void build() {
        stamp = Sx.stamp(this);
        Sx.Page p = new Sx.Page(this, Sx.t(this, "GIF إلى MP4", "GIF to MP4"), true, !isTaskRoot());
        LinearLayout b = p.body;
        Sx.add(b, Sx.button(this, Sx.t(this, "اختار صورة GIF", "Pick a GIF"), false, v -> {
            if (running) return;
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/gif", "image/*", "application/octet-stream"});
            startActivityForResult(i, REQ);
        }));
        Sx.add(b, Sx.button(this, Sx.t(this, "اختار من أي مكان (أي ملف)", "Pick from anywhere (any file)"), false, v -> {
            if (running) return;
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ2);
        }));
        TextView sel = Sx.note(this, gif == null ? Sx.t(this, "لسه مفيش GIF مختار", "No GIF selected yet")
                : "🖼️ " + Sx.displayName(this, gif));
        sel.setPadding(0, Sx.dp(this, 8), 0, 0);
        Sx.add(b, sel);
        Sx.add(b, Sx.button(this, Sx.t(this, "حوّل إلى MP4", "Convert to MP4"), true, v -> start()));
        bar = Sx.progress(this);
        ((LinearLayout.LayoutParams) bar.getLayoutParams()).topMargin = Sx.dp(this, 14);
        bar.setProgress(pct);
        Sx.add(b, bar);
        txt = Sx.text(this, status, 14, false);
        txt.setPadding(0, Sx.dp(this, 8), 0, 0);
        Sx.add(b, txt);
        Sx.add(b, Sx.note(this, Sx.t(this, "الناتج بيتحفظ في Movies/مونتاج. الـGIF مفيهوش صوت فالفيديو من غير صوت. الألوان ممكن تتغير شوية.",
                "Saved to Movies/مونتاج. A GIF has no sound, so the MP4 is silent. Colors may shift slightly.")));
    }

    @Override protected void onActivityResult(int rq, int rs, Intent d) {
        super.onActivityResult(rq, rs, d);
        if (rq != REQ && rq != REQ2) return;
        if (rs != RESULT_OK || d == null) return;
        Uri u = d.getData();
        if (u == null && d.getClipData() != null && d.getClipData().getItemCount() > 0) {
            u = d.getClipData().getItemAt(0).getUri();
        }
        if (u == null) {
            Toast.makeText(this, Sx.t(this, "الملف اللي اخترته مش متاح للتطبيق", "The file you picked is not available to the app"), Toast.LENGTH_LONG).show();
            return;
        }
        gif = u;
        status = "";
        build();
        checkIsGif(u);
    }

    /** Providers often report a GIF as octet-stream, so look at the bytes instead of trusting the type. */
    private void checkIsGif(final Uri u) {
        new Thread(() -> {
            boolean isGif;
            try (java.io.InputStream in = getContentResolver().openInputStream(u)) {
                byte[] head = new byte[6];
                int n = in == null ? -1 : in.read(head);
                isGif = n == 6 && head[0] == 'G' && head[1] == 'I' && head[2] == 'F';
            } catch (Exception e) {
                isGif = false;
            }
            final boolean ok = isGif;
            h.post(() -> {
                if (!ok) {
                    gif = null;
                    status = Sx.t(GifActivity.this, "الملف ده مش GIF. اختار ملف بينتهي بـ .gif", "That file is not a GIF. Pick a .gif file");
                    build();
                }
            });
        }).start();
    }

    private void start() {
        if (running) return;
        if (gif == null) { Toast.makeText(this, Sx.t(this, "اختار GIF الأول", "Pick a GIF first"), Toast.LENGTH_LONG).show(); return; }
        if (!Util.ensureWritePermission(this)) {
            Toast.makeText(this, Sx.t(this, "محتاجين إذن التخزين. دوس تاني بعد ما توافق.", "Storage permission needed. Tap again after allowing."), Toast.LENGTH_LONG).show();
            return;
        }
        running = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        status = Sx.t(this, "بنجهز الملف...", "Preparing...");
        txt.setText(status);
        final Uri src = gif;
        new Thread(() -> {
            File in = Util.copyToCache(this, src, "gif", ".gif");
            h.post(() -> {
                if (in == null) {
                    end(false, Sx.t(this, "مش قادر أقرا الملف من المكان ده. جرّب تحفظه في التنزيلات الأول أو تختار من أي مكان",
                            "Cannot read the file from that location. Try saving it to Downloads first, or use Pick from anywhere"));
                    return;
                }
                run(in);
            });
        }).start();
    }

    private void run(File in) {
        String stampName = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File out = new File(getCacheDir(), "gif_" + stampName + ".mp4");
        String cmd = "-y -i \"" + in.getAbsolutePath() + "\" -an -vf \"scale=trunc(iw/2)*2:trunc(ih/2)*2,format=yuv420p\" -c:v mpeg4 -q:v 3 -movflags +faststart \"" + out.getAbsolutePath() + "\"";
        long dur = Util.durationMs(in.getAbsolutePath());
        status = Sx.t(this, "بيحوّل...", "Converting...");
        txt.setText(status);
        Ffm.run(cmd, dur, new Ffm.Callback() {
            @Override public void onProgress(int p) { pct = p; if (bar != null) bar.setProgress(p); }
            @Override public void onDone(boolean ok, String tail) {
                if (!ok || !out.exists() || out.length() == 0) { out.delete(); end(false, Sx.t(GifActivity.this, "مشكلة في التحويل", "Conversion failed")); return; }
                boolean saved = Util.saveToStore(GifActivity.this, out, "video/mp4", out.getName(), false);
                out.delete();
                end(saved, saved ? Sx.t(GifActivity.this, "خلص! الملف في Movies/مونتاج", "Done! Saved in Movies/مونتاج")
                        : Sx.t(GifActivity.this, "اتحوّل بس مش قادر أحفظه", "Converted but could not save"));
            }
        });
    }

    private void end(boolean ok, String msg) {
        running = false;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        status = (ok ? "✅ " : "❌ ") + msg;
        pct = ok ? 100 : 0;
        Util.clearCache(this);
        build();
    }
}
