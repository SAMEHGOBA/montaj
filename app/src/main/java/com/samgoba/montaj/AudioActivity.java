package com.samgoba.montaj;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class AudioActivity extends Activity {

    private static final int REQ_VIDEO = 21;
    private static final int REQ_AUDIO = 22;

    private Uri videoUri, audioUri;
    private TextView txtVideo, txtAudio, txtStatus;
    private Button btnExport;
    private RadioButton radioMix;
    private CheckBox chkShortest;
    private ProgressBar progressBar;
    private boolean exporting = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audio);

        Button btnPickVideo = findViewById(R.id.btnPickVideo);
        Button btnPickAudio = findViewById(R.id.btnPickAudio);
        txtVideo = findViewById(R.id.txtVideo);
        txtAudio = findViewById(R.id.txtAudio);
        txtStatus = findViewById(R.id.txtStatus);
        btnExport = findViewById(R.id.btnExport);
        radioMix = findViewById(R.id.radioMix);
        chkShortest = findViewById(R.id.chkShortest);
        progressBar = findViewById(R.id.progressBar);

        btnPickVideo.setOnClickListener(v -> pick("video/*", REQ_VIDEO));
        btnPickAudio.setOnClickListener(v -> pick("audio/*", REQ_AUDIO));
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
        } else if (requestCode == REQ_AUDIO) {
            audioUri = data.getData();
            txtAudio.setText("🎵 " + Util.displayName(this, audioUri));
        }
    }

    private void startExport() {
        if (exporting) return;
        if (videoUri == null || audioUri == null) {
            Toast.makeText(this, "اختار الفيديو والصوت الأول", Toast.LENGTH_LONG).show();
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
            File v = Util.copyToCache(this, videoUri, "av", ".mp4");
            File a = Util.copyToCache(this, audioUri, "au", ".mp3");
            handler.post(() -> {
                if (v == null || a == null) {
                    fail("مش قادر أقرا الملفات");
                    return;
                }
                runFfmpeg(v, a);
            });
        }).start();
    }

    private void runFfmpeg(File v, File a) {
        long durMs = Util.durationMs(v.getAbsolutePath());
        boolean mix = radioMix.isChecked();
        boolean shortest = chkShortest.isChecked();
        boolean videoHasAudio = Util.hasAudio(v.getAbsolutePath());
        if (mix && !videoHasAudio) {
            mix = false;
            txtStatus.setText("الفيديو مفيهوش صوت أصلي، فهنحط الصوت الجديد بداله...");
        }

        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File out = new File(getCacheDir(), "montaj_audio_" + stamp + ".mp4");

        String cmd;
        if (mix) {
            cmd = "-y -i \"" + v.getAbsolutePath() + "\" -i \"" + a.getAbsolutePath() + "\""
                    + " -filter_complex \"[0:a:0][1:a:0]amix=inputs=2:duration=first:dropout_transition=3[a]\""
                    + " -map 0:v:0 -map \"[a]\" -c:v copy -c:a aac -b:a 192k -movflags +faststart"
                    + " \"" + out.getAbsolutePath() + "\"";
        } else {
            cmd = "-y -i \"" + v.getAbsolutePath() + "\" -i \"" + a.getAbsolutePath() + "\""
                    + " -map 0:v:0 -map 1:a:0 -c:v copy -c:a aac -b:a 192k -movflags +faststart"
                    + (shortest ? " -shortest" : "")
                    + " \"" + out.getAbsolutePath() + "\"";
        }

        txtStatus.setText("بيشتغل على الصوت...");
        Ffm.run(cmd, durMs, new Ffm.Callback() {
            @Override public void onProgress(int pct) {
                progressBar.setVisibility(View.VISIBLE);
                progressBar.setProgress(pct);
            }
            @Override public void onDone(boolean ok, String logTail) {
                if (!ok) {
                    out.delete();
                    fail("مشكلة في التصدير: " + shortTail(logTail));
                    return;
                }
                boolean saved = Util.saveToStore(AudioActivity.this, out, "video/mp4", out.getName(), false);
                out.delete();
                finishExport(saved, saved ? "" : "اتصدّر بس مش قادر أحفظه في المعرض");
            }
        });
    }

    private String shortTail(String t) {
        if (t == null) return "";
        t = t.trim();
        int nl = t.lastIndexOf('\n', Math.max(0, t.length() - 200));
        return nl > 0 ? t.substring(nl + 1) : t;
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
