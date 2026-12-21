package com.samgoba.montaj;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.StatFs;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class SettingsActivity extends Activity {
    private String stamp;
    private LinearLayout storeBox;

    /** Cache files younger than this are left alone: a render may still be writing them. */
    private static final long KEEP_RECENT_MS = 15L * 60L * 1000L;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    @Override protected void onResume() {
        super.onResume();
        if (!Sx.stamp(this).equals(stamp)) build();
        else refreshStore();
    }

    private void build() {
        stamp = Sx.stamp(this);
        Sx.Page p = new Sx.Page(this, Sx.t(this, "الإعدادات", "Settings"), false, true);
        LinearLayout body = p.body;

        Sx.add(body, Sx.header(this, Sx.t(this, "اللغة", "Language")));
        Sx.add(body, Sx.choices(this, new String[]{"العربية", "English"}, Sx.ar(this) ? 0 : 1, i -> {
            Sx.setLang(this, i == 0 ? "ar" : "en");
            build();
        }));

        Sx.add(body, Sx.header(this, Sx.t(this, "الثيم", "Theme")));
        Sx.add(body, Sx.choices(this, new String[]{
                Sx.t(this, "أسود (خلفية سودا وكتابة بيضا)", "Black (black background, white text)"),
                Sx.t(this, "أبيض (خلفية بيضا وكتابة سودا)", "White (white background, black text)")},
                Sx.dark(this) ? 0 : 1, i -> {
                    Sx.setDark(this, i == 0);
                    build();
                }));

        Sx.add(body, Sx.header(this, Sx.t(this, "المساحة والمخلفات", "Storage and leftovers")));
        storeBox = new LinearLayout(this);
        storeBox.setOrientation(LinearLayout.VERTICAL);
        Sx.add(body, storeBox);
        refreshStore();

        Sx.add(body, Sx.header(this, Sx.t(this, "عن التطبيق", "About")));
        Sx.add(body, Sx.note(this, Sx.t(this,
                "كل المعالجة على الموبايل نفسه. مفيش إنترنت ومفيش حساب. الملفات الأصلية مبتتغيرش، الناتج بيتحفظ كنسخة جديدة.",
                "All processing happens on the phone. No internet, no account. Original files are never changed; results are saved as new copies.")));
    }

    // ------------------------------------------------------------------ storage

    private void refreshStore() {
        if (storeBox == null) return;
        storeBox.removeAllViews();

        final long free = freeBytes();
        final long total = totalBytes();
        final long capModel = dirSize(Captions.base(this));
        final long segModel = Seg.ready(this) ? Seg.modelFile(this).length() : 0;
        final long junk = junkBytes();
        final long project = size(new File(getFilesDir(), "studio_project.json"));
        final long sources = dirSize(new File(getFilesDir(), "src"));
        final long app = apkBytes();

        Sx.add(storeBox, Sx.note(this, Sx.t(this,
                "الفاضي على الموبايل: " + Sx.mb(free) + " من " + Sx.mb(total) + ".",
                "Free on the phone: " + Sx.mb(free) + " of " + Sx.mb(total) + ".")));

        row(Sx.t(this, "نموذج الترجمة التلقائية", "Auto-captions model"), capModel <= 0 ? Sx.t(this, "مش منزّل", "not downloaded") : Sx.mb(capModel));
        row(Sx.t(this, "نموذج إزالة الخلفية", "Background-removal model"), segModel <= 0 ? Sx.t(this, "مش منزّل", "not downloaded") : Sx.mb(segModel));
        row(Sx.t(this, "كاش وملفات مؤقتة", "Cache and temp files"), Sx.mb(junk));
        row(Sx.t(this, "المشروع المحفوظ", "Saved project"), project <= 0 ? Sx.t(this, "مفيش", "none") : Sx.mb(project));
        row(Sx.t(this, "مقاطع ضفتها للمشروع", "Clips you added to the project"), sources <= 0 ? Sx.t(this, "مفيش", "none") : Sx.mb(sources));
        row(Sx.t(this, "التطبيق نفسه", "The app itself"), Sx.mb(app));

        if (junk > 0) {
            Sx.add(storeBox, Sx.button(this, Sx.t(this, "🧹 امسح المخلفات (" + Sx.mb(junk) + ")", "🧹 Clear the leftovers (" + Sx.mb(junk) + ")"), true, v -> confirmJunk()));
        } else {
            Sx.add(storeBox, Sx.note(this, Sx.t(this, "مفيش مخلفات تستاهل المسح دلوقتي.",
                    "No leftovers worth clearing right now.")));
        }

        if (capModel > 0) {
            Sx.add(storeBox, Sx.button(this, Sx.t(this, "احذف نموذج الترجمة (" + Sx.mb(capModel) + ")", "Delete the captions model (" + Sx.mb(capModel) + ")"), false, v -> confirmModel(true, capModel)));
        }
        if (segModel > 0) {
            Sx.add(storeBox, Sx.button(this, Sx.t(this, "احذف نموذج إزالة الخلفية (" + Sx.mb(segModel) + ")", "Delete the background-removal model (" + Sx.mb(segModel) + ")"), false, v -> confirmModel(false, segModel)));
        }

        Sx.add(storeBox, Sx.note(this, Sx.t(this,
                "الحسابات دي من الملفات اللي على الموبايل دلوقتي، مش أرقام ثابتة. زرار المخلفات بيمسح الكاش والملفات المؤقتة بس.",
                "These numbers are read from the files on the phone right now, not fixed. The leftovers button clears cache and temp files only.")));
    }

    private void row(String label, String value) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Sx.dp(this, 6), 0, Sx.dp(this, 6));
        TextView l = Sx.text(this, label, 14, false);
        TextView v = Sx.text(this, value, 14, true);
        v.setTextColor(Sx.sub(this));
        r.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(v);
        storeBox.addView(r);
        View line = new View(this);
        line.setBackgroundColor(Sx.line(this));
        storeBox.addView(line, new LinearLayout.LayoutParams(-1, 1));
    }

    private void confirmJunk() {
        final long junk = junkBytes();
        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "مسح المخلفات", "Clear the leftovers"))
                .setMessage(Sx.t(this,
                        "هيتمسح: الكاش والملفات المؤقتة اللي جوه التطبيق، الأقدم من ربع ساعة. الحجم دلوقتي حوالي " + Sx.mb(junk) + ".\n\n"
                                + "مش هيتمسح خالص: الفيديوهات اللي صدّرتها في المعرض، المشروع المحفوظ، المقاطع اللي ضفتها للمشروع، نماذج الترجمة وإزالة الخلفية.\n\n"
                                + "الملفات الأحدث من ربع ساعة بنسيبها لأن تصدير ممكن يكون شغال عليها دلوقتي.",
                        "Will be removed: cache and temp files inside the app, older than 15 minutes. About " + Sx.mb(junk) + " right now.\n\n"
                                + "Never touched: videos you exported to the gallery, the saved project, clips you added to it, the captions and background-removal models.\n\n"
                                + "Files newer than 15 minutes are left alone because a render may be using them."))
                .setPositiveButton(Sx.t(this, "امسح", "Clear"), (d, w) -> {
                    long freed = clearJunk();
                    Toast.makeText(this, Sx.t(this, "اتمسح " + Sx.mb(freed), "Freed " + Sx.mb(freed)), Toast.LENGTH_LONG).show();
                    refreshStore();
                })
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    private void confirmModel(final boolean captions, final long bytes) {
        String what = captions
                ? Sx.t(this, "نموذج الترجمة التلقائية (" + Sx.mb(bytes) + ")", "the auto-captions model (" + Sx.mb(bytes) + ")")
                : Sx.t(this, "نموذج إزالة الخلفية (" + Sx.mb(bytes) + ")", "the background-removal model (" + Sx.mb(bytes) + ")");
        new AlertDialog.Builder(this)
                .setTitle(Sx.t(this, "حذف النموذج", "Delete the model"))
                .setMessage(Sx.t(this,
                        "هيتشال " + what + " من الموبايل.\n\n"
                                + "النتيجة: الميزة هتطلب تنزيله تاني (نفس الحجم " + Sx.mb(bytes) + ") أول مرة تستخدمها، ومحتاج نت. باقي التطبيق ومشروعك وفيديوهاتك مش هيتأثروا.",
                        "This removes " + what + " from the phone.\n\n"
                                + "Consequence: the feature will ask to download it again (" + Sx.mb(bytes) + ") the next time you use it, and that needs a connection. The rest of the app, your project and your videos are not affected."))
                .setPositiveButton(Sx.t(this, "احذف", "Delete"), (d, w) -> {
                    if (captions) deleteTree(Captions.base(this));
                    else Seg.modelFile(this).delete();
                    Toast.makeText(this, Sx.t(this, "اتحذف. هيتنزّل تاني لما تحتاجه.", "Deleted. It will download again when needed."), Toast.LENGTH_LONG).show();
                    refreshStore();
                })
                .setNegativeButton(Sx.t(this, "إلغاء", "Cancel"), null)
                .show();
    }

    /** Cache files older than the cut-off and not referenced by the saved project. */
    private long junkBytes() {
        Set<String> keep = referencedCacheFiles();
        long sum = 0;
        long now = System.currentTimeMillis();
        File[] fs = getCacheDir().listFiles();
        if (fs == null) return 0;
        for (File f : fs) {
            if (keep.contains(f.getName())) continue;
            if (now - f.lastModified() < KEEP_RECENT_MS) continue;
            sum += size(f);
        }
        return sum;
    }

    private long clearJunk() {
        Set<String> keep = referencedCacheFiles();
        long freed = 0;
        long now = System.currentTimeMillis();
        File[] fs = getCacheDir().listFiles();
        if (fs == null) return 0;
        for (File f : fs) {
            if (keep.contains(f.getName())) continue;
            if (now - f.lastModified() < KEEP_RECENT_MS) continue;
            long s = size(f);
            deleteTree(f);
            freed += s;
        }
        return freed;
    }

    /** Any cache file the saved studio project still points at is kept, whatever its age. */
    private Set<String> referencedCacheFiles() {
        Set<String> keep = new HashSet<>();
        File pj = new File(getFilesDir(), "studio_project.json");
        if (!pj.exists()) return keep;
        String text = "";
        try (FileInputStream in = new FileInputStream(pj)) {
            byte[] buf = new byte[(int) Math.min(pj.length(), 2L * 1024 * 1024)];
            int n = in.read(buf);
            if (n > 0) text = new String(buf, 0, n, "UTF-8");
        } catch (Exception ignored) {}
        File[] fs = getCacheDir().listFiles();
        if (fs == null) return keep;
        for (File f : fs) {
            if (!text.isEmpty() && text.contains(f.getName())) keep.add(f.getName());
        }
        return keep;
    }

    // ------------------------------------------------------------------ sizes

    private long freeBytes() {
        try {
            StatFs s = new StatFs(getFilesDir().getAbsolutePath());
            return s.getAvailableBlocksLong() * s.getBlockSizeLong();
        } catch (Throwable t) {
            return -1;
        }
    }

    private long totalBytes() {
        try {
            StatFs s = new StatFs(getFilesDir().getAbsolutePath());
            return s.getBlockCountLong() * s.getBlockSizeLong();
        } catch (Throwable t) {
            return -1;
        }
    }

    private long apkBytes() {
        try {
            return new File(getPackageManager().getApplicationInfo(getPackageName(), 0).sourceDir).length();
        } catch (Throwable t) {
            return -1;
        }
    }

    private static long size(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        File[] kids = f.listFiles();
        if (kids == null) return 0;
        long s = 0;
        for (File k : kids) s += size(k);
        return s;
    }

    private static long dirSize(File d) { return size(d); }

    private static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.isDirectory() ? f.listFiles() : null;
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }
}
