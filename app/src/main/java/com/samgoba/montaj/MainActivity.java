package com.samgoba.montaj;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;

public class MainActivity extends Activity {
    private String stamp;
    @Override protected void onCreate(Bundle b) { super.onCreate(b); build(); }
    @Override protected void onResume() { super.onResume(); if (!Sx.stamp(this).equals(stamp)) build(); }

    private void go(Class<?> c) { startActivity(new Intent(this, c)); }

    private void build() {
        stamp = Sx.stamp(this);
        Sx.Page p = new Sx.Page(this, Sx.t(this, "مونتاج", "Montaj"), true, false);
        LinearLayout b = p.body;
        Sx.add(b, Sx.note(this, Sx.t(this, "استوديو مونتاج: مقاطع كتير على خط واحد، سرعة وحركة وعكس، نصوص وملصقات، أكتر من 80 فلتر وانتقالات، ألوان وHSL، وتصدير لحد 4K أو GIF.",
                "Montage studio: many clips on one timeline, speed and motion and reverse, text and stickers, 80+ filters and transitions, colour and HSL, export up to 4K or GIF.")));
        if (!Captions.available()) {
            Sx.add(b, Sx.note(this, Sx.t(this, "الترجمة التلقائية مش متاحة في النسخة دي من التطبيق (مكتبة ناقصة في البناء). باقي التطبيق شغال عادي.",
                    "Auto captions are not available in this build (a library is missing from the package). The rest of the app works normally.")));
        }
        Sx.add(b, Sx.button(this, Sx.t(this, "🎬 استوديو المونتاج", "🎬 Montage studio"), true, v -> go(StudioActivity.class)));
        Sx.add(b, Sx.button(this, Sx.t(this, "✂️ قص الفيديو (مقاطع منفصلة)", "✂️ Cut video (separate segments)"), true, v -> go(CutActivity.class)));
        Sx.add(b, Sx.button(this, Sx.t(this, "🎙️ تعليق صوتي على فيديو", "🎙️ Voice-over on a video"), false, v -> go(VoiceActivity.class)));
        Sx.add(b, Sx.button(this, Sx.t(this, "🗜️ ضغط الفيديو", "🗜️ Compress video"), false, v -> go(VidMain.class)));
        Sx.add(b, Sx.button(this, Sx.t(this, "🔄 تحويل الصيغة (MP4 / MKV / AVI / WEBM)", "🔄 Convert format (MP4 / MKV / AVI / WEBM)"), false, v -> go(ConvertActivity.class)));
        Sx.add(b, Sx.button(this, Sx.t(this, "🎞️ GIF إلى MP4", "🎞️ GIF to MP4"), false, v -> go(GifActivity.class)));
        Sx.add(b, Sx.button(this, Sx.t(this, "📷 أدوات الصور (قص ودوران وفلتر)", "📷 Photo tools (crop, rotate, filter)"), false, v -> go(PhotoActivity.class)));
        Sx.add(b, Sx.button(this, Sx.t(this, "🎵 فيديو إلى صوت (MP3)", "🎵 Video to audio (MP3)"), false, v -> go(ConvertActivity.class)));
        Sx.add(b, Sx.button(this, Sx.t(this, "🎵 إضافة صوت على فيديو", "🎵 Add audio to video"), false, v -> go(AudioActivity.class)));
        Sx.add(b, Sx.button(this, Sx.t(this, "🖼️ إضافة صورة على فيديو", "🖼️ Add image to video"), false, v -> go(ImageActivity.class)));
        Sx.add(b, Sx.note(this, Sx.t(this, "شاشات القص والصوت والصورة والتحويل لسه بالعربي بس.",
                "The cut, audio, image and convert screens are still Arabic only.")));
    }
}
