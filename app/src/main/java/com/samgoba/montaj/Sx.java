package com.samgoba.montaj;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/** Shared language, theme and small UI helpers (black / white theme, Arabic / English). */
public final class Sx {
    private Sx() {}

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("sx_prefs", Context.MODE_PRIVATE); }
    static boolean ar(Context c) { return "ar".equals(sp(c).getString("lang", "ar")); }
    static boolean dark(Context c) { return sp(c).getBoolean("dark", true); }
    static void setLang(Context c, String l) { sp(c).edit().putString("lang", l).apply(); }
    static void setDark(Context c, boolean d) { sp(c).edit().putBoolean("dark", d).apply(); }
    static String stamp(Context c) { return sp(c).getString("lang", "ar") + dark(c); }

    static String t(Context c, String arabic, String english) { return ar(c) ? arabic : english; }

    static int bg(Context c) { return dark(c) ? Color.BLACK : Color.WHITE; }
    static int fg(Context c) { return dark(c) ? Color.WHITE : Color.BLACK; }
    static int sub(Context c) { return dark(c) ? 0xFFB0B0B0 : 0xFF555555; }
    static int line(Context c) { return dark(c) ? 0xFF3A3A3A : 0xFFBDBDBD; }

    static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    /** Base page: top bar (title + settings icon) and a scrolling body. */
    public static class Page {
        public final LinearLayout body;
        public final LinearLayout root;
        public ScrollView scroll;
        public Page(final Activity a, String title, boolean settingsIcon, boolean backArrow) {
            a.getWindow().getDecorView().setLayoutDirection(ar(a) ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
            a.getWindow().setStatusBarColor(bg(a));
            a.getWindow().setNavigationBarColor(bg(a));
            if (Build.VERSION.SDK_INT >= 23) {
                int fl = a.getWindow().getDecorView().getSystemUiVisibility();
                if (dark(a)) fl &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR; else fl |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                a.getWindow().getDecorView().setSystemUiVisibility(fl);
            }
            root = new LinearLayout(a);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(bg(a));
            LinearLayout bar = new LinearLayout(a);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setPadding(dp(a, 16), dp(a, 10), dp(a, 8), dp(a, 10));
            if (backArrow) {
                TextView back = text(a, ar(a) ? "→" : "←", 24, true);
                back.setPadding(0, 0, dp(a, 14), 0);
                back.setOnClickListener(v -> a.finish());
                bar.addView(back);
            }
            TextView tt = text(a, title, 22, true);
            bar.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (settingsIcon) {
                ImageView iv = new ImageView(a);
                iv.setImageResource(R.drawable.ic_settings);
                iv.setColorFilter(fg(a));
                iv.setPadding(dp(a, 10), dp(a, 10), dp(a, 10), dp(a, 10));
                iv.setContentDescription(t(a, "الإعدادات", "Settings"));
                iv.setOnClickListener(v -> a.startActivity(new android.content.Intent(a, SettingsActivity.class)));
                bar.addView(iv, new LinearLayout.LayoutParams(dp(a, 48), dp(a, 48)));
            }
            root.addView(bar, new LinearLayout.LayoutParams(-1, -2));
            View ln = new View(a);
            ln.setBackgroundColor(line(a));
            root.addView(ln, new LinearLayout.LayoutParams(-1, dp(a, 1)));
            ScrollView sv = new ScrollView(a);
            scroll = sv;
            body = new LinearLayout(a);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(a, 16), dp(a, 14), dp(a, 16), dp(a, 28));
            sv.addView(body, new ViewGroup.LayoutParams(-1, -2));
            root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
            a.setContentView(root);
        }
    }

    static TextView text(Context c, String s, float sp, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(fg(c));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static TextView note(Context c, String s) {
        TextView t = text(c, s, 13, false);
        t.setTextColor(sub(c));
        return t;
    }

    static TextView header(Context c, String s) {
        TextView t = text(c, s, 16, true);
        t.setPadding(0, dp(c, 18), 0, dp(c, 6));
        return t;
    }

    static Button button(Context c, String label, boolean filled, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(16);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, 10));
        if (filled) {
            g.setColor(fg(c));
            b.setTextColor(bg(c));
        } else {
            g.setColor(bg(c));
            g.setStroke(dp(c, 2), fg(c));
            b.setTextColor(fg(c));
        }
        b.setBackground(g);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(c, 52));
        lp.topMargin = dp(c, 8);
        b.setLayoutParams(lp);
        return b;
    }

    interface OnPick { void on(int index); }

    /** Single-choice list. Returns the group; selected index is read from group tag. */
    static RadioGroup choices(Context c, String[] labels, int selected, final OnPick cb) {
        RadioGroup g = new RadioGroup(c);
        g.setOrientation(RadioGroup.VERTICAL);
        for (int i = 0; i < labels.length; i++) {
            RadioButton r = new RadioButton(c);
            r.setId(1000 + i);
            r.setText(labels[i]);
            r.setTextSize(15);
            r.setTextColor(fg(c));
            r.setButtonTintList(ColorStateList.valueOf(fg(c)));
            r.setPadding(dp(c, 6), dp(c, 8), dp(c, 6), dp(c, 8));
            g.addView(r, new RadioGroup.LayoutParams(-1, -2));
        }
        g.check(1000 + selected);
        g.setTag(selected);
        g.setOnCheckedChangeListener((gr, id) -> {
            gr.setTag(id - 1000);
            if (cb != null) cb.on(id - 1000);
        });
        return g;
    }

    static ProgressBar progress(Context c) {
        ProgressBar p = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        p.setMax(100);
        p.setProgressTintList(ColorStateList.valueOf(fg(c)));
        p.setProgressBackgroundTintList(ColorStateList.valueOf(line(c)));
        p.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(c, 10)));
        return p;
    }

    static void add(LinearLayout parent, View v) {
        if (v.getLayoutParams() == null) v.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        parent.addView(v);
    }

    // ---- files ----
    static String displayName(Context c, Uri u) {
        try (Cursor q = c.getContentResolver().query(u, null, null, null, null)) {
            if (q != null && q.moveToFirst()) {
                int i = q.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0) return q.getString(i);
            }
        } catch (Exception ignored) {}
        return "file";
    }

    static long sizeOf(Context c, Uri u) {
        try (Cursor q = c.getContentResolver().query(u, null, null, null, null)) {
            if (q != null && q.moveToFirst()) {
                int i = q.getColumnIndex(OpenableColumns.SIZE);
                if (i >= 0 && !q.isNull(i)) return q.getLong(i);
            }
        } catch (Exception ignored) {}
        return -1;
    }

    static String mb(long bytes) {
        if (bytes < 0) return "?";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.0f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
    }

    /** Copies a finished file into the public gallery (MediaStore). Returns true on success. */
    static boolean saveToGallery(Context c, File f, String name, String mime, boolean video, String folder) {
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            Uri coll;
            if (Build.VERSION.SDK_INT >= 29) {
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, (video ? "Movies/" : "Pictures/") + folder);
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                coll = video ? MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        : MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            } else {
                File dir = new File(android.os.Environment.getExternalStoragePublicDirectory(
                        video ? android.os.Environment.DIRECTORY_MOVIES : android.os.Environment.DIRECTORY_PICTURES), folder);
                dir.mkdirs();
                v.put(MediaStore.MediaColumns.DATA, new File(dir, name).getAbsolutePath());
                coll = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            }
            Uri out = c.getContentResolver().insert(coll, v);
            if (out == null) return false;
            try (OutputStream os = c.getContentResolver().openOutputStream(out);
                 InputStream is = new FileInputStream(f)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
            }
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues d = new ContentValues();
                d.put(MediaStore.MediaColumns.IS_PENDING, 0);
                c.getContentResolver().update(out, d, null, null);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
