package com.samgoba.montaj;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class CutActivity extends Activity {

    private static final int REQ_PICK = 11;

    private static final String[] POS_LABELS = {"يمين فوق", "شمال فوق", "يمين تحت", "شمال تحت", "النص"};
    private static final String[] POS_VALUES = {"W-w-20:20", "20:20", "W-w-20:H-h-20", "20:H-h-20", "(W-w)/2:(H-h)/2"};
    private static final float[] SPEEDS = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};
    private static final String[] SPEED_LABELS = {"0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x"};
    private static final int[] ROTATES = {0, 90, 180, 270};
    private static final String[] ROTATE_LABELS = {"بدون", "90°", "180°", "270°"};
    private static final String[] ASPECT_LABELS = {"الأصلي", "1:1 مربع", "9:16 ريلز", "16:9 عريض"};

    private PlayerView playerView;
    private ExoPlayer player;
    private TimelineView timeline;
    private TextView txtPos, txtMarks, txtStatus;
    private Button btnPlay, btnMarkStart, btnMarkEnd, btnAddSegment, btnExport, btnPick, btnSplit, btnUndo, btnRedo;
    private LinearLayout segmentsList;
    private ProgressBar progressBar;
    private Spinner spinAspect;

    private Uri videoUri;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long markStart = -1, markEnd = -1;
    private final List<Segment> segments = new ArrayList<>();
    private int selected = -1;
    private final List<List<Segment>> undoStack = new ArrayList<>();
    private final List<List<Segment>> redoStack = new ArrayList<>();
    private boolean exporting = false;
    private int vidW = 0, vidH = 0, vidRotation = 0;
    private long vidDurMs = 0;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (player != null && player.isPlaying()) {
                timeline.setPlayhead(player.getCurrentPosition());
                updatePos();
            }
            handler.postDelayed(this, 100);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cut);

        playerView = findViewById(R.id.playerView);
        playerView.setUseController(false);
        timeline = findViewById(R.id.timeline);
        txtPos = findViewById(R.id.txtPos);
        txtMarks = findViewById(R.id.txtMarks);
        txtStatus = findViewById(R.id.txtStatus);
        btnPlay = findViewById(R.id.btnPlay);
        btnMarkStart = findViewById(R.id.btnMarkStart);
        btnMarkEnd = findViewById(R.id.btnMarkEnd);
        btnAddSegment = findViewById(R.id.btnAddSegment);
        btnExport = findViewById(R.id.btnExport);
        btnPick = findViewById(R.id.btnPick);
        btnSplit = findViewById(R.id.btnSplit);
        btnUndo = findViewById(R.id.btnUndo);
        btnRedo = findViewById(R.id.btnRedo);
        segmentsList = findViewById(R.id.segmentsList);
        progressBar = findViewById(R.id.progressBar);
        spinAspect = findViewById(R.id.spinAspect);

        spinAspect.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, ASPECT_LABELS));

        btnPick.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("video/*");
            startActivityForResult(i, REQ_PICK);
        });

        timeline.setListener(new TimelineView.Listener() {
            @Override public void onSeek(long ms) {
                if (player != null) player.seekTo(ms);
                updatePos();
            }
            @Override public void onSegmentEdited() {
                rebuildList();
                updateMarks();
            }
        });

        btnPlay.setOnClickListener(v -> {
            if (player == null) return;
            if (player.isPlaying()) {
                player.pause();
                btnPlay.setText("▶️");
            } else {
                player.play();
                btnPlay.setText("⏸️");
            }
        });

        btnMarkStart.setOnClickListener(v -> {
            if (player == null) return;
            markStart = player.getCurrentPosition();
            updateMarks();
        });
        btnMarkEnd.setOnClickListener(v -> {
            if (player == null) return;
            markEnd = player.getCurrentPosition();
            updateMarks();
        });

        btnAddSegment.setOnClickListener(v -> {
            if (markStart < 0 || markEnd < 0 || markEnd <= markStart) {
                Toast.makeText(this, "علّم البداية والنهاية الأول (النهاية لازم تكون بعد البداية)", Toast.LENGTH_LONG).show();
                return;
            }
            pushUndo();
            segments.add(new Segment(markStart, markEnd));
            selected = segments.size() - 1;
            markStart = -1;
            markEnd = -1;
            updateMarks();
            refreshAll();
        });

        btnSplit.setOnClickListener(v -> {
            long ph = timeline.getPlayhead();
            for (int i = 0; i < segments.size(); i++) {
                Segment s = segments.get(i);
                if (ph > s.startMs + 100 && ph < s.endMs - 100) {
                    pushUndo();
                    Segment b = new Segment(s);
                    s.endMs = ph;
                    b.startMs = ph;
                    segments.add(i + 1, b);
                    selected = i + 1;
                    refreshAll();
                    return;
                }
            }
            Toast.makeText(this, "حط المؤشر جوه مقطع من القايمة الأول", Toast.LENGTH_LONG).show();
        });

        btnUndo.setOnClickListener(v -> {
            if (undoStack.isEmpty()) return;
            redoStack.add(copySegments());
            restore(undoStack.remove(undoStack.size() - 1));
        });
        btnRedo.setOnClickListener(v -> {
            if (redoStack.isEmpty()) return;
            undoStack.add(copySegments());
            restore(redoStack.remove(redoStack.size() - 1));
        });

        btnExport.setOnClickListener(v -> startExport());
    }

    private List<Segment> copySegments() {
        List<Segment> c = new ArrayList<>();
        for (Segment s : segments) c.add(new Segment(s));
        return c;
    }

    private void restore(List<Segment> state) {
        segments.clear();
        segments.addAll(state);
        if (selected >= segments.size()) selected = segments.size() - 1;
        refreshAll();
    }

    private void pushUndo() {
        undoStack.add(copySegments());
        redoStack.clear();
    }

    private void refreshAll() {
        rebuildList();
        timeline.setSegments(segments, selected);
    }

    private void updatePos() {
        if (player != null) txtPos.setText(Util.fmt(player.getCurrentPosition()) + " / " + Util.fmt(vidDurMs));
    }

    private void updateMarks() {
        String s = markStart < 0 ? "--:--" : Util.fmt(markStart);
        String e = markEnd < 0 ? "--:--" : Util.fmt(markEnd);
        txtMarks.setText("البداية: " + s + "   |   النهاية: " + e);
    }

    private void rebuildList() {
        segmentsList.removeAllViews();
        for (int i = 0; i < segments.size(); i++) {
            final int idx = i;
            Segment seg = segments.get(i);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            if (i == selected) row.setBackgroundColor(Color.rgb(20, 60, 35));

            TextView t = new TextView(this);
            t.setText("مقطع " + (i + 1) + ": " + Util.fmt(seg.startMs) + " - " + Util.fmt(seg.endMs)
                    + (seg.speed != 1f ? "  ×" + seg.speed : "")
                    + (seg.rotate != 0 ? "  🔄" : "")
                    + (!seg.text.trim().isEmpty() ? "  📝" : ""));
            t.setTextSize(14f);
            t.setOnClickListener(v -> {
                selected = idx;
                refreshAll();
                if (player != null) player.seekTo(segments.get(idx).startMs);
            });
            row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            Button gear = new Button(this);
            gear.setText("⚙️");
            gear.setOnClickListener(v -> showSegmentSettings(idx));
            row.addView(gear);

            Button dup = new Button(this);
            dup.setText("نسخ");
            dup.setOnClickListener(v -> {
                pushUndo();
                segments.add(idx + 1, new Segment(segments.get(idx)));
                selected = idx + 1;
                refreshAll();
            });
            row.addView(dup);

            Button del = new Button(this);
            del.setText("مسح");
            del.setOnClickListener(v -> {
                pushUndo();
                segments.remove(idx);
                if (selected >= segments.size()) selected = segments.size() - 1;
                refreshAll();
            });
            row.addView(del);

            segmentsList.addView(row);
        }
    }

    private void showSegmentSettings(int idx) {
        Segment seg = segments.get(idx);
        pushUndo();

        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        sv.addView(box);

        // speed
        box.addView(label("السرعة:"));
        Spinner spinSpeed = new Spinner(this);
        spinSpeed.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, SPEED_LABELS));
        spinSpeed.setSelection(speedIndex(seg.speed));
        box.addView(spinSpeed);

        // volume
        box.addView(label("الصوت: 100%"));
        SeekBar vol = seek(200, (int) (seg.volume * 100));
        box.addView(vol);
        TextView volLabel = (TextView) box.getChildAt(box.getChildCount() - 2);
        vol.setOnSeekBarChangeListener(labelUpdater(volLabel, "الصوت: ", "%", 1));

        // brightness
        box.addView(label("السطوع: 0"));
        SeekBar bright = seek(200, (int) (seg.brightness * 100) + 100);
        box.addView(bright);
        TextView brightLabel = (TextView) box.getChildAt(box.getChildCount() - 2);
        bright.setOnSeekBarChangeListener(labelUpdater(brightLabel, "السطوع: ", "", -100));

        // contrast
        box.addView(label("التباين: 100%"));
        SeekBar cont = seek(200, (int) (seg.contrast * 100));
        box.addView(cont);
        TextView contLabel = (TextView) box.getChildAt(box.getChildCount() - 2);
        cont.setOnSeekBarChangeListener(labelUpdater(contLabel, "التباين: ", "%", 1));

        // saturation
        box.addView(label("التشبع: 100%"));
        SeekBar sat = seek(200, (int) (seg.saturation * 100));
        box.addView(sat);
        TextView satLabel = (TextView) box.getChildAt(box.getChildCount() - 2);
        sat.setOnSeekBarChangeListener(labelUpdater(satLabel, "التشبع: ", "%", 1));

        // rotate
        box.addView(label("تدوير:"));
        Spinner spinRot = new Spinner(this);
        spinRot.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, ROTATE_LABELS));
        spinRot.setSelection(rotateIndex(seg.rotate));
        box.addView(spinRot);

        // fade
        CheckBox chkFade = new CheckBox(this);
        chkFade.setText("فيد إن / أوت (بداية ونهاية ناعمة)");
        chkFade.setChecked(seg.fade);
        box.addView(chkFade);

        // text overlay
        box.addView(label("نص على الفيديو (سيبه فاضي لو مش عايز):"));
        EditText edText = new EditText(this);
        edText.setText(seg.text);
        box.addView(edText);
        box.addView(label("مكان النص:"));
        Spinner spinTextPos = new Spinner(this);
        spinTextPos.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, POS_LABELS));
        spinTextPos.setSelection(seg.textPos);
        box.addView(spinTextPos);

        new AlertDialog.Builder(this)
                .setTitle("إعدادات مقطع " + (idx + 1))
                .setView(sv)
                .setPositiveButton("حفظ", (d, w) -> {
                    seg.speed = SPEEDS[spinSpeed.getSelectedItemPosition()];
                    seg.volume = vol.getProgress() / 100f;
                    seg.brightness = (bright.getProgress() - 100) / 100f;
                    seg.contrast = cont.getProgress() / 100f;
                    seg.saturation = sat.getProgress() / 100f;
                    seg.rotate = ROTATES[spinRot.getSelectedItemPosition()];
                    seg.fade = chkFade.isChecked();
                    seg.text = edText.getText().toString();
                    seg.textPos = spinTextPos.getSelectedItemPosition();
                    refreshAll();
                })
                .setNegativeButton("إلغاء", (d, w) -> {
                    if (!undoStack.isEmpty()) restore(undoStack.remove(undoStack.size() - 1));
                })
                .show();
    }

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(14f);
        return t;
    }

    private SeekBar seek(int max, int prog) {
        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setProgress(prog);
        return sb;
    }

    private SeekBar.OnSeekBarChangeListener labelUpdater(TextView label, String prefix, String suffix, int off) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean f) {
                label.setText(prefix + (p - (off < 0 ? 100 : 0)) + suffix);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        };
    }

    private int speedIndex(float sp) {
        for (int i = 0; i < SPEEDS.length; i++) if (Math.abs(SPEEDS[i] - sp) < 0.01f) return i;
        return 2;
    }

    private int rotateIndex(int r) {
        for (int i = 0; i < ROTATES.length; i++) if (ROTATES[i] == r) return i;
        return 0;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK && resultCode == RESULT_OK && data != null) {
            videoUri = data.getData();
            if (videoUri != null) loadVideo();
        }
    }

    private void loadVideo() {
        try {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(this, videoUri);
            vidW = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            vidH = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            String rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            vidRotation = rot == null ? 0 : Integer.parseInt(rot);
            String dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            vidDurMs = dur == null ? 0 : Long.parseLong(dur);
            r.release();
        } catch (Exception e) {
            Toast.makeText(this, "مش قادر أقرا الفيديو", Toast.LENGTH_LONG).show();
            return;
        }

        if (player != null) player.release();
        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.setMediaItem(MediaItem.fromUri(videoUri));
        player.prepare();
        player.setPlayWhenReady(true);
        btnPlay.setText("⏸️");

        timeline.setVideo(this, videoUri, vidDurMs);
        segments.clear();
        selected = -1;
        undoStack.clear();
        redoStack.clear();
        markStart = -1;
        markEnd = -1;
        updateMarks();
        refreshAll();
        btnPick.setText("📹 " + Util.displayName(this, videoUri));
        updatePos();
    }

    // ---------- export ----------

    private void startExport() {
        if (exporting) return;
        if (videoUri == null) {
            Toast.makeText(this, "اختار فيديو الأول", Toast.LENGTH_LONG).show();
            return;
        }
        if (segments.isEmpty()) {
            Toast.makeText(this, "ضيف مقطع واحد على الأقل للقايمة", Toast.LENGTH_LONG).show();
            return;
        }
        if (!Util.ensureWritePermission(this)) {
            Toast.makeText(this, "محتاجين إذن التخزين عشان نحفظ. دوس تم تاني بعد ما توافق.", Toast.LENGTH_LONG).show();
            return;
        }
        exporting = true;
        setUiEnabled(false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        txtStatus.setText("بنجهز الفيديو...");

        new Thread(() -> {
            File in = Util.copyToCache(this, videoUri, "cut", ".mp4");
            handler.post(() -> {
                if (in == null) {
                    fail("مش قادر أقرا الفيديو");
                    return;
                }
                boolean hasAudio = Util.hasAudio(in.getAbsolutePath());
                exportOne(in, hasAudio, 0);
            });
        }).start();
    }

    private int[] cropDims(int aspect, boolean rotSwap) {
        int w = vidW, h = vidH;
        if (vidRotation == 90 || vidRotation == 270) { int t = w; w = h; h = t; }
        if (rotSwap) { int t = w; w = h; h = t; }
        if (aspect == 1) { int s = Math.min(w, h); return new int[]{s & ~1, s & ~1}; }
        if (aspect == 2) { // 9:16
            int cw, ch;
            if (w * 16 > h * 9) { ch = h; cw = h * 9 / 16; } else { cw = w; ch = w * 16 / 9; }
            return new int[]{cw & ~1, ch & ~1};
        }
        if (aspect == 3) { // 16:9
            int cw, ch;
            if (w * 9 > h * 16) { ch = h; cw = h * 16 / 9; } else { cw = w; ch = w * 9 / 16; }
            return new int[]{cw & ~1, ch & ~1};
        }
        return null;
    }

    private String buildCommand(File in, Segment seg, File out, File textPng, boolean hasAudio) {
        double startSec = seg.startMs / 1000.0;
        double effDur = seg.effectiveDurationMs() / 1000.0;
        int aspect = spinAspect.getSelectedItemPosition();
        boolean rotSwap = seg.rotate == 90 || seg.rotate == 270;
        int[] crop = cropDims(aspect, rotSwap);
        boolean needText = !seg.text.trim().isEmpty() && textPng != null;

        if (!seg.hasFilters() && crop == null) {
            return "-y -ss " + f(startSec) + " -i \"" + in.getAbsolutePath() + "\" -t " + f(effDur)
                    + " -c:v mpeg4 -q:v 3 -pix_fmt yuv420p" + (hasAudio ? " -c:a aac -b:a 192k" : "")
                    + " -movflags +faststart \"" + out.getAbsolutePath() + "\"";
        }

        StringBuilder vf = new StringBuilder();
        if (seg.rotate == 90) vf.append("transpose=1,");
        else if (seg.rotate == 270) vf.append("transpose=2,");
        else if (seg.rotate == 180) vf.append("transpose=1,transpose=1,");
        if (crop != null) vf.append("crop=").append(crop[0]).append(":").append(crop[1]).append(",");
        if (seg.brightness != 0f || seg.contrast != 1f || seg.saturation != 1f) {
            vf.append("eq=brightness=").append(f(seg.brightness))
                    .append(":contrast=").append(f(seg.contrast))
                    .append(":saturation=").append(f(seg.saturation)).append(",");
        }
        if (seg.speed != 1f) vf.append("setpts=PTS/").append(f(seg.speed)).append(",");
        if (seg.fade) {
            double outSt = Math.max(0, effDur - 0.5);
            vf.append("fade=t=in:st=0:d=0.5,fade=t=out:st=").append(f(outSt)).append(":d=0.5,");
        }
        String vChain = vf.length() == 0 ? "null" : vf.substring(0, vf.length() - 1);

        StringBuilder fc = new StringBuilder();
        fc.append("[0:v]").append(vChain).append(needText ? "[v0]" : "[v]");
        if (needText) {
            fc.append(";[v0][1:v]overlay=").append(POS_VALUES[seg.textPos]).append(":shortest=1[v]");
        }

        StringBuilder cmd = new StringBuilder();
        cmd.append("-y -ss ").append(f(startSec)).append(" -i \"").append(in.getAbsolutePath()).append("\"");
        if (needText) cmd.append(" -loop 1 -i \"").append(textPng.getAbsolutePath()).append("\"");

        if (hasAudio) {
            StringBuilder af = new StringBuilder();
            if (seg.speed != 1f) af.append("atempo=").append(f(seg.speed)).append(",");
            if (seg.volume != 1f) af.append("volume=").append(f(seg.volume)).append(",");
            if (seg.fade) {
                double outSt = Math.max(0, effDur - 0.5);
                af.append("afade=t=in:st=0:d=0.5,afade=t=out:st=").append(f(outSt)).append(":d=0.5,");
            }
            String aChain = af.length() == 0 ? "anull" : af.substring(0, af.length() - 1);
            fc.append(";[0:a]").append(aChain).append("[a]");
            cmd.append(" -filter_complex \"").append(fc).append("\" -map \"[v]\" -map \"[a]\"");
        } else {
            cmd.append(" -filter_complex \"").append(fc).append("\" -map \"[v]\"");
        }

        cmd.append(" -t ").append(f(effDur));
        cmd.append(" -c:v mpeg4 -q:v 3 -pix_fmt yuv420p");
        if (hasAudio) cmd.append(" -c:a aac -b:a 192k");
        cmd.append(" -movflags +faststart \"").append(out.getAbsolutePath()).append("\"");
        return cmd.toString();
    }

    private File makeTextPng(String text) {
        try {
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setTextSize(96);
            fill.setColor(Color.WHITE);
            fill.setTextAlign(Paint.Align.CENTER);
            Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            stroke.setTextSize(96);
            stroke.setColor(Color.BLACK);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(10);
            stroke.setTextAlign(Paint.Align.CENTER);
            int w = 1080;
            int h = 220;
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            float x = w / 2f, y = h / 2f + 34;
            c.drawText(text, x, y, stroke);
            c.drawText(text, x, y, fill);
            File f = new File(getCacheDir(), "txt_" + System.currentTimeMillis() + ".png");
            try (FileOutputStream os = new FileOutputStream(f)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
            }
            bmp.recycle();
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    private void exportOne(File in, boolean hasAudio, int idx) {
        if (idx >= segments.size()) {
            finishAll(true, "");
            return;
        }
        Segment seg = segments.get(idx);
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File out = new File(getCacheDir(), "montaj_cut" + (idx + 1) + "_" + stamp + ".mp4");
        File textPng = seg.text.trim().isEmpty() ? null : makeTextPng(seg.text.trim());
        String cmd = buildCommand(in, seg, out, textPng, hasAudio);

        txtStatus.setText("بيصدّر مقطع " + (idx + 1) + " من " + segments.size() + " ...");
        long durMs = seg.effectiveDurationMs();
        Ffm.run(cmd, durMs, new Ffm.Callback() {
            @Override public void onProgress(int pct) {
                progressBar.setVisibility(View.VISIBLE);
                progressBar.setProgress(pct);
            }
            @Override public void onDone(boolean ok, String logTail) {
                if (!ok) {
                    out.delete();
                    fail("مشكلة في تصدير مقطع " + (idx + 1));
                    return;
                }
                boolean saved = Util.saveToStore(CutActivity.this, out, "video/mp4", out.getName(), false);
                out.delete();
                if (!saved) {
                    fail("اتصدّر بس مش قادر أحفظه في المعرض");
                    return;
                }
                exportOne(in, hasAudio, idx + 1);
            }
        });
    }

    private void finishAll(boolean ok, String msg) {
        exporting = false;
        setUiEnabled(true);
        progressBar.setVisibility(View.GONE);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (ok) {
            txtStatus.setText("✅ خلص! " + segments.size() + " مقطع اتحفظوا في Movies/مونتاج");
        } else {
            txtStatus.setText("❌ " + msg);
        }
        Util.clearCache(this);
    }

    private void fail(String msg) {
        finishAll(false, msg);
    }

    private void setUiEnabled(boolean en) {
        btnExport.setEnabled(en);
        btnPick.setEnabled(en);
        btnAddSegment.setEnabled(en);
        btnMarkStart.setEnabled(en);
        btnMarkEnd.setEnabled(en);
        btnSplit.setEnabled(en);
    }

    private static String f(double v) {
        return String.format(Locale.US, "%.3f", v);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        if (player != null && player.isPlaying() && !exporting) {
            player.pause();
            btnPlay.setText("▶️");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (player != null) player.release();
        player = null;
        timeline.release();
    }
}
