package com.samgoba.montaj;

import android.app.Activity;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Edits the caption lines of one clip: text, timing, delete, merge. Every change is written to the project file. */
public class CaptionEditActivity extends Activity {
    private String stamp;
    private int clipIdx = 0;
    private final List<Clip> clips = new ArrayList<>();
    private LinearLayout list;
    private TextView status;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        clipIdx = getIntent().getIntExtra("clip", 0);
        load();
        build();
    }

    @Override protected void onResume() {
        super.onResume();
        if (!Sx.stamp(this).equals(stamp)) {
            build();
        } else {
            // returning from background: the file is the truth
            load();
            render();
        }
    }

    @Override protected void onPause() {
        super.onPause();
        save();
    }

    private File projFile() { return new File(getFilesDir(), "studio_project.json"); }

    private void load() {
        clips.clear();
        try {
            File f = projFile();
            if (!f.exists()) return;
            byte[] buf = new byte[(int) f.length()];
            try (FileInputStream in = new FileInputStream(f)) {
                int n = in.read(buf);
                if (n <= 0) return;
            }
            JSONArray arr = new JSONArray(new String(buf, "UTF-8"));
            for (int i = 0; i < arr.length(); i++) clips.add(Clip.fromJson(arr.getJSONObject(i)));
        } catch (Exception ignored) {}
    }

    private void save() {
        try {
            JSONArray arr = new JSONArray();
            for (Clip c : clips) arr.put(c.toJson());
            try (FileOutputStream os = new FileOutputStream(projFile())) {
                os.write(arr.toString().getBytes("UTF-8"));
            }
        } catch (Exception ignored) {}
    }

    private Clip clip() {
        if (clipIdx < 0 || clipIdx >= clips.size()) return null;
        return clips.get(clipIdx);
    }

    private void build() {
        stamp = Sx.stamp(this);
        Sx.Page p = new Sx.Page(this, Sx.t(this, "تعديل الترجمة", "Edit the captions"), true, true);
        LinearLayout body = p.body;

        Sx.add(body, Sx.note(this, Sx.t(this,
                "عدّل الكلام، زوّد أو قلّل بداية ونهاية كل سطر، امسح سطر، أو ادمج سطرين. كل تعديل بيتحفظ في المشروع على طول، وهيتحرق على الفيديو وقت التصدير.",
                "Edit the text, nudge each line's start and end, delete a line, or merge two lines. Every change is saved to the project straight away and is burned into the video on export.")));

        status = Sx.note(this, "");
        Sx.add(body, status);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        Sx.add(body, list);

        Sx.add(body, Sx.button(this, Sx.t(this, "↩️ رجوع للاستوديو", "↩️ Back to the studio"), false, v -> finish()));

        render();
    }

    private void render() {
        if (list == null) return;
        list.removeAllViews();
        Clip c = clip();
        if (c == null || c.cues == null || c.cues.isEmpty()) {
            status.setText(Sx.t(this, "مفيش سطور ترجمة للمقطع ده.", "This clip has no caption lines."));
            return;
        }
        status.setText(Sx.t(this, c.cues.size() + " سطر. المقطع " + (clipIdx + 1) + ".",
                c.cues.size() + " lines. Clip " + (clipIdx + 1) + "."));

        for (int i = 0; i < c.cues.size(); i++) {
            final int idx = i;
            final Captions.Cue q = c.cues.get(i);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, Sx.dp(this, 8), 0, Sx.dp(this, 8));

            TextView head = Sx.text(this, (i + 1) + ".  " + Util.fmt(q.startMs) + "  →  " + Util.fmt(q.endMs), 13, true);
            row.addView(head);

            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.addView(tiny("بداية -0.1", v -> nudgeStart(idx, -100)));
            bar.addView(tiny("بداية +0.1", v -> nudgeStart(idx, 100)));
            bar.addView(tiny("نهاية -0.1", v -> nudgeEnd(idx, -100)));
            bar.addView(tiny("نهاية +0.1", v -> nudgeEnd(idx, 100)));
            row.addView(bar);

            EditText et = new EditText(this);
            et.setText(q.text == null ? "" : q.text);
            et.setTextColor(Sx.fg(this));
            et.setTextSize(15);
            et.setPadding(Sx.dp(this, 8), Sx.dp(this, 6), Sx.dp(this, 8), Sx.dp(this, 6));
            et.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void afterTextChanged(Editable s) {
                    Captions.Cue cur = cue(idx);
                    if (cur == null) return;
                    cur.text = s.toString();
                    save();
                }
            });
            row.addView(et);

            LinearLayout bar2 = new LinearLayout(this);
            bar2.setOrientation(LinearLayout.HORIZONTAL);
            bar2.setGravity(Gravity.CENTER_VERTICAL);
            bar2.addView(tiny("🗑️ امسح", v -> deleteLine(idx)));
            if (i < c.cues.size() - 1) bar2.addView(tiny("🔗 ادمج مع اللي بعده", v -> mergeNext(idx)));
            row.addView(bar2);

            View line = new View(this);
            line.setBackgroundColor(Sx.line(this));
            row.addView(line, new LinearLayout.LayoutParams(-1, 1));
            list.addView(row);
        }
    }

    private Captions.Cue cue(int idx) {
        Clip c = clip();
        if (c == null || c.cues == null || idx < 0 || idx >= c.cues.size()) return null;
        return c.cues.get(idx);
    }

    private void nudgeStart(int idx, long delta) {
        Captions.Cue q = cue(idx);
        if (q == null) return;
        long v = Math.max(0, q.startMs + delta);
        q.startMs = Math.min(v, Math.max(0, q.endMs - 200));
        save();
        render();
    }

    private void nudgeEnd(int idx, long delta) {
        Captions.Cue q = cue(idx);
        if (q == null) return;
        Clip c = clip();
        long max = c == null ? Long.MAX_VALUE : Math.max(0, c.srcLen());
        long v = q.endMs + delta;
        if (max > 0) v = Math.min(v, max);
        q.endMs = Math.max(v, q.startMs + 200);
        save();
        render();
    }

    private void deleteLine(int idx) {
        Clip c = clip();
        if (c == null || c.cues == null || idx < 0 || idx >= c.cues.size()) return;
        c.cues.remove(idx);
        save();
        render();
    }

    private void mergeNext(int idx) {
        Clip c = clip();
        if (c == null || c.cues == null || idx < 0 || idx + 1 >= c.cues.size()) return;
        Captions.Cue a = c.cues.get(idx), b = c.cues.get(idx + 1);
        String t = ((a.text == null ? "" : a.text.trim()) + " " + (b.text == null ? "" : b.text.trim())).trim();
        a.text = t;
        a.endMs = b.endMs;
        c.cues.remove(idx + 1);
        save();
        render();
    }

    private Button tiny(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(11);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(Sx.dp(this, 6), 0, Sx.dp(this, 6), 0);
        b.setBackgroundColor(0x00000000);
        b.setTextColor(Sx.fg(this));
        b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(-2, Sx.dp(this, 36)));
        return b;
    }
}
