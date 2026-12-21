package com.samgoba.montaj;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Records a voice-over and lays it over a video. */
public class VoiceActivity extends Activity {

    private static final int REQ_PICK = 31;
    private static final int REQ_MIC = 32;

    private MediaRecorder rec;
    private File voiceFile;
    private boolean recording = false;
    private long startedAt = 0;
    private TextView timer, status;
    private Button btnRec, btnUse, btnSave;
    private final Handler h = new Handler(Looper.getMainLooper());

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!recording) return;
            long ms = System.currentTimeMillis() - startedAt;
            timer.setText(Util.fmt(ms));
            h.postDelayed(this, 250);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopRec(false);
        h.removeCallbacks(tick);
    }

    private void build() {
        Sx.Page p = new Sx.Page(this, Sx.t(this, "تعليق صوتي", "Voice-over"), true, true);
        LinearLayout body = p.body;
        Sx.add(body, Sx.note(this, Sx.t(this,
                "سجّل صوتك وبعدين حطه على فيديو. الصوت الأصلي للفيديو بيفضل موجود وبيتخلط مع تعليقك.",
                "Record your voice, then lay it over a video. The video's own sound stays and is mixed with your voice.")));

        timer = Sx.text(this, "00:00", 34, true);
        timer.setGravity(android.view.Gravity.CENTER);
        Sx.add(body, timer);

        btnRec = Sx.button(this, Sx.t(this, "⏺️ ابدأ التسجيل", "⏺️ Start recording"), true, v -> toggleRec());
        Sx.add(body, btnRec);

        status = Sx.note(this, "");
        Sx.add(body, status);

        btnUse = Sx.button(this, Sx.t(this, "🎬 حط التعليق على فيديو", "🎬 Put the voice-over on a video"), false, v -> pickVideo());
        btnUse.setEnabled(false);
        Sx.add(body, btnUse);

        btnSave = Sx.button(this, Sx.t(this, "💾 احفظ التعليق لوحده", "💾 Save the recording on its own"), false, v -> saveAlone());
        btnSave.setEnabled(false);
        Sx.add(body, btnSave);
    }

    private void toggleRec() {
        if (!recording) startRec(); else stopRec(true);
    }

    private void startRec() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        try {
            File dir = new File(getCacheDir(), "voice");
            if (!dir.exists()) dir.mkdirs();
            voiceFile = new File(dir, "vo_" + System.currentTimeMillis() + ".m4a");
            rec = new MediaRecorder();
            rec.setAudioSource(MediaRecorder.AudioSource.MIC);
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            rec.setAudioChannels(1);
            rec.setAudioSamplingRate(44100);
            rec.setAudioEncodingBitRate(128000);
            rec.setOutputFile(voiceFile.getAbsolutePath());
            rec.prepare();
            rec.start();
            recording = true;
            startedAt = System.currentTimeMillis();
            btnRec.setText(Sx.t(this, "⏹️ وقّف التسجيل", "⏹️ Stop recording"));
            status.setText(Sx.t(this, "بنسجل ...", "Recording ..."));
            h.post(tick);
        } catch (Exception e) {
            recording = false;
            status.setText(Sx.t(this, "❌ مش قادر أبدأ التسجيل", "❌ Could not start recording"));
        }
    }

    private void stopRec(boolean enableButtons) {
        if (!recording) return;
        recording = false;
        h.removeCallbacks(tick);
        try {
            rec.stop();
        } catch (Exception ignored) {
        }
        try {
            rec.release();
        } catch (Exception ignored) {}
        rec = null;
        btnRec.setText(Sx.t(this, "⏺️ ابدأ من جديد", "⏺️ Record again"));
        if (voiceFile != null && voiceFile.exists() && voiceFile.length() > 1000) {
            status.setText(Sx.t(this, "✅ التسجيل جاهز: " + Sx.mb(voiceFile.length()), "✅ Recording ready: " + Sx.mb(voiceFile.length())));
            if (enableButtons) {
                btnUse.setEnabled(true);
                btnSave.setEnabled(true);
            }
        } else {
            status.setText(Sx.t(this, "❌ التسجيل فاضي", "❌ The recording is empty"));
        }
    }

    private void pickVideo() {
        if (voiceFile == null || !voiceFile.exists()) return;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("video/*");
        startActivityForResult(i, REQ_PICK);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PICK && res == RESULT_OK && data != null && data.getData() != null) {
            askPlacement(data.getData());
        }
    }

    private void askPlacement(final Uri uri) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Sx.dp(this, 14);
        box.setPadding(pad, pad, pad, pad);
        box.addView(Sx.text(this, Sx.t(this, "يبدأ التعليق بعد كام ثانية؟", "Start the voice-over after how many seconds?"), 14, false));
        final EditText edDelay = new EditText(this);
        edDelay.setText("0");
        edDelay.setTextColor(Sx.fg(this));
        box.addView(edDelay);
        final int[] vol = {100};
        TextView lab = Sx.text(this, Sx.t(this, "مستوى التعليق: 100", "Voice-over level: 100"), 14, false);
        box.addView(lab);
        android.widget.SeekBar sb = new android.widget.SeekBar(this);
        sb.setMax(200);
        sb.setProgress(100);
        final TextView labF = lab;
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int p, boolean f) {
                vol[0] = p;
                labF.setText(Sx.t(VoiceActivity.this, "مستوى التعليق: " + p, "Voice-over level: " + p));
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) {}
        });
        box.addView(sb);

        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "حط التعليق على الفيديو", "Lay the voice-over on the video"))
                .setView(box)
                .setPositiveButton(Sx.t(this, "ابدأ", "Go"), (d, w) -> {
                    int delay = 0;
                    try { delay = (int) (Double.parseDouble(edDelay.getText().toString()) * 1000); } catch (Exception ignored) {}
                    mux(uri, delay, vol[0]);
                })
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    private void mux(final Uri uri, final int delay, final int vol) {
        status.setText(Sx.t(this, "بنجهز الفيديو ...", "Preparing the video ..."));
        btnUse.setEnabled(false);
        new Thread(() -> {
            final File in = Util.copyToCache(this, uri, "vo_in", ".mp4");
            runOnUiThread(() -> {
                if (in == null) {
                    status.setText(Sx.t(this, "❌ مش قادر أقرا الفيديو", "❌ Could not read the video"));
                    btnUse.setEnabled(true);
                    return;
                }
                StudioExport.muxVoice(this, in, voiceFile, delay, vol, new StudioExport.Cb() {
                    @Override public void status(String s) { VoiceActivity.this.status.setText(s); }

                    @Override public void progress(int pct) {}

                    @Override public void done(boolean ok, String msg, File out, boolean image) {
                        if (!ok || out == null) {
                            status.setText("❌ " + msg);
                            btnUse.setEnabled(true);
                            return;
                        }
                        String name = "voiceover_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".mp4";
                        boolean saved = Sx.saveToGallery(VoiceActivity.this, out, name, "video/mp4", true, "Montaj");
                        out.delete();
                        status.setText(saved
                                ? Sx.t(VoiceActivity.this, "✅ اتحفظ في Movies/Montaj باسم " + name, "✅ Saved to Movies/Montaj as " + name)
                                : Sx.t(VoiceActivity.this, "❌ مش قادر أحفظه في المعرض", "❌ Could not save it to the gallery"));
                        btnUse.setEnabled(true);
                    }
                });
            });
        }).start();
    }

    private void saveAlone() {
        if (voiceFile == null || !voiceFile.exists()) return;
        String name = "voiceover_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".m4a";
        boolean saved = Util.saveToStore(this, voiceFile, "audio/mp4", name, true);
        Toast.makeText(this, saved ? Sx.t(this, "اتحفظ في Music/مونتاج", "Saved to Music/Montaj")
                : Sx.t(this, "مش قادر أحفظه", "Could not save it"), Toast.LENGTH_LONG).show();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == REQ_MIC && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) startRec();
    }
}
