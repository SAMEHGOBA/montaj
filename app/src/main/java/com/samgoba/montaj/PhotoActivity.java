package com.samgoba.montaj;

import android.app.Activity;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.File;

/** Photo tools: crop, rotate and filters for one still picture, all offline. */
public class PhotoActivity extends Activity {
    private static final int REQ_PICK = 41;

    private String stamp;
    private File src;
    private int imgW = 0, imgH = 0;
    private int rotate = 0, crop = 0;
    private Spinner spLook;
    private TextView status;
    private ImageView preview;
    private String savedName = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    @Override protected void onResume() {
        super.onResume();
        if (!Sx.stamp(this).equals(stamp)) build();
    }

    private void build() {
        stamp = Sx.stamp(this);
        Sx.Page p = new Sx.Page(this, Sx.t(this, "أدوات الصور", "Photo tools"), true, true);
        LinearLayout body = p.body;

        Sx.add(body, Sx.note(this, Sx.t(this,
                "قص ودور وحط فلتر على صورة واحدة. كل حاجة على الموبايل، والصورة الأصلية مبتتغيرش.",
                "Crop, rotate and filter a single picture. Everything runs on the phone and the original is never changed.")));

        Sx.add(body, Sx.button(this, Sx.t(this, "🖼️ اختار صورة", "🖼️ Pick a picture"), true, v -> pick()));

        preview = new ImageView(this);
        preview.setAdjustViewBounds(true);
        preview.setVisibility(View.GONE);
        Sx.add(body, preview);

        Sx.add(body, Sx.header(this, Sx.t(this, "الدوران", "Rotation")));
        Sx.add(body, Sx.choices(this, new String[]{
                Sx.t(this, "بدون", "None"), "90°", "180°", "270°"}, 0, i -> {
            rotate = Filters.ROTATE_VAL[Math.max(0, Math.min(i, 3))];
        }));

        Sx.add(body, Sx.header(this, Sx.t(this, "القص", "Crop")));
        Sx.add(body, Sx.choices(this, new String[]{
                Sx.t(this, "زي ما هي", "Keep as is"),
                "1:1", "4:5", "16:9", "9:16"}, 0, i -> crop = i));

        Sx.add(body, Sx.header(this, Sx.t(this, "الفلتر", "Filter")));
        spLook = new Spinner(this);
        spLook.setAdapter(new android.widget.ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item,
                Sx.ar(this) ? Filters.LOOK_AR : Filters.LOOK_EN));
        Sx.add(body, spLook);

        Sx.add(body, Sx.button(this, Sx.t(this, "💾 احفظ الصورة", "💾 Save the picture"), true, v -> save()));

        status = Sx.note(this, Sx.t(this, "اختار صورة الأول.", "Pick a picture first."));
        Sx.add(body, status);

        Sx.add(body, Sx.note(this, Sx.t(this,
                "بصراحة: القص بيتعمل من نص الصورة بمقاس جاهز، مفيش سحب بإيدك. لو محتاج قص حر قولّي وأضيفه.",
                "Plainly: the crop is a centred crop at a preset ratio, not a drag handle. Tell me if you need free cropping and I will add it.")));
    }

    private void pick() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        startActivityForResult(i, REQ_PICK);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        src = Util.copyToCache(this, data.getData(), "photo", ".jpg");
        if (src == null) {
            status.setText(Sx.t(this, "❌ مش قادر أقرا الصورة", "❌ Could not read that picture"));
            return;
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(src.getAbsolutePath(), o);
        imgW = o.outWidth;
        imgH = o.outHeight;
        if (imgW <= 0 || imgH <= 0) {
            status.setText(Sx.t(this, "❌ الصيغة دي مش مدعومة", "❌ That format is not supported"));
            return;
        }
        status.setText(Sx.t(this, "الصورة: " + imgW + "×" + imgH + ". ظبط اللي عايزه واضغط احفظ.",
                "Picture: " + imgW + "×" + imgH + ". Set what you want and press save."));
        showPreview(src);
    }

    private void showPreview(File f) {
        try {
            preview.setImageBitmap(BitmapFactory.decodeFile(f.getAbsolutePath()));
            preview.setVisibility(View.VISIBLE);
        } catch (Throwable ignored) {}
    }

    private void save() {
        if (src == null || !src.exists()) {
            status.setText(Sx.t(this, "اختار صورة الأول.", "Pick a picture first."));
            return;
        }
        final File out = new File(getCacheDir(), "photo_out_" + System.currentTimeMillis() + ".jpg");
        final String cmd = Tools.photoCmd(src, imgW, imgH, rotate, crop, spLook.getSelectedItemPosition(), out);
        status.setText(Sx.t(this, "بشتغل على الصورة ...", "Working on the picture ..."));
        new Thread(() -> {
            boolean ok = StudioExport.runSync(cmd, 2000, null);
            runOnUiThread(() -> {
                if (!ok || !out.exists() || out.length() < 500) {
                    status.setText(Sx.t(this, "❌ مش قادر أعدّل الصورة. جرّب صورة تانية.",
                            "❌ Could not process the picture. Try another one."));
                    out.delete();
                    return;
                }
                String name = "montaj_photo_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                        .format(new java.util.Date()) + ".jpg";
                boolean saved = Sx.saveToGallery(PhotoActivity.this, out, name, "image/jpeg", false, "Montaj");
                showPreview(out);
                savedName = name;
                status.setText(saved
                        ? Sx.t(this, "✅ اتحفظت في Pictures/Montaj باسم " + name, "✅ Saved to Pictures/Montaj as " + name)
                        : Sx.t(this, "❌ اتصنعت بس مش قادر أحفظها في المعرض", "❌ Made, but could not save it to the gallery"));
            });
        }).start();
    }
}
