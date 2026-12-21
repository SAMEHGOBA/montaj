package com.samgoba.montaj;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import org.json.JSONArray;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The montage studio: several clips on one timeline, each with its own look, plus one export. */
public class StudioActivity extends Activity {

    private static final int REQ_PICK = 21;

    private final List<Clip> clips = new ArrayList<>();
    private LinearLayout clipList;
    private TextView status, summary;
    private ProgressBar prog;
    private Spinner spRes, spFps, spQual;
    private PlayerView pv;
    private ExoPlayer player;
    private LinearLayout previewBox;
    private TextView previewMsg, previewNote, previewTime;
    private SeekBar previewSeek;
    private Button previewPlay, cancelBtn;
    private Sx.Page page;
    private String previewKey = "";
    private long projStamp = 0;
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tickRun = new Runnable() {
        @Override public void run() {
            updatePreviewPosition();
            ticker.postDelayed(this, 200);
        }
    };
    private int selected = -1;
    private boolean busy = false;
    private String stamp;
    private CheckBox capBurn;
    private TextView capLine;
    private int capSize = 22, capPos = 2, capColor = 0, capOutline = 2;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
        loadProject();
        rebuild();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (stamp != null && !Sx.stamp(this).equals(stamp)) {
            build();
            clips.clear();
            loadProject();
            rebuild();
            return;
        }
        // the caption editor writes the project file directly, so pick its edits up on return
        if (projFile().exists() && projFile().lastModified() != projStamp) {
            clips.clear();
            loadProject();
            rebuild();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveProject();
        if (player != null && player.isPlaying()) player.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ticker.removeCallbacks(tickRun);
        stopPlayer();
    }

    // ------------------------------------------------------------------ ui

    private void build() {
        stamp = Sx.stamp(this);
        Sx.Page p = new Sx.Page(this, Sx.t(this, "استوديو المونتاج", "Montage studio"), true, true);
        page = p;
        LinearLayout b = p.body;

        // Landscape gets a real two-column studio: player and export controls on one side,
        // the clip timeline on the other, so the timeline is not a stretched portrait list.
        final boolean land = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout colA = b, colB = b;
        if (land) {
            LinearLayout cols = new LinearLayout(this);
            cols.setOrientation(LinearLayout.HORIZONTAL);
            colA = new LinearLayout(this);
            colA.setOrientation(LinearLayout.VERTICAL);
            colB = new LinearLayout(this);
            colB.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(0, -2, 1.15f);
            la.setMarginEnd(Sx.dp(this, 14));
            LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(0, -2, 1f);
            cols.addView(colA, la);
            cols.addView(colB, lb);
            Sx.add(colA, cols);
        }

        summary = Sx.note(this, "");
        Sx.add(colA, summary);

        // per-clip player: real decoder, play/pause and a scrubber over the clip's own in/out range
        previewBox = new LinearLayout(this);
        previewBox.setOrientation(LinearLayout.VERTICAL);
        previewBox.setVisibility(View.GONE);

        pv = new PlayerView(this);
        pv.setUseController(false);
        pv.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        int pvH = Sx.dp(this, 240);
        if (land) {
            int screenH = getResources().getDisplayMetrics().heightPixels;
            pvH = Math.max(Sx.dp(this, 180), (int) (screenH * 0.52));
        }
        pv.setLayoutParams(new LinearLayout.LayoutParams(-1, pvH));
        previewBox.addView(pv);

        LinearLayout ctrl = new LinearLayout(this);
        ctrl.setOrientation(LinearLayout.HORIZONTAL);
        ctrl.setGravity(Gravity.CENTER_VERTICAL);

        previewPlay = new Button(this);
        previewPlay.setText("\u25B6\uFE0F");
        previewPlay.setTextSize(18);
        previewPlay.setAllCaps(false);
        previewPlay.setMinWidth(0);
        previewPlay.setMinimumWidth(0);
        previewPlay.setPadding(0, 0, 0, 0);
        previewPlay.setBackgroundColor(0x00000000);
        previewPlay.setTextColor(Sx.fg(this));
        ctrl.addView(previewPlay, new LinearLayout.LayoutParams(Sx.dp(this, 52), Sx.dp(this, 44)));

        previewTime = Sx.text(this, "0:00 / 0:00", 12, false);
        previewTime.setTextColor(Sx.sub(this));
        ctrl.addView(previewTime);

        previewSeek = new SeekBar(this);
        ctrl.addView(previewSeek, new LinearLayout.LayoutParams(0, Sx.dp(this, 44), 1f));
        previewBox.addView(ctrl);

        previewNote = Sx.text(this, "", 12, false);
        previewNote.setTextColor(Sx.sub(this));
        previewBox.addView(previewNote);

        previewMsg = Sx.text(this, "", 12, false);
        previewMsg.setTextColor(0xFFFF6B6B);
        previewBox.addView(previewMsg);

        Sx.add(colA, previewBox);

        Sx.add(colB, Sx.button(this, Sx.t(this, "➕ ضيف فيديو (تقدر تختار أكتر من واحد)", "➕ Add video (multiple allowed)"), true, v -> pickVideo()));

        colB.addView(Sx.header(this, Sx.t(this, "المقاطع بالترتيب", "Clips in order")));
        clipList = new LinearLayout(this);
        clipList.setOrientation(LinearLayout.VERTICAL);
        Sx.add(colB, clipList);

        colA.addView(Sx.header(this, Sx.t(this, "التصدير", "Export")));

        TextView l1 = Sx.text(this, Sx.t(this, "الدقة", "Resolution"), 14, false);
        colA.addView(l1);
        spRes = spinner(new String[]{"720p", "1080p", "1440p", "4K (2160p)"}, 1);
        Sx.add(colA, spRes);

        TextView l2 = Sx.text(this, Sx.t(this, "عدد الإطارات", "Frame rate"), 14, false);
        colA.addView(l2);
        spFps = spinner(new String[]{"24 fps", "30 fps", "60 fps"}, 1);
        Sx.add(colA, spFps);

        TextView l3 = Sx.text(this, Sx.t(this, "الجودة", "Quality"), 14, false);
        colA.addView(l3);
        spQual = spinner(Sx.ar(this) ? StudioExport.QUAL_AR : StudioExport.QUAL_EN, 1);
        Sx.add(colA, spQual);

        Sx.add(colA, Sx.button(this, Sx.t(this, "🎬 صدّر الفيديو", "🎬 Export video"), true, v -> doExport(StudioExport.MODE_VIDEO)));
        Sx.add(colA, Sx.button(this, Sx.t(this, "📝 ترجمة تلقائية عربي (تجريبية)", "📝 Auto captions in Arabic (experimental)"), false, v -> captionsFlow()));
        Sx.add(colA, Sx.button(this, Sx.t(this, "⚙️ شكل الترجمة", "⚙️ Caption style"), false, v -> captionStyle()));
        capLine = Sx.note(this, "");
        Sx.add(colA, capLine);
        Sx.add(colA, Sx.button(this, Sx.t(this, "📝 عدّل سطور الترجمة", "📝 Edit the caption lines"), false, v -> editCaptions()));
        capBurn = new CheckBox(this);
        capBurn.setText(Sx.t(this, "احرق الترجمة على الفيديو وقت التصدير", "Burn the captions into the video on export"));
        capBurn.setTextColor(Sx.fg(this));
        capBurn.setChecked(capBurnOn());
        capBurn.setVisibility(View.GONE);
        capBurn.setOnCheckedChangeListener((btn, on) -> setCapBurn(on));
        Sx.add(colA, capBurn);
        Sx.add(colA, Sx.button(this, Sx.t(this, "🪄 إزالة الخلفية من المقطع المحدد", "🪄 Remove the background from the selected clip"), false, v -> bgFlow()));
        Sx.add(colA, Sx.note(this, Sx.t(this, "إزالة الخلفية بتشتغل على الأشخاص بس. على أثاث أو منتجات أو حيوانات هتطلع نتيجتها وحشة، وحواف الشعر هتبقى مش ناعمة. وهي بطيئة: كل ثانية فيديو بتاخد وقت زيها أو أكتر.",
                "Background removal only works on people. On furniture, products or animals the result will be bad, and hair edges will be rough. It is slow: each second of video takes about as long or longer.")));

        Sx.add(colA, Sx.header(this, Sx.t(this, "أدوات سريعة", "Quick tools")));
        Sx.add(colA, Sx.button(this, Sx.t(this, "✂️ قص الصمت تلقائي", "✂️ Auto cut the silence"), false, v -> autoCutFlow()));
        Sx.add(colA, Sx.button(this, Sx.t(this, "⚡ السرعة (0.25x - 4x)", "⚡ Speed (0.25x - 4x)"), false, v -> speedQuick()));
        Sx.add(colA, Sx.button(this, Sx.t(this, "✨ تحسين تلقائي", "✨ Auto enhance"), false, v -> enhanceQuick()));
        Sx.add(colA, Sx.button(this, Sx.t(this, "🖼️ صورة الغلاف", "🖼️ Cover picture"), false, v -> coverFlow()));
        Sx.add(colA, Sx.button(this, Sx.t(this, "📷 أدوات الصور (قص ودوران وفلتر)", "📷 Photo tools (crop, rotate, filter)"), false,
                v -> startActivity(new android.content.Intent(this, PhotoActivity.class))));
        Sx.add(colA, Sx.note(this, Sx.t(this,
                "كل دول بيشتغلوا على المقطع المحدد، وعلى الموبايل، من غير أي تحميل. قص الصمت بيدوّر على أي حتة أهدى من -35 ديسيبل وطولها نص ثانية أو أكتر، ويسيب ربع ثانية حول كل قطع.",
                "All of these work on the selected clip, on the phone, with nothing to download. Auto cut looks for anything quieter than -35 dB lasting half a second or more, and keeps a little air around each cut.")));

        prog = Sx.progress(this);
        prog.setVisibility(View.GONE);
        Sx.add(colA, prog);

        cancelBtn = Sx.button(this, Sx.t(this, "\u23F9\uFE0F إيقاف التصدير", "\u23F9\uFE0F Stop the export"), false, v -> {
            cancelBtn.setEnabled(false);
            status.setText(Sx.t(this, "بنوقف التصدير ...", "Stopping the export ..."));
            StudioExport.cancel();
        });
        cancelBtn.setVisibility(View.GONE);
        Sx.add(colA, cancelBtn);

        status = Sx.note(this, "");
        Sx.add(colA, status);

        Sx.add(colB, Sx.button(this, Sx.t(this, "🖼️ لقطة ثابتة من الفيديو", "🖼️ Still picture from the video"), false, v -> askStill()));
        Sx.add(colB, Sx.button(this, Sx.t(this, "🎞️ تصدير GIF", "🎞️ Export GIF"), false, v -> askGif()));
        Sx.add(colB, Sx.button(this, Sx.t(this, "🗑️ مسح المشروع", "🗑️ Clear project"), false, v -> confirmClear()));

        Sx.add(colB, Sx.note(this, Sx.t(this, "الترجمة التلقائية وإزالة الخلفية شغالين بنموذج بينزل على الجهاز مرة واحدة. الاتنين مش متجربين على موبايل حقيقي، والنتيجة ممكن تطلع مش دقيقة.",
                "Automatic captions and background removal both run on a model downloaded to the phone once. Neither has been tried on a real phone, so results may be rough.")));
        Sx.add(colB, Sx.note(this, Sx.t(this,
                "ملاحظات بصراحة: كل مقطع بيتم تصديره لوحده وبعدين بيتجمع، فالوقت بيطول مع المقاطع الكتير. "
                        + "العكس شغال على أول 30 ثانية من المقطع بس. الزوم والحركة بيتعملوا بعد التصدير للدقة المختارة فممكن يقلّوا حدة لو الدقة أعلى من الأصل. "
                        + "4K و60 إطار بيرجعوا لمعالج الموبايل؛ لو الجهاز مش قادر التصدير ممكن يبطأ أو يفشل. "
                        + "مفيش معاينة للخط الزمني كله، بس لكل مقطع لوحده.",
                "Honest limits: every clip is rendered on its own and then joined, so many clips take a while. "
                        + "Reverse only covers the first 30 seconds of a clip. Motion is applied after scaling, so it can look softer than the source. "
                        + "4K and 60fps depend on the phone's chip; slow or failed exports are possible. "
                        + "There is no full-timeline preview, only per-clip playback.")));
    }

    private Spinner spinner(String[] items, int sel) {
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items));
        s.setSelection(sel);
        return s;
    }

    private void rebuild() {
        clipList.removeAllViews();
        long total = 0;
        for (Clip c : clips) total += c.effMs();
        summary.setText(clips.isEmpty()
                ? Sx.t(this, "المشروع فاضي. ضيف فيديو تبدأ.", "The project is empty. Add a video to start.")
                : Sx.t(this, clips.size() + " مقطع • الطول بعد التصدير حوالي " + Util.fmt(total),
                clips.size() + " clips • about " + Util.fmt(total) + " after export"));

        for (int i = 0; i < clips.size(); i++) {
            final int idx = i;
            Clip c = clips.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, Sx.dp(this, 6), 0, Sx.dp(this, 6));
            if (i == selected) row.setBackgroundColor(Sx.dark(this) ? 0xFF1E1E1E : 0xFFEFEFEF);

            StringBuilder info = new StringBuilder();
            info.append(i + 1).append(". ").append(c.name).append("\n");
            info.append(Util.fmt(c.startMs)).append(" - ").append(Util.fmt(c.endMs));
            if (c.speed != 1f) info.append("  ×").append(c.speed);
            if (c.reverse) info.append("  ⏪");
            if (c.freezeMs > 0) info.append("  ❄️");
            if (c.motion != 0) info.append("  🎥");
            if (c.filter != 0) info.append("  🎨");
            if (c.hasLook()) info.append("  🌈");
            if (c.hasOverlay()) info.append("  📝");
            if (c.shape != 0) info.append("  🔷");
            if (c.trans != 0 && i < clips.size() - 1) info.append("  ➡️").append(Filters.TRANS_AR[c.trans]);

            TextView t = Sx.text(this, info.toString(), 13, false);
            t.setPadding(0, 0, 0, Sx.dp(this, 4));
            t.setOnClickListener(v -> preview(idx));
            row.addView(t);

            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.addView(small("⚙️", v -> settings(idx)));
            bar.addView(small("✂️", v -> split(idx)));
            bar.addView(small("⧉", v -> {
                clips.add(idx + 1, cloneClip(clips.get(idx)));
                rebuild();
                saveProject();
            }));
            bar.addView(small("⬆️", v -> move(idx, -1)));
            bar.addView(small("⬇️", v -> move(idx, 1)));
            bar.addView(small("🗑️", v -> {
                clips.remove(idx);
                if (selected >= clips.size()) selected = clips.size() - 1;
                rebuild();
                saveProject();
            }));
            row.addView(bar);

            View line = new View(this);
            line.setBackgroundColor(Sx.line(this));
            row.addView(line, new LinearLayout.LayoutParams(-1, 1));
            clipList.addView(row);
        }
        refreshCaptionState();
        syncPreview(false);
    }

    private Button small(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(Sx.dp(this, 6), 0, Sx.dp(this, 6), 0);
        b.setBackgroundColor(0x00000000);
        b.setTextColor(Sx.fg(this));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Sx.dp(this, 44), Sx.dp(this, 38));
        b.setLayoutParams(lp);
        return b;
    }

    private void move(int idx, int dir) {
        int j = idx + dir;
        if (j < 0 || j >= clips.size()) return;
        Clip a = clips.get(idx);
        clips.set(idx, clips.get(j));
        clips.set(j, a);
        selected = j;
        rebuild();
        saveProject();
    }

    private Clip cloneClip(Clip o) {
        return Clip.fromJson(o.toJson());
    }

    private void preview(int idx) {
        if (idx < 0 || idx >= clips.size()) return;
        selected = idx;
        rebuild();
        syncPreview(true);
    }

    /** Loads the selected clip into the player. Reloads only when the clip or its in/out range changed. */
    private void syncPreview(boolean scrollToIt) {
        if (previewBox == null) return;
        if (clips.isEmpty() || selected < 0 || selected >= clips.size()) {
            previewBox.setVisibility(View.GONE);
            stopPlayer();
            previewKey = "";
            return;
        }
        Clip c = clips.get(selected);
        previewBox.setVisibility(View.VISIBLE);
        previewMsg.setText("");
        String fx = effectList(c);
        previewNote.setText(fx.isEmpty()
                ? Sx.t(this, "المعاينة دي للملف الأصلي زي ما هو.", "This preview plays the source file as it is.")
                : Sx.t(this, "المعاينة دي للملف الأصلي بس. " + fx + " بيظهر بعد التصدير مش هنا.",
                "This preview is the source file only. " + fx + " appear after export, not here."));

        File f = new File(c.path);
        if (!f.exists() || !f.canRead()) {
            pv.setVisibility(View.GONE);
            stopPlayer();
            previewKey = "";
            previewMsg.setText(Sx.t(this, "\u26A0\uFE0F الملف مش موجود على الموبايل: " + f.getName() + ". شيل المقطع وضيفه تاني.",
                    "\u26A0\uFE0F The file is not on the phone any more: " + f.getName() + ". Remove the clip and add it again."));
            return;
        }

        String key = c.path + "|" + c.startMs + "|" + c.endMs;
        if (key.equals(previewKey) && player != null) {
            if (scrollToIt) scrollToPreview();
            return;
        }
        previewKey = key;
        stopPlayer();
        pv.setVisibility(View.VISIBLE);

        final long start = c.startMs, end = Math.max(c.startMs + 1, c.endMs);
        player = new ExoPlayer.Builder(this).build();
        pv.setPlayer(player);
        previewSeek.setMax((int) Math.min(Integer.MAX_VALUE, end - start));
        previewSeek.setProgress(0);
        previewTime.setText(Util.fmt(start) + " / " + Util.fmt(end));
        previewPlay.setText("\u25B6\uFE0F");

        player.addListener(new Player.Listener() {
            @Override public void onPlayerError(PlaybackException e) {
                pv.setVisibility(View.GONE);
                previewMsg.setText("\u26A0\uFE0F " + decodeReason(e));
            }

            @Override public void onPlaybackStateChanged(int st) {
                if (st == Player.STATE_READY) { previewMsg.setText(""); pv.setVisibility(View.VISIBLE); }
                if (st == Player.STATE_ENDED) { previewPlay.setText("\u25B6\uFE0F"); }
                if (st == Player.STATE_BUFFERING) previewMsg.setText(Sx.t(StudioActivity.this, "\u23F3 بيحمّل ...", "\u23F3 loading ..."));
            }
        });

        previewSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int value, boolean fromUser) {
                if (fromUser && player != null) {
                    player.seekTo(start + value);
                    previewTime.setText(Util.fmt(start + value) + " / " + Util.fmt(end));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        previewPlay.setOnClickListener(v -> {
            if (player == null) return;
            if (player.isPlaying()) { player.pause(); previewPlay.setText("\u25B6\uFE0F"); return; }
            long pos = player.getCurrentPosition();
            if (pos >= end - 200 || pos < start) player.seekTo(start);
            player.play();
            previewPlay.setText("\u23F8\uFE0F");
        });

        MediaItem.ClippingConfiguration cc = new MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(start).setEndPositionMs(end).build();
        player.setMediaItem(new MediaItem.Builder().setUri(Uri.fromFile(f))
                .setClippingConfiguration(cc).build());
        player.prepare();
        player.setPlayWhenReady(false);
        if (scrollToIt) scrollToPreview();
    }

    private void scrollToPreview() {
        if (page == null || page.scroll == null || previewBox == null) return;
        final View box = previewBox;
        page.scroll.post(() -> page.scroll.smoothScrollTo(0, Math.max(0, box.getTop() - Sx.dp(this, 8))));
    }

    private void updatePreviewPosition() {
        if (player == null || previewSeek == null || previewTime == null) return;
        if (selected < 0 || selected >= clips.size()) return;
        Clip c = clips.get(selected);
        long start = c.startMs, end = Math.max(c.startMs + 1, c.endMs);
        long pos = player.getCurrentPosition();
        long rel = Math.max(0, Math.min(end - start, pos - start));
        previewSeek.setProgress((int) rel);
        previewTime.setText(Util.fmt(start + rel) + " / " + Util.fmt(end));
        previewPlay.setText(player.isPlaying() ? "\u23F8\uFE0F" : "\u25B6\uFE0F");
    }

    private String effectList(Clip c) {
        List<String> parts = new ArrayList<>();
        if (c.filter != 0 || c.hasLook()) parts.add(Sx.t(this, "الفلاتر والألوان", "filters and colour"));
        if (c.hasOverlay()) parts.add(Sx.t(this, "النصوص والملصقات والأشكال", "text, stickers and shapes"));
        if (c.speed != 1f || c.reverse || c.freezeMs > 0) parts.add(Sx.t(this, "السرعة والعكس والتجميد", "speed, reverse and freeze"));
        if (c.motion != 0 || c.rotate != 0) parts.add(Sx.t(this, "الحركة والدوران", "motion and rotation"));
        if (c.trans != 0) parts.add(Sx.t(this, "الانتقالات", "transitions"));
        StringBuilder sb = new StringBuilder();
        for (String x : parts) {
            if (sb.length() > 0) sb.append(Sx.t(this, " و ", " and "));
            sb.append(x);
        }
        return sb.toString();
    }

    private String decodeReason(PlaybackException e) {
        int code = e.errorCode;
        if (code == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
            return Sx.t(this, "الملف مش موجود على الموبايل.", "The file is not on the phone.");
        if (code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                || code == PlaybackException.ERROR_CODE_DECODING_FAILED
                || code == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
                || code == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES)
            return Sx.t(this, "الموبايل ده مش قادر يشغّل الفيديو ده: الصيغة أو الكوديك مش مدعوم على الجهاز. التصدير ممكن يشتغل برضه.",
                    "This phone cannot play this video: unsupported format or codec. The export may still work.");
        if (code == PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
            return Sx.t(this, "مش قادر يقرأ الملف.", "Could not read the file.");
        return Sx.t(this, "مش قادر يشغّل المقطع", "Could not play the clip") + " (" + e.getErrorCodeName() + ")";
    }

    private void stopPlayer() {
        if (player != null) {
            try { player.release(); } catch (Throwable ignored) {}
            player = null;
        }
        if (pv != null) pv.setPlayer(null);
    }

    // ------------------------------------------------------------------ picking

    private void pickVideo() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("video/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, REQ_PICK);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                uris.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        int added = 0;
        for (Uri u : uris) {
            Clip c = importClip(u);
            if (c != null) { clips.add(c); added++; }
        }
        if (added > 0) {
            selected = clips.size() - 1;
            rebuild();
            saveProject();
        } else {
            Toast.makeText(this, Sx.t(this, "مش قادر أقرا الفيديو ده", "Could not read that video"), Toast.LENGTH_LONG).show();
        }
    }

    private Clip importClip(Uri u) {
        try {
            File dir = new File(getFilesDir(), "src");
            if (!dir.exists()) dir.mkdirs();
            String name = Util.displayName(this, u);
            File dst = new File(dir, System.currentTimeMillis() + "_" + name.replaceAll("[^A-Za-z0-9._-]", "_"));
            try (InputStream in = getContentResolver().openInputStream(u);
                 OutputStream os = new FileOutputStream(dst)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            }
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(dst.getAbsolutePath());
            long dur = 0;
            int w = 0, h = 0, rot = 0;
            try { dur = Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)); } catch (Exception ignored) {}
            try { w = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)); } catch (Exception ignored) {}
            try { h = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)); } catch (Exception ignored) {}
            try { rot = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)); } catch (Exception ignored) {}
            r.release();
            if (dur <= 0) { dst.delete(); return null; }
            Clip c = new Clip(dst.getAbsolutePath(), name, 0, dur);
            c.srcDurMs = dur;
            c.srcW = w;
            c.srcH = h;
            c.rotation = rot;
            c.hasAudio = Util.hasAudio(dst.getAbsolutePath());
            return c;
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ clip settings

    private void settings(final int idx) {
        final Clip c = clips.get(idx);
        final Clip backup = cloneClip(c);

        ScrollView sv = new ScrollView(this);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Sx.dp(this, 14);
        box.setPadding(pad, pad, pad, pad);
        sv.addView(box);

        // --- speed
        box.addView(Sx.header(this, Sx.t(this, "السرعة", "Speed")));
        final Spinner spSpeed = spinner(Filters.SPEED_LABELS, speedIndex(c.speed));
        Sx.add(box, spSpeed);

        // --- reverse + freeze
        box.addView(Sx.header(this, Sx.t(this, "عكس وتجميد", "Reverse and freeze")));
        final CheckBox cbRev = new CheckBox(this);
        cbRev.setText(Sx.t(this, "اعكس المقطع (أول 30 ثانية)", "Reverse the clip (first 30s)"));
        cbRev.setTextColor(Sx.fg(this));
        cbRev.setChecked(c.reverse);
        box.addView(cbRev);

        final int[] freeze = {c.freezeMs > 0 ? (int) (c.freezeMs / 1000) : 0};
        seekRow(box, Sx.t(this, "تجميد آخر المقطع (ثانية)", "Freeze the end (seconds)"), 10, freeze[0], v -> freeze[0] = v);

        // --- motion + rotate
        box.addView(Sx.header(this, Sx.t(this, "الحركة والتدوير", "Motion and rotation")));
        final Spinner spMotion = spinner(Sx.ar(this) ? Filters.MOTION_AR : Filters.MOTION_EN, c.motion);
        Sx.add(box, spMotion);
        final Spinner spRot = spinner(Sx.ar(this) ? Filters.ROTATE_AR : new String[]{"None", "90°", "180°", "270°"}, rotateIndex(c.rotate));
        Sx.add(box, spRot);

        // --- filters
        box.addView(Sx.header(this, Sx.t(this, "الفلتر (" + Filters.LOOK_AR.length + " فلتر)", "Filter (" + Filters.LOOK_AR.length + ")")));
        final Spinner spFilter = spinner(Sx.ar(this) ? Filters.LOOK_AR : Filters.LOOK_EN, c.filter);
        Sx.add(box, spFilter);

        // --- colour
        box.addView(Sx.header(this, Sx.t(this, "الألوان و HSL", "Colour and HSL")));
        final int[] bright = {c.bright}, contrast = {c.contrast}, sat = {c.sat}, hue = {c.hue}, gamma = {c.gamma};
        final int[] rs = {c.rSh}, gs = {c.gSh}, bs = {c.bSh};
        seekRow(box, Sx.t(this, "السطوع", "Brightness"), 200, c.bright + 100, v -> bright[0] = v - 100);
        seekRow(box, Sx.t(this, "التباين", "Contrast"), 160, c.contrast - 40, v -> contrast[0] = v + 40);
        seekRow(box, Sx.t(this, "التشبع", "Saturation"), 200, c.sat, v -> sat[0] = v);
        seekRow(box, Sx.t(this, "درجة اللون (HSL hue)", "Hue"), 360, c.hue + 180, v -> hue[0] = v - 180);
        seekRow(box, Sx.t(this, "جاما", "Gamma"), 150, c.gamma - 50, v -> gamma[0] = v + 50);
        seekRow(box, Sx.t(this, "توازن أحمر", "Red balance"), 200, c.rSh + 100, v -> rs[0] = v - 100);
        seekRow(box, Sx.t(this, "توازن أخضر", "Green balance"), 200, c.gSh + 100, v -> gs[0] = v - 100);
        seekRow(box, Sx.t(this, "توازن أزرق", "Blue balance"), 200, c.bSh + 100, v -> bs[0] = v - 100);

        // --- text
        box.addView(Sx.header(this, Sx.t(this, "نص على الفيديو", "Text on the video")));
        final EditText edText = new EditText(this);
        edText.setText(c.text);
        edText.setTextColor(Sx.fg(this));
        edText.setHint(Sx.t(this, "اكتب النص هنا", "Type the text here"));
        box.addView(edText);
        final int[] tSize = {c.textSize}, tColor = {c.textColor}, tPos = {c.textPos}, tFont = {c.textFont};
        Sx.add(box, spinner(Sx.ar(this) ? Filters.POS_AR : Filters.POS_EN, c.textPos));
        final Spinner spTPos = (Spinner) box.getChildAt(box.getChildCount() - 1);
        final Spinner spTColor = spinner(Sx.ar(this) ? Filters.COLOR_AR : Filters.COLOR_EN, c.textColor);
        Sx.add(box, spTColor);
        String[] fonts = new String[Filters.fontCount()];
        for (int i = 0; i < fonts.length; i++) fonts[i] = Filters.fontName(i);
        final Spinner spTFont = spinner(fonts, Math.min(c.textFont, fonts.length - 1));
        Sx.add(box, spTFont);
        seekRow(box, Sx.t(this, "حجم النص", "Text size"), 250, c.textSize, v -> tSize[0] = v);

        // --- sticker and shape
        box.addView(Sx.header(this, Sx.t(this, "ملصق وشكل", "Sticker and shape")));
        final EditText edSticker = new EditText(this);
        edSticker.setText(c.sticker);
        edSticker.setTextColor(Sx.fg(this));
        edSticker.setHint(Sx.t(this, "إيموجي أو رمز (مثال: 🔥)", "Emoji or glyph (e.g. 🔥)"));
        box.addView(edSticker);
        final Spinner spSPos = spinner(Sx.ar(this) ? Filters.POS_AR : Filters.POS_EN, c.stickerPos);
        Sx.add(box, spSPos);
        final int[] sSize = {c.stickerSize};
        seekRow(box, Sx.t(this, "حجم الملصق", "Sticker size"), 250, c.stickerSize, v -> sSize[0] = v);

        final Spinner spShape = spinner(Sx.ar(this) ? Filters.SHAPE_AR : Filters.SHAPE_EN, c.shape);
        Sx.add(box, spShape);
        final Spinner spShPos = spinner(Sx.ar(this) ? Filters.POS_AR : Filters.POS_EN, c.shapePos);
        Sx.add(box, spShPos);
        final Spinner spShColor = spinner(Sx.ar(this) ? Filters.COLOR_AR : Filters.COLOR_EN, c.shapeColor);
        Sx.add(box, spShColor);
        final int[] shSize = {c.shapeSize};
        seekRow(box, Sx.t(this, "حجم الشكل", "Shape size"), 250, c.shapeSize, v -> shSize[0] = v);

        // --- audio
        box.addView(Sx.header(this, Sx.t(this, "الصوت", "Sound")));
        final int[] vol = {c.volume};
        seekRow(box, Sx.t(this, "مستوى الصوت", "Volume"), 200, c.volume, v -> vol[0] = v);

        // --- transition
        if (idx < clips.size() - 1) {
            box.addView(Sx.header(this, Sx.t(this, "الانتقال للمقطع الجاي", "Transition to the next clip")));
            final Spinner spTrans = spinner(Sx.ar(this) ? Filters.TRANS_AR : Filters.TRANS_EN, c.trans);
            Sx.add(box, spTrans);
            final int[] tMs = {c.transMs};
            seekRow(box, Sx.t(this, "مدة الانتقال (ملي ثانية)", "Transition length (ms)"), 1900, c.transMs - 100, v -> tMs[0] = v + 100);

            new AlertDialog.Builder(this)
                    .setTitle(Sx.t(this, "إعدادات المقطع " + (idx + 1), "Clip " + (idx + 1) + " settings"))
                    .setView(sv)
                    .setPositiveButton(Sx.t(this, "حفظ", "Save"), (d, w) -> {
                        c.speed = Filters.SPEEDS[spSpeed.getSelectedItemPosition()];
                        c.reverse = cbRev.isChecked();
                        c.freezeMs = freeze[0] * 1000L;
                        c.motion = spMotion.getSelectedItemPosition();
                        c.rotate = Filters.ROTATE_VAL[spRot.getSelectedItemPosition()];
                        c.filter = spFilter.getSelectedItemPosition();
                        c.bright = bright[0]; c.contrast = contrast[0]; c.sat = sat[0];
                        c.hue = hue[0]; c.gamma = gamma[0];
                        c.rSh = rs[0]; c.gSh = gs[0]; c.bSh = bs[0];
                        c.text = edText.getText().toString();
                        c.textSize = tSize[0];
                        c.textColor = spTColor.getSelectedItemPosition();
                        c.textPos = spTPos.getSelectedItemPosition();
                        c.textFont = spTFont.getSelectedItemPosition();
                        c.sticker = edSticker.getText().toString();
                        c.stickerPos = spSPos.getSelectedItemPosition();
                        c.stickerSize = sSize[0];
                        c.shape = spShape.getSelectedItemPosition();
                        c.shapePos = spShPos.getSelectedItemPosition();
                        c.shapeColor = spShColor.getSelectedItemPosition();
                        c.shapeSize = shSize[0];
                        c.volume = vol[0];
                        c.trans = spTrans.getSelectedItemPosition();
                        c.transMs = tMs[0];
                        rebuild();
                        saveProject();
                    })
                    .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), (d, w) -> {
                        int i = clips.indexOf(c);
                        if (i >= 0) clips.set(i, backup);
                        rebuild();
                    })
                    .show();
        } else {
            new AlertDialog.Builder(this)
                    .setTitle(Sx.t(this, "إعدادات المقطع " + (idx + 1), "Clip " + (idx + 1) + " settings"))
                    .setView(sv)
                    .setPositiveButton(Sx.t(this, "حفظ", "Save"), (d, w) -> {
                        c.speed = Filters.SPEEDS[spSpeed.getSelectedItemPosition()];
                        c.reverse = cbRev.isChecked();
                        c.freezeMs = freeze[0] * 1000L;
                        c.motion = spMotion.getSelectedItemPosition();
                        c.rotate = Filters.ROTATE_VAL[spRot.getSelectedItemPosition()];
                        c.filter = spFilter.getSelectedItemPosition();
                        c.bright = bright[0]; c.contrast = contrast[0]; c.sat = sat[0];
                        c.hue = hue[0]; c.gamma = gamma[0];
                        c.rSh = rs[0]; c.gSh = gs[0]; c.bSh = bs[0];
                        c.text = edText.getText().toString();
                        c.textSize = tSize[0];
                        c.textColor = spTColor.getSelectedItemPosition();
                        c.textPos = spTPos.getSelectedItemPosition();
                        c.textFont = spTFont.getSelectedItemPosition();
                        c.sticker = edSticker.getText().toString();
                        c.stickerPos = spSPos.getSelectedItemPosition();
                        c.stickerSize = sSize[0];
                        c.shape = spShape.getSelectedItemPosition();
                        c.shapePos = spShPos.getSelectedItemPosition();
                        c.shapeColor = spShColor.getSelectedItemPosition();
                        c.shapeSize = shSize[0];
                        c.volume = vol[0];
                        rebuild();
                        saveProject();
                    })
                    .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), (d, w) -> {
                        int i = clips.indexOf(c);
                        if (i >= 0) clips.set(i, backup);
                        rebuild();
                    })
                    .show();
        }
    }

    interface IntCb { void on(int v); }

    private void seekRow(LinearLayout box, String label, int max, int value, final IntCb cb) {
        final TextView t = Sx.text(this, label + ": " + value, 14, false);
        box.addView(t);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setProgress(Math.max(0, Math.min(max, value)));
        final int start = sb.getProgress();
        final int[] cur = {start};
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                cur[0] = p;
                t.setText(label + ": " + p);
                cb.on(p);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        cb.on(start);
        box.addView(sb);
    }

    private int speedIndex(float s) {
        for (int i = 0; i < Filters.SPEEDS.length; i++) if (Math.abs(Filters.SPEEDS[i] - s) < 0.01f) return i;
        return 3;
    }

    private int rotateIndex(int r) {
        for (int i = 0; i < Filters.ROTATE_VAL.length; i++) if (Filters.ROTATE_VAL[i] == r) return i;
        return 0;
    }

    private void split(final int idx) {
        final Clip c = clips.get(idx);
        final EditText ed = new EditText(this);
        ed.setText(String.valueOf((c.endMs - c.startMs) / 2000));
        ed.setTextColor(Sx.fg(this));
        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "تقسيم المقطع " + (idx + 1), "Split clip " + (idx + 1)))
                .setMessage(Sx.t(this, "بعد كام ثانية من بداية المقطع تحب تقسمه؟", "Split after how many seconds from the clip start?"))
                .setView(ed)
                .setPositiveButton(Sx.t(this, "قسّم", "Split"), (d, w) -> {
                    long off;
                    try { off = (long) (Double.parseDouble(ed.getText().toString()) * 1000); }
                    catch (Exception e) { off = (c.endMs - c.startMs) / 2; }
                    if (off < 200 || off > c.srcLen() - 200) {
                        Toast.makeText(this, Sx.t(this, "الوقت ده مش جوه المقطع", "That time is not inside the clip"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    Clip b = cloneClip(c);
                    b.startMs = c.startMs + off;
                    c.endMs = c.startMs + off;
                    b.trans = c.trans;
                    c.trans = 0;
                    clips.add(idx + 1, b);
                    rebuild();
                    saveProject();
                })
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    // ------------------------------------------------------------------ export

    private void askStill() {
        final EditText ed = new EditText(this);
        ed.setText("1");
        ed.setTextColor(Sx.fg(this));
        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "لقطة ثابتة", "Still picture"))
                .setMessage(Sx.t(this, "بعد كام ثانية من أول الفيديو؟", "After how many seconds from the start?"))
                .setView(ed)
                .setPositiveButton(Sx.t(this, "صدّر", "Export"), (d, w) -> {
                    int sec = 1;
                    try { sec = (int) Double.parseDouble(ed.getText().toString()); } catch (Exception ignored) {}
                    doExportAt(StudioExport.MODE_STILL, sec);
                })
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    private void askGif() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Sx.dp(this, 14);
        box.setPadding(pad, pad, pad, pad);
        final int[] start = {0}, dur = {5}, w = {480};
        box.addView(Sx.text(this, Sx.t(this, "من الثانية", "From second"), 14, false));
        seekRow(box, Sx.t(this, "البداية", "Start"), 120, 0, v -> start[0] = v);
        seekRow(box, Sx.t(this, "المدة (ثانية)", "Length (seconds)"), 30, 5, v -> dur[0] = Math.max(1, v));
        seekRow(box, Sx.t(this, "العرض (بكسل)", "Width (pixels)"), 700, 480, v -> w[0] = Math.max(120, v));
        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "تصدير GIF", "Export GIF"))
                .setView(box)
                .setPositiveButton(Sx.t(this, "صدّر", "Export"), (d, dd) -> doExportGif(start[0], Math.max(1, dur[0]), Math.max(120, w[0])))
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    private void doExport(int mode) {
        if (busy) return;
        if (clips.isEmpty()) {
            Toast.makeText(this, Sx.t(this, "ضيف مقطع الأول", "Add a clip first"), Toast.LENGTH_LONG).show();
            return;
        }
        run(StudioExport.MODE_VIDEO, 0, 0, 480);
    }

    private void doExportAt(int mode, int at) {
        if (busy) return;
        if (clips.isEmpty()) {
            Toast.makeText(this, Sx.t(this, "ضيف مقطع الأول", "Add a clip first"), Toast.LENGTH_LONG).show();
            return;
        }
        run(mode, at, 0, 480);
    }

    private void doExportGif(int start, int dur, int w) {
        if (busy) return;
        if (clips.isEmpty()) {
            Toast.makeText(this, Sx.t(this, "ضيف مقطع الأول", "Add a clip first"), Toast.LENGTH_LONG).show();
            return;
        }
        run(StudioExport.MODE_GIF, start, dur, w);
    }

    private void run(int mode, int at, int dur, int gifW) {
        StudioExport.reset();
        final File srt = (mode == StudioExport.MODE_VIDEO && capBurnOn() && cueCount() > 0) ? buildSrt() : null;
        if (mode == StudioExport.MODE_VIDEO && capBurnOn() && cueCount() > 0 && srt == null) {
            status.setText(Sx.t(this, "❌ الترجمة موجودة بس مش قادر أجهّز ملفها، فمش هتتحرق. المشروع اتصدّر من غير ترجمة.",
                    "❌ Captions exist but the subtitle file could not be written, so they will not burn. The project would export without them."));
            return;
        }
        busy = true;
        prog.setVisibility(View.VISIBLE);
        prog.setProgress(0);
        if (cancelBtn != null) { cancelBtn.setVisibility(View.VISIBLE); cancelBtn.setEnabled(true); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        status.setText(Sx.t(this, "بنجهز ...", "Preparing ..."));
        saveProject();
        List<Clip> copy = new ArrayList<>();
        for (Clip c : clips) copy.add(cloneClip(c));

        StudioExport.exportVideo(this, copy, spRes.getSelectedItemPosition(), spFps.getSelectedItemPosition(),
                spQual.getSelectedItemPosition(), mode, at, dur, gifW, srt, capSize, capPos, Filters.COLORS[Math.max(0, Math.min(capColor, Filters.COLORS.length - 1))], capOutline, new StudioExport.Cb() {
                    @Override public void status(String s) { status.setText(s); }

                    @Override public void progress(int pct) { prog.setProgress(pct); }

                    @Override public void done(boolean ok, String msg, File out, boolean image) {
                        busy = false;
                        prog.setVisibility(View.GONE);
                        if (cancelBtn != null) { cancelBtn.setVisibility(View.GONE); cancelBtn.setEnabled(true); }
                        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                        if (!ok || out == null) {
                            status.setText(StudioExport.CANCELLED.equals(msg)
                                    ? Sx.t(StudioActivity.this, "\u23F9\uFE0F اتلغى التصدير والملف الناقص اتمسح. المشروع زي ما هو.",
                                    "\u23F9\uFE0F Export cancelled and the partial file deleted. The project is unchanged.")
                                    : "❌ " + msg);
                            return;
                        }
                        String ext = image ? (out.getName().endsWith(".gif") ? ".gif" : ".jpg") : ".mp4";
                        String mime = image ? (ext.equals(".gif") ? "image/gif" : "image/jpeg") : "video/mp4";
                        String name = "montaj_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ext;
                        if (srt != null && srt.exists()) { saveSrt(srt); srt.delete(); }
                        boolean saved = Sx.saveToGallery(StudioActivity.this, out, name, mime, !image, "Montaj");
                        out.delete();
                        String folder = image ? "Pictures/Montaj" : "Movies/Montaj";
                        status.setText(saved
                                ? Sx.t(StudioActivity.this, "✅ اتحفظ في " + folder + " باسم " + name,
                                "✅ Saved to " + folder + " as " + name)
                                : Sx.t(StudioActivity.this, "❌ اتصدّر بس مش قادر أحفظه في المعرض", "❌ Rendered but could not save it to the gallery"));
                    }
                });
    }

    // ------------------------------------------------------------------ captions

    private boolean capBurnOn() { return Sx.sp(this).getBoolean("capBurn", true); }
    private void setCapBurn(boolean on) { Sx.sp(this).edit().putBoolean("capBurn", on).apply(); }

    private int cueCount() {
        int n = 0;
        for (Clip c : clips) if (c.cues != null) n += c.cues.size();
        return n;
    }

    private void refreshCaptionState() {
        if (capLine == null) return;
        int n = cueCount();
        capLine.setText(n == 0
                ? Sx.t(this, "مفيش ترجمة محفوظة للمشروع ده. اضغط «ترجمة تلقائية» الأول.",
                "No captions saved for this project yet. Tap auto captions first.")
                : Sx.t(this, "الترجمة جاهزة: " + n + " سطر محفوظين مع المشروع، وهيتحرقوا على الفيديو وقت التصدير.",
                "Captions ready: " + n + " lines saved with the project, burned into the video on export."));
        if (capBurn != null) {
            capBurn.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
            capBurn.setChecked(capBurnOn());
        }
    }

    private void captionStyle() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Sx.dp(this, 14);
        box.setPadding(pad, pad, pad, pad);
        final int[] size = {capSize}, pos = {capPos}, col = {capColor}, out = {capOutline};
        box.addView(Sx.text(this, Sx.t(this, "حجم الخط", "Font size"), 14, false));
        seekRow(box, Sx.t(this, "الحجم", "Size"), 28, capSize - 12, v -> size[0] = v + 12);
        final Spinner spPos = spinner(new String[]{Sx.t(this, "تحت", "Bottom"), Sx.t(this, "وسط", "Middle"), Sx.t(this, "فوق", "Top")},
                capPos == 2 ? 0 : (capPos == 5 ? 1 : 2));
        box.addView(Sx.text(this, Sx.t(this, "المكان", "Position"), 14, false));
        Sx.add(box, spPos);
        final Spinner spCol = spinner(Sx.ar(this) ? Filters.COLOR_AR : Filters.COLOR_EN, capColor);
        box.addView(Sx.text(this, Sx.t(this, "اللون", "Colour"), 14, false));
        Sx.add(box, spCol);
        box.addView(Sx.text(this, Sx.t(this, "سُمك الحدود", "Outline"), 14, false));
        seekRow(box, Sx.t(this, "الحدود", "Outline"), 5, capOutline, v -> out[0] = v);

        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "شكل الترجمة", "Caption style"))
                .setView(box)
                .setPositiveButton(Sx.t(this, "حفظ", "Save"), (d, w) -> {
                    capSize = size[0];
                    capPos = spPos.getSelectedItemPosition() == 0 ? 2 : (spPos.getSelectedItemPosition() == 1 ? 5 : 8);
                    capColor = spCol.getSelectedItemPosition();
                    capOutline = out[0];
                })
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    private void captionsFlow() {
        if (busy) return;
        if (clips.isEmpty()) {
            Toast.makeText(this, Sx.t(this, "ضيف مقطع الأول", "Add a clip first"), Toast.LENGTH_LONG).show();
            return;
        }
        if (Captions.ready(this)) { transcribeAll(); return; }
        long free = Captions.freeBytes(this);
        String msg = Sx.t(this,
                "الترجمة بتشتغل على الجهاز بنموذج عربي بينزل مرة واحدة بس (حوالي 100 ميجا) ويفضل محفوظ.\n"
                        + "المساحة الفاضية عندك: " + Sx.mb(free) + "\n"
                        + "بصراحة: دقة العربي المصري مش زي جوجل، وبتتحسن لو الصوت واضح ومفيش دوشة. الترجمة بتاخد وقت على الفيديو الطويل.",
                "Captions run on the device with an Arabic model that downloads once (about 100 MB) and stays saved.\n"
                        + "Free storage: " + Sx.mb(free) + "\n"
                        + "Plainly: Egyptian Arabic accuracy is not Google-level, and it does better on clear audio. Long videos take a while.");
        if (free > 0 && free < Captions.BYTES_AR * 3) {
            new AlertDialog.Builder(this)
                    .setTitle(Sx.t(this, "مساحة مش كفاية", "Not enough space"))
                    .setMessage(Sx.t(this, "محتاجين حوالي 300 ميجا فاضية عشان النموذج والفيديو المؤقت. المساحة عندك " + Sx.mb(free),
                            "About 300 MB free is needed for the model and the temporary video. You have " + Sx.mb(free)))
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "تنزيل نموذج الترجمة", "Download the caption model"))
                .setMessage(msg)
                .setPositiveButton(Sx.t(this, "نزّل", "Download"), (d, w) -> downloadModel())
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    private void downloadModel() {
        final ProgressBar pb = Sx.progress(this);
        final TextView tv = Sx.text(this, "0%", 14, false);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Sx.dp(this, 16);
        box.setPadding(pad, pad, pad, pad);
        box.addView(tv);
        box.addView(pb);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "بننزّل النموذج ...", "Downloading the model ..."))
                .setView(box)
                .setCancelable(false)
                .create();
        dlg.show();
        Captions.download(this, new Captions.Dl() {
            @Override public void onProgress(int pct, long got, long total) {
                runOnUiThread(() -> {
                    pb.setProgress(pct);
                    tv.setText(pct + "%  -  " + Sx.mb(got) + " / " + Sx.mb(total));
                });
            }
            @Override public void onDone(boolean ok, String err) {
                runOnUiThread(() -> {
                    try { dlg.dismiss(); } catch (Exception ignored) {}
                    if (!ok) {
                        status.setText("❌ " + err);
                        Toast.makeText(StudioActivity.this, err, Toast.LENGTH_LONG).show();
                        return;
                    }
                    transcribeAll();
                });
            }
        });
    }

    private void transcribeAll() {
        StudioExport.reset();
        busy = true;
        prog.setVisibility(View.VISIBLE);
        prog.setProgress(0);
        if (cancelBtn != null) { cancelBtn.setVisibility(View.VISIBLE); cancelBtn.setEnabled(true); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        long audioMs = 0;
        for (Clip c : clips) if (c.hasAudio) audioMs += c.srcLen();
        final String est = Util.fmt(Math.max(5, (long) (audioMs / 1000.0 * 0.35) * 1000));
        status.setText(Sx.t(this, "بنسمع المقاطع ... التقدير التقريبي " + est + " على موبايل متوسط.",
                "Listening to the clips ... rough estimate " + est + " on a mid-range phone."));
        final List<Clip> copy = new ArrayList<>();
        for (Clip c : clips) copy.add(cloneClip(c));

        new Thread(() -> {
            int done = 0, totalCues = 0, noAudio = 0;
            String firstProblem = "";
            for (int i = 0; i < copy.size(); i++) {
                Clip c = copy.get(i);
                final int idx = i;
                runOnUiThread(() -> status.setText(Sx.t(StudioActivity.this, "بنسمع مقطع " + (idx + 1) + " من " + copy.size() + " ...",
                        "Listening to clip " + (idx + 1) + " of " + copy.size() + " ...")));
                if (StudioExport.isCancelled()) break;
                if (!c.hasAudio) {
                    noAudio++;
                    done++;
                    continue;
                }
                File wav = new File(getCacheDir(), "asr_" + i + "_" + System.currentTimeMillis() + ".wav");
                String cmd = "-y -ss " + StudioExport.f(c.startMs / 1000.0) + " -t " + StudioExport.f(c.srcLen() / 1000.0)
                        + " -i \"" + c.path + "\" -vn -ac 1 -ar 16000 -f wav \"" + wav.getAbsolutePath() + "\"";
                boolean ok = StudioExport.runSync(cmd, c.srcLen(), null);
                if (!ok || !wav.exists() || wav.length() < 1000) {
                    if (firstProblem.isEmpty()) {
                        firstProblem = Sx.t(this, "مقطع " + (i + 1) + ": مش قادر أطلع منه صوت (الملف مش مقروء أو مفيش مسار صوت).",
                                "Clip " + (i + 1) + ": could not extract audio (file unreadable or no audio track).");
                    }
                    wav.delete();
                    done++;
                    continue;
                }
                Captions.Result res = Captions.recognize(this, wav);
                wav.delete();
                if (!res.error.isEmpty() && firstProblem.isEmpty()) firstProblem = Sx.t(this, "مقطع " + (i + 1) + ": " + res.error,
                        "Clip " + (i + 1) + ": " + res.error);
                if (!res.cues.isEmpty()) {
                    List<Captions.Cue> cues = res.cues;
                    if (c.speed != 1f) {
                        for (Captions.Cue q : cues) {
                            q.startMs = (long) (q.startMs / c.speed);
                            q.endMs = (long) (q.endMs / c.speed);
                        }
                    }
                    c.cues = cues;
                    totalCues += cues.size();
                } else if (res.error.isEmpty() && firstProblem.isEmpty()) {
                    firstProblem = Sx.t(this, "مقطع " + (i + 1) + ": مفيش كلام واضح اتعرّف عليه (دوشة أو صوت واطي).",
                            "Clip " + (i + 1) + ": no clear speech recognised (noise or low volume).");
                }
                done++;
                final int pct = done * 100 / Math.max(1, copy.size());
                runOnUiThread(() -> prog.setProgress(pct));
            }
            final int total = totalCues, silent = noAudio;
            final String problem = firstProblem;
            final boolean wasCancelled = StudioExport.isCancelled();
            runOnUiThread(() -> {
                busy = false;
                prog.setVisibility(View.GONE);
                if (cancelBtn != null) { cancelBtn.setVisibility(View.GONE); cancelBtn.setEnabled(true); }
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                for (int i = 0; i < clips.size() && i < copy.size(); i++) clips.get(i).cues = copy.get(i).cues;
                if (wasCancelled) {
                    status.setText(Sx.t(StudioActivity.this, "⏹️ اتلغت الترجمة. أي سطر اتعرّف عليه قبل الإلغاء محفوظ.",
                            "⏹️ Captions cancelled. Anything recognised before the stop was kept."));
                    rebuild();
                    saveProject();
                    return;
                }
                if (total > 0) {
                    status.setText(Sx.t(StudioActivity.this,
                            "✅ الترجمة جاهزة: " + total + " سطر. محفوظة مع المشروع وهتتحرق على الفيديو وقت التصدير، والـ SRT بيتحفظ جنبه."
                                    + (silent > 0 ? " (" + silent + " مقطع مفيش فيه صوت فاتخطى)" : "")
                                    + (problem.isEmpty() ? "" : "\n" + problem),
                            "✅ Captions ready: " + total + " lines. Saved with the project, burned into the video on export, and the SRT is saved next to it."
                                    + (silent > 0 ? " (" + silent + " clip(s) had no audio and were skipped)" : "")
                                    + (problem.isEmpty() ? "" : "\n" + problem)));
                    setCapBurn(true);
                } else {
                    status.setText(Sx.t(StudioActivity.this, "مفيش ترجمة اتطلعت. " + (problem.isEmpty()
                                    ? "جرّب مقطع صوته أوضح." : problem),
                            "No captions came out. " + (problem.isEmpty() ? "Try a clip with clearer sound." : problem)));
                }
                rebuild();
                saveProject();
            });
        }).start();
    }

    private File buildSrt() {
        List<Captions.Cue> all = new ArrayList<>();
        long off = 0;
        for (Clip c : clips) {
            if (c.cues != null) {
                for (Captions.Cue q : c.cues) {
                    all.add(new Captions.Cue(q.startMs + off, q.endMs + off, q.text));
                }
            }
            off += c.effMs();
        }
        if (all.isEmpty()) return null;
        File f = new File(getCacheDir(), "subs_" + System.currentTimeMillis() + ".srt");
        return Captions.writeSrt(all, 0, f);
    }

    private void saveSrt(File srt) {
        try {
            android.content.ContentValues v = new android.content.ContentValues();
            String name = "montaj_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".srt";
            v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/x-subrip");
            v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Download/Montaj");
            android.net.Uri item = getContentResolver().insert(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (item == null) return;
            try (InputStream in = new FileInputStream(srt);
                 OutputStream os = getContentResolver().openOutputStream(item)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            }
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ quick tools

    private Clip selectedClip() {
        if (selected < 0 || selected >= clips.size()) {
            Toast.makeText(this, Sx.t(this, "اختار مقطع من القايمة الأول", "Pick a clip from the list first"), Toast.LENGTH_LONG).show();
            return null;
        }
        return clips.get(selected);
    }

    private void editCaptions() {
        if (selected < 0 || selected >= clips.size()) {
            Toast.makeText(this, Sx.t(this, "اختار مقطع من القايمة الأول", "Pick a clip from the list first"), Toast.LENGTH_LONG).show();
            return;
        }
        Clip c = clips.get(selected);
        if (c.cues == null || c.cues.isEmpty()) {
            Toast.makeText(this, Sx.t(this, "المقطع ده مفيش فيه سطور ترجمة. اضغط «ترجمة تلقائية» الأول.",
                    "This clip has no caption lines yet. Tap auto captions first."), Toast.LENGTH_LONG).show();
            return;
        }
        saveProject();
        android.content.Intent i = new android.content.Intent(this, CaptionEditActivity.class);
        i.putExtra("clip", selected);
        startActivity(i);
    }

    private void speedQuick() {
        final Clip c = selectedClip();
        if (c == null) return;
        int cur = 3;
        for (int i = 0; i < Filters.SPEEDS.length; i++) {
            if (Math.abs(Filters.SPEEDS[i] - c.speed) < 0.001f) cur = i;
        }
        final int[] pick = {cur};
        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "سرعة المقطع", "Clip speed"))
                .setSingleChoiceItems(Filters.SPEED_LABELS, cur, (d, w) -> pick[0] = w)
                .setPositiveButton(Sx.t(this, "طبّق", "Apply"), (d, w) -> {
                    c.speed = Filters.SPEEDS[Math.max(0, Math.min(pick[0], Filters.SPEEDS.length - 1))];
                    status.setText(Sx.t(this, "✅ السرعة بقت " + Filters.SPEED_LABELS[pick[0]]
                                    + ". الصوت بيتمدد مع الصورة، فمش بيبقى صوت بطّة.",
                            "✅ Speed is now " + Filters.SPEED_LABELS[pick[0]]
                                    + ". The audio is time-stretched with the picture, so it does not turn into a chipmunk."));
                    rebuild();
                    saveProject();
                })
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    private void enhanceQuick() {
        final Clip c = selectedClip();
        if (c == null) return;
        int[] v = Tools.enhance(c);
        c.bright = v[0];
        c.contrast = v[1];
        c.sat = v[2];
        c.normalizeAudio = true;
        status.setText(Sx.t(this,
                "✅ تحسين تلقائي: سطوع " + v[0] + "، تباين " + v[1] + "٪، تشبّع " + v[2] + "٪، والصوت هيتظبط على مستوى ثابت وقت التصدير. القيم دي محسوبة من الصورة نفسها، مش أرقام ثابتة.",
                "✅ Auto enhance: brightness " + v[0] + ", contrast " + v[1] + "%, saturation " + v[2] + "%, and the audio is levelled on export. These values come from the picture itself, not fixed numbers."));
        rebuild();
        saveProject();
    }

    private void autoCutFlow() {
        final Clip c = selectedClip();
        if (c == null) return;
        if (busy) return;
        if (!c.hasAudio) {
            status.setText(Sx.t(this, "المقطع ده مفيش فيه صوت، فمفيش صمت أدوّر عليه.",
                    "This clip has no audio, so there is no silence to look for."));
            return;
        }
        busy = true;
        prog.setVisibility(View.VISIBLE);
        prog.setProgress(0);
        status.setText(Sx.t(this, "بدوّر على الصمت ...", "Looking for silence ..."));
        new Thread(() -> {
            final List<Tools.Range> sil = Tools.silences(c);
            final List<Tools.Range> keep = Tools.keepSegments(c, sil);
            long removed = 0;
            for (Tools.Range r : sil) removed += r.len();
            long keptMs = 0;
            for (Tools.Range r : keep) keptMs += r.len();
            final long removedMs = removed, keptTotal = keptMs;
            runOnUiThread(() -> {
                busy = false;
                prog.setVisibility(View.GONE);
                if (sil.isEmpty()) {
                    status.setText(Sx.t(this, "مفيش صمت اتلقى في المقطع ده (مفيش حتة أهدى من -35 ديسيبل وطولها نص ثانية).",
                            "No silence found in this clip (nothing quieter than -35 dB lasting half a second)."));
                    return;
                }
                if (keep.isEmpty()) {
                    status.setText(Sx.t(this, "الصمت أطول من الكلام في المقطع ده، فمش هقص حاجة. جرّب مقطع تاني.",
                            "Silence is longer than speech in this clip, so nothing was cut. Try another clip."));
                    return;
                }
                new AlertDialog.Builder(this)
                        .setTitle(Sx.t(this, "قص الصمت", "Auto cut"))
                        .setMessage(Sx.t(this,
                                "هيتشال " + Util.fmt(removedMs) + " صمت في " + sil.size() + " مكان.\n"
                                        + "الباقي: " + Util.fmt(keptTotal) + " في " + keep.size() + " مقطع.\n\n"
                                        + "الطريقة: أي حتة أهدى من -35 ديسيبل وطولها 0.6 ثانية على الأقل بتتحسب صمت، وبنسيب 0.15 ثانية حول كل قطع عشان الكلام ميتقصّش.\n\n"
                                        + "المقطع الأصلي مش بيتغير، بيتقسم لمقاطع على الخط الزمني.",
                                "Removing " + Util.fmt(removedMs) + " of silence in " + sil.size() + " places.\n"
                                        + "Remaining: " + Util.fmt(keptTotal) + " in " + keep.size() + " clips.\n\n"
                                        + "Method: anything quieter than -35 dB lasting at least 0.6 s counts as silence, and 0.15 s is kept around each cut so words are not clipped.\n\n"
                                        + "The original file is untouched; the clip is split into pieces on the timeline."))
                        .setPositiveButton(Sx.t(this, "طبّق", "Apply"), (d, w) -> applyCut(c, keep))
                        .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                        .show();
            });
        }).start();
    }

    private void applyCut(Clip c, List<Tools.Range> keep) {
        int i = clips.indexOf(c);
        if (i < 0) return;
        List<Clip> pieces = new ArrayList<>();
        for (Tools.Range r : keep) {
            Clip n = cloneClip(c);
            n.startMs = c.startMs + r.startMs;
            n.endMs = c.startMs + r.endMs;
            n.cues = null;
            pieces.add(n);
        }
        clips.remove(i);
        clips.addAll(i, pieces);
        selected = i;
        status.setText(Sx.t(this, "✅ المقطع بقى " + pieces.size() + " قطعة بعد شيل الصمت. الأصلي زي ما هو.",
                "✅ The clip is now " + pieces.size() + " pieces after removing the silence. The original is untouched."));
        rebuild();
        saveProject();
    }

    private void coverFlow() {
        final Clip c = selectedClip();
        if (c == null) return;
        final EditText et = new EditText(this);
        et.setHint(Sx.t(this, "كلام على الغلاف (اختياري)", "Text on the cover (optional)"));
        final SeekBar sb = new SeekBar(this);
        sb.setMax((int) Math.max(1, c.srcLen()));
        sb.setProgress((int) (c.srcLen() / 3));
        final TextView t = Sx.text(this, Util.fmt(c.srcLen() / 3) + " / " + Util.fmt(c.srcLen()), 12, false);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean u) {
                t.setText(Util.fmt(v) + " / " + Util.fmt(c.srcLen()));
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Sx.dp(this, 16);
        box.setPadding(pad, pad, pad, pad);
        box.addView(t);
        box.addView(sb);
        box.addView(et);
        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "صورة الغلاف", "Cover picture"))
                .setMessage(Sx.t(this, "اختار اللحظة اللي عايزها، واكتب كلام لو تحب. هتتحفظ في Pictures/Montaj.",
                        "Pick the moment you want and add text if you like. It saves to Pictures/Montaj."))
                .setView(box)
                .setPositiveButton(Sx.t(this, "اعمل الغلاف", "Make the cover"), (d, w) -> makeCover(c, sb.getProgress(), et.getText().toString()))
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    private void makeCover(final Clip c, final long atMs, final String text) {
        status.setText(Sx.t(this, "بعمل الغلاف ...", "Making the cover ..."));
        final File out = new File(getCacheDir(), "cover_" + System.currentTimeMillis() + ".jpg");
        new Thread(() -> {
            final File f = Tools.cover(c, atMs, text, 0xFFFFFFFF, out);
            runOnUiThread(() -> {
                if (f == null || !f.exists()) {
                    status.setText(Sx.t(this, "❌ مش قادر أطلع فريم من المقطع ده", "❌ Could not pull a frame from this clip"));
                    return;
                }
                String name = "montaj_cover_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".jpg";
                boolean saved = Sx.saveToGallery(StudioActivity.this, f, name, "image/jpeg", false, "Montaj");
                status.setText(saved
                        ? Sx.t(this, "✅ الغلاف اتحفظ في Pictures/Montaj باسم " + name, "✅ Cover saved to Pictures/Montaj as " + name)
                        : Sx.t(this, "❌ اتصنع بس مش قادر أحفظه في المعرض", "❌ Made, but could not save it to the gallery"));
            });
        }).start();
    }

    // ------------------------------------------------------------------ background removal

    /** Rough space the frame pipeline needs: JPEG frames at both stages plus a margin. */
    private long bgNeededBytes(Clip c) {
        double sec = Math.max(1.0, c.srcLen() / 1000.0);
        double px = Math.max(1.0, (double) Math.max(1, c.srcW) * Math.max(1, c.srcH));
        double frames = Math.min(900.0, Math.max(1.0, Math.round(sec * 12)));
        return (long) (frames * px * 0.30 * 2) + 40L * 1024 * 1024;
    }

    private void bgFlow() {
        if (busy) return;
        if (selected < 0 || selected >= clips.size()) {
            Toast.makeText(this, Sx.t(this, "اختار مقطع من القايمة الأول", "Pick a clip from the list first"), Toast.LENGTH_LONG).show();
            return;
        }
        final Clip c = clips.get(selected);
        if (c.srcLen() > 120000L) {
            new AlertDialog.Builder(this)
                    .setTitle(Sx.t(this, "المقطع طويل", "The clip is long"))
                    .setMessage(Sx.t(this, "إزالة الخلفية بتشتغل فريم فريم على الموبايل، فالمقطع لازم يكون دقيقتين أو أقل. قصّر المقطع الأول (زرار ✂️).",
                            "Background removal works frame by frame on the phone, so the clip must be two minutes or less. Shorten it first (the ✂️ button)."))
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        if (Seg.ready(this)) { bgColour(); return; }
        long free = Seg.freeBytes(this);
        long need = bgNeededBytes(c);
        String msg = Sx.t(this,
                "النموذج صغير (حوالي 250 كيلو) وبينزل مرة واحدة بس ويفضل محفوظ.\n"
                        + "المساحة المطلوبة للمقطع ده حوالي " + Sx.mb(need) + "، والفاضي عندك " + Sx.mb(free) + ".\n"
                        + "بصراحة: بيشتغل على الأشخاص. على أي حاجة تانية النتيجة هتطلع غلط.\n"
                        + "وبطيء: كل ثانية فيديو بتاخد وقت زيها أو أكتر.",
                "The model is small (about 250 KB), downloads once and stays saved.\n"
                        + "This clip needs about " + Sx.mb(need) + " of space; you have " + Sx.mb(free) + " free.\n"
                        + "Plainly: it works on people. On anything else the result will be wrong.\n"
                        + "It is slow: each second of video takes about as long or longer.");
        if (free > 0 && free < need) {
            new AlertDialog.Builder(this)
                    .setTitle(Sx.t(this, "مساحة مش كفاية", "Not enough space"))
                    .setMessage(Sx.t(this, "محتاجين حوالي " + Sx.mb(need) + " فاضية عشان الفريمات المؤقتة، والفاضي عندك " + Sx.mb(free) + ". فضّي شوية أو قصّر المقطع.",
                            "About " + Sx.mb(need) + " free is needed for the temporary frames and you have " + Sx.mb(free) + ". Free some space or shorten the clip."))
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "تنزيل نموذج إزالة الخلفية", "Download the background removal model"))
                .setMessage(msg)
                .setPositiveButton(Sx.t(this, "نزّل", "Download"), (d, w) -> bgDownload())
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    private void bgDownload() {
        final ProgressBar pb = Sx.progress(this);
        final TextView tv = Sx.text(this, "0%", 14, false);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Sx.dp(this, 16);
        box.setPadding(pad, pad, pad, pad);
        box.addView(tv);
        box.addView(pb);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "بننزّل النموذج ...", "Downloading the model ..."))
                .setView(box)
                .setCancelable(false)
                .create();
        dlg.show();
        Seg.download(this, new Seg.Dl() {
            @Override public void onProgress(int pct, long got, long total) {
                runOnUiThread(() -> {
                    pb.setProgress(pct);
                    tv.setText(pct + "%  -  " + Sx.mb(got) + " / " + Sx.mb(total));
                });
            }
            @Override public void onDone(boolean ok, String err) {
                runOnUiThread(() -> {
                    try { dlg.dismiss(); } catch (Exception ignored) {}
                    if (!ok) { status.setText("❌ " + err); return; }
                    bgColour();
                });
            }
        });
    }

    private void bgColour() {
        final Spinner sp = spinner(Sx.ar(this) ? Filters.COLOR_AR : Filters.COLOR_EN, 1);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Sx.dp(this, 16);
        box.setPadding(pad, pad, pad, pad);
        box.addView(Sx.text(this, Sx.t(this, "لون الخلفية الجديدة", "New background colour"), 14, false));
        Sx.add(box, sp);
        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "إزالة الخلفية", "Remove background"))
                .setMessage(Sx.t(this, "المقطع " + (selected + 1) + ". العملية بتاخد وقت على قد طول المقطع.",
                        "Clip " + (selected + 1) + ". This takes time in proportion to the clip length."))
                .setView(box)
                .setPositiveButton(Sx.t(this, "ابدأ", "Start"), (d, w) -> bgRun(sp.getSelectedItemPosition()))
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    private void bgRun(int colourIdx) {
        StudioExport.reset();
        final Clip c = clips.get(selected);
        busy = true;
        prog.setVisibility(View.VISIBLE);
        prog.setProgress(0);
        if (cancelBtn != null) { cancelBtn.setVisibility(View.VISIBLE); cancelBtn.setEnabled(true); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        final TextView tv = status;
        final ProgressBar pb = prog;
        final File frames = new File(getCacheDir(), "seg_" + System.currentTimeMillis());
        final int color = Filters.COLORS[Math.max(0, Math.min(colourIdx, Filters.COLORS.length - 1))];

        Seg.processClip(this, c, color, 12, frames, new Seg.Cb() {
            @Override public void onProgress(int pct) {
                runOnUiThread(() -> {
                    pb.setProgress(pct);
                    tv.setText(Sx.t(StudioActivity.this, "بشيل الخلفية ... " + pct + "%", "Removing the background ... " + pct + "%"));
                });
            }

            @Override public void onDone(boolean ok, String msg, File out) {
                busy = false;
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                pb.setVisibility(View.GONE);
                if (cancelBtn != null) { cancelBtn.setVisibility(View.GONE); cancelBtn.setEnabled(true); }
                try { deleteTree(frames); } catch (Exception ignored) {}
                if (!ok || out == null) {
                    status.setText(StudioExport.CANCELLED.equals(msg)
                            ? Sx.t(StudioActivity.this, "\u23F9\uFE0F اتلغت إزالة الخلفية. المقطع زي ما هو.",
                            "\u23F9\uFE0F Background removal cancelled. The clip is unchanged.")
                            : "❌ " + msg);
                    return;
                }
                File dst = new File(new File(getFilesDir(), "src"), "nobg_" + System.currentTimeMillis() + ".mp4");
                try (InputStream in = new FileInputStream(out); OutputStream os = new FileOutputStream(dst)) {
                    byte[] buf = new byte[1 << 16];
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                } catch (Exception e) {
                    status.setText(Sx.t(StudioActivity.this, "❌ مش قادر أحفظ المقطع", "❌ Could not save the clip"));
                    return;
                }
                out.delete();
                int i = clips.indexOf(c);
                if (i >= 0) {
                    Clip n = cloneClip(c);
                    n.path = dst.getAbsolutePath();
                    n.name = Sx.t(StudioActivity.this, "بدون خلفية", "No background");
                    n.startMs = 0;
                    n.endMs = Util.durationMs(n.path);
                    n.srcDurMs = n.endMs;
                    n.hasAudio = Util.hasAudio(n.path);
                    n.cues = null;
                    clips.set(i, n);
                }
                status.setText(Sx.t(StudioActivity.this, "✅ الخلفية اتشالت. راجع المقطع قبل التصدير.", "✅ Background removed. Check the clip before exporting."));
                rebuild();
                saveProject();
            }
        });
    }

    private void deleteTree(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "مسح المشروع", "Clear project"))
                .setMessage(Sx.t(this, "هيتمسح كل المقاطع من المشروع. الملفات الأصلية على الموبايل مش هتتمسح.",
                        "All clips are removed from the project. The original files on your phone are not touched."))
                .setPositiveButton(Sx.t(this, "امسح", "Clear"), (d, w) -> {
                    clips.clear();
                    selected = -1;
                    pv.setVisibility(View.GONE);
                    if (player != null) { player.release(); player = null; pv.setPlayer(null); }
                    rebuild();
                    saveProject();
                })
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    // ------------------------------------------------------------------ project file

    private File projFile() {
        return new File(getFilesDir(), "studio_project.json");
    }

    private void saveProject() {
        try {
            JSONArray arr = new JSONArray();
            for (Clip c : clips) arr.put(c.toJson());
            try (FileOutputStream os = new FileOutputStream(projFile())) {
                os.write(arr.toString().getBytes("UTF-8"));
            }
            projStamp = projFile().lastModified();
        } catch (Exception ignored) {}
    }

    private void loadProject() {
        try {
            File f = projFile();
            if (!f.exists()) return;
            byte[] buf = new byte[(int) f.length()];
            try (FileInputStream in = new FileInputStream(f)) {
                int n = in.read(buf);
                if (n <= 0) return;
            }
            JSONArray arr = new JSONArray(new String(buf, "UTF-8"));
            for (int i = 0; i < arr.length(); i++) {
                Clip c = Clip.fromJson(arr.getJSONObject(i));
                if (c.path != null && new File(c.path).exists()) clips.add(c);
            }
            projStamp = f.lastModified();
        } catch (Exception ignored) {}
    }
}
