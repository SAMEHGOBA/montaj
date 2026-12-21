package com.samgoba.montaj;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ImageActivity extends Activity {

    private static final int REQ_VIDEO = 31;
    private static final int REQ_IMAGE = 32;

    private static final String[] POS_LABELS = {"يمين فوق", "شمال فوق", "يمين تحت", "شمال تحت", "النص"};
    private static final String[] POS_VALUES = {"W-w-20:20", "20:20", "W-w-20:H-h-20", "20:H-h-20", "(W-w)/2:(H-h)/2"};

    private Uri videoUri, imageUri;
    private TextView txtVideo, txtImage, txtStatus;
    private Button btnExport;
    private Spinner spinPos;
    private ProgressBar progressBar;
    private boolean exporting = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_image);

        Button btnPickVideo = findViewById(R.id.btnPickVideo);
        Button btnPickImage = findViewById(R.id.btnPickImage);
        txtVideo = findViewById(R.id.txtVideo);
        txtImage = findViewById(R.id.txtImage);
        txtStatus = findViewById(R.id.txtStatus);
        btnExport = findViewById(R.id.btnExport);
        spinPos = findViewById(R.id.spinPos);
        progressBar = findViewById(R.id.progressBar);

        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, POS_LABELS);
        spinPos.setAdapter(ad);

        btnPickVideo.setOnClickListener(v -> pick("video/*", REQ_VIDEO));
        btnPickImage.setOnClickListener(v -> pick("image/*", REQ_IMAGE));
        btnExport.setOnClickListener(v -> startExport());
    }

    private void pick(String type, int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(type);
        startActivityForResult(i, req);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == REQ_VIDEO) {
            videoUri = data.getData();
            txtVideo.setText("📹 " + Util.displayName(this, videoUri));
        } else if (requestCode == REQ_IMAGE) {
            imageUri = data.getData();
            txtImage.setText("🖼️ " + Util.displayName(this, imageUri));
        }
    }

    private void startExport() {
        if (exporting) return;
        if (videoUri == null || imageUri == null) {
            Toast.makeText(this, "اختار الفيديو والصورة الأول", Toast.LENGTH_LONG).show();
            return;
        }
        if (!Util.ensureWritePermission(this)) {
            Toast.makeText(this, "محتاجين إذن التخزين عشان نحفظ. دوس تم تاني بعد ما توافق.", Toast.LENGTH_LONG).show();
            return;
        }
        exporting = true;
        btnExport.setEnabled(false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        txtStatus.setText("بنجهز الملفات...");

        new Thread(() -> {
            File v = Util.copyToCache(this, videoUri, "iv", ".mp4");
            File img = Util.copyToCache(this, imageUri, "img", ".png");
            handler.post(() -> {
                if (v == null || img == null) {
                    fail("مش قادر أقرا الملفات");
                    return;
                }
                runFfmpeg(v, img);
            });
        }).start();
    }

    private void runFfmpeg(File v, File img) {
        long durMs = Util.durationMs(v.getAbsolutePath());
        String pos = POS_VALUES[spinPos.getSelectedItemPosition()];

        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File out = new File(getCacheDir(), "montaj_image_" + stamp + ".mp4");

        String cmd = "-y -i \"" + v.getAbsolutePath() + "\" -loop 1 -i \"" + img.getAbsolutePath() + "\""
                + " -filter_complex \"[0:v][1:v]overlay=" + pos + ":shortest=1\""
                + " -c:v mpeg4 -q:v 3 -pix_fmt yuv420p -c:a copy -movflags +faststart"
                + " \"" + out.getAbsolutePath() + "\"";

        txtStatus.setText("بيركّب الصورة على الفيديو...");
        Ffm.run(cmd, durMs, new Ffm.Callback() {
            @Override public void onProgress(int pct) {
                progressBar.setVisibility(View.VISIBLE);
                progressBar.setProgress(pct);
            }
            @Override public void onDone(boolean ok, String logTail) {
                if (!ok) {
                    out.delete();
                    fail("مشكلة في التصدير");
                    return;
                }
                boolean saved = Util.saveToStore(ImageActivity.this, out, "video/mp4", out.getName(), false);
                out.delete();
                finishExport(saved, saved ? "" : "اتصدّر بس مش قادر أحفظه في المعرض");
            }
        });
    }

    private void finishExport(boolean ok, String msg) {
        exporting = false;
        btnExport.setEnabled(true);
        progressBar.setVisibility(View.GONE);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        txtStatus.setText(ok ? "✅ خلص! الفيديو اتحفظ في Movies/مونتاج" : "❌ " + msg);
        Util.clearCache(this);
    }

    private void fail(String msg) {
        finishExport(false, msg);
    }
}
