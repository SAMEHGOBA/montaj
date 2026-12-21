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

public class ConvertActivity extends Activity {

    private static final int REQ_VIDEO = 41;

    private static final String[] FORMAT_LABELS = {"MP4", "MKV", "AVI", "WEBM", "MP3 (صوت بس)"};
    private static final String[] FORMAT_EXTS = {".mp4", ".mkv", ".avi", ".webm", ".mp3"};

    private Uri videoUri;
    private TextView txtVideo, txtStatus;
    private Button btnExport;
    private Spinner spinFormat;
    private ProgressBar progressBar;
    private boolean exporting = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_convert);

        Button btnPickVideo = findViewById(R.id.btnPickVideo);
        txtVideo = findViewById(R.id.txtVideo);
        txtStatus = findViewById(R.id.txtStatus);
        btnExport = findViewById(R.id.btnExport);
        spinFormat = findViewById(R.id.spinFormat);
        progressBar = findViewById(R.id.progressBar);

        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, FORMAT_LABELS);
        spinFormat.setAdapter(ad);

        btnPickVideo.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("video/*");
            startActivityForResult(i, REQ_VIDEO);
        });
        btnExport.setOnClickListener(v -> startExport());
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VIDEO && resultCode == RESULT_OK && data != null) {
            videoUri = data.getData();
            txtVideo.setText("📹 " + Util.displayName(this, videoUri));
        }
    }

    private void startExport() {
        if (exporting) return;
        if (videoUri == null) {
            Toast.makeText(this, "اختار فيديو الأول", Toast.LENGTH_LONG).show();
            return;
        }
        if (!Util.ensureWritePermission(this)) {
            Toast.makeText(this, "محتاجين إذن التخزين عشان نحفظ. دوس تم تاني بعد ما توافق.", Toast.LENGTH_LONG).show();
            return;
        }
        exporting = true;
        btnExport.setEnabled(false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        txtStatus.setText("بنجهز الفيديو...");

        new Thread(() -> {
            File in = Util.copyToCache(this, videoUri, "cv", ".mp4");
            handler.post(() -> {
                if (in == null) {
                    fail("مش قادر أقرا الفيديو");
                    return;
                }
                runFfmpeg(in);
            });
        }).start();
    }

    private void runFfmpeg(File in) {
        long durMs = Util.durationMs(in.getAbsolutePath());
        int idx = spinFormat.getSelectedItemPosition();
        String ext = FORMAT_EXTS[idx];
        boolean toMp3 = idx == 4;

        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File out = new File(getCacheDir(), "montaj_conv_" + stamp + ext);

        String cmd;
        switch (idx) {
            case 1: // MKV
                cmd = "-y -i \"" + in.getAbsolutePath() + "\" -c:v mpeg4 -q:v 3 -pix_fmt yuv420p -c:a aac -b:a 192k \"" + out.getAbsolutePath() + "\"";
                break;
            case 2: // AVI
                cmd = "-y -i \"" + in.getAbsolutePath() + "\" -c:v mpeg4 -q:v 3 -pix_fmt yuv420p -c:a libmp3lame -q:a 3 \"" + out.getAbsolutePath() + "\"";
                break;
            case 3: // WEBM
                cmd = "-y -i \"" + in.getAbsolutePath() + "\" -c:v libvpx -b:v 1M -pix_fmt yuv420p -c:a libvorbis \"" + out.getAbsolutePath() + "\"";
                break;
            case 4: // MP3
                cmd = "-y -i \"" + in.getAbsolutePath() + "\" -vn -c:a libmp3lame -q:a 3 \"" + out.getAbsolutePath() + "\"";
                break;
            default: // MP4
                cmd = "-y -i \"" + in.getAbsolutePath() + "\" -c:v mpeg4 -q:v 3 -pix_fmt yuv420p -c:a aac -b:a 192k -movflags +faststart \"" + out.getAbsolutePath() + "\"";
                break;
        }

        txtStatus.setText(toMp3 ? "بيطلّع الصوت MP3..." : "بيحوّل الصيغة...");
        Ffm.run(cmd, durMs, new Ffm.Callback() {
            @Override public void onProgress(int pct) {
                progressBar.setVisibility(View.VISIBLE);
                progressBar.setProgress(pct);
            }
            @Override public void onDone(boolean ok, String logTail) {
                if (!ok) {
                    out.delete();
                    fail("مشكلة في التحويل");
                    return;
                }
                boolean saved = Util.saveToStore(ConvertActivity.this, out,
                        toMp3 ? "audio/mpeg" : "video/" + ext.substring(1), out.getName(), toMp3);
                out.delete();
                finishExport(saved, saved ? "" : "اتحوّل بس مش قادر أحفظه", toMp3);
            }
        });
    }

    private void finishExport(boolean ok, String msg, boolean isAudio) {
        exporting = false;
        btnExport.setEnabled(true);
        progressBar.setVisibility(View.GONE);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        String place = isAudio ? "Music/مونتاج" : "Movies/مونتاج";
        txtStatus.setText(ok ? "✅ خلص! الملف اتحفظ في " + place : "❌ " + msg);
        Util.clearCache(this);
    }

    private void fail(String msg) {
        finishExport(false, msg, false);
    }
}
