package com.samgoba.montaj;

import org.json.JSONArray;
import org.json.JSONObject;

/** One clip on the studio timeline: a source file plus the piece of it we use and how it looks. */
public class Clip {
    String path = "";
    String name = "";
    long startMs = 0, endMs = 0;
    long srcDurMs = 0;
    int srcW = 0, srcH = 0, rotation = 0;
    boolean hasAudio = false;

    float speed = 1f;          // 0.25 .. 4
    boolean reverse = false;
    long freezeMs = 0;         // frozen tail, 0 .. 10000
    int motion = 0;            // 0 none, 1 zoom in, 2 zoom out, 3 pan L>R, 4 pan R>L, 5 pan U>D
    int rotate = 0;            // 0/90/180/270

    int filter = 0;            // index into Filters.NAMES
    int bright = 0;            // -100..100
    int contrast = 100;        // 40..200
    int sat = 100;             // 0..200
    int hue = 0;               // -180..180
    int gamma = 100;           // 50..200
    int rSh = 0, gSh = 0, bSh = 0;   // colour balance, -100..100

    int volume = 100;          // 0..200
    boolean normalizeAudio = false;   // levelled on export (auto enhance)

    String text = "";
    int textPos = 0, textSize = 100, textColor = 0, textFont = 0;

    String sticker = "";       // emoji / short glyph drawn as a sticker
    int stickerPos = 0, stickerSize = 100;

    int shape = 0;             // 0 none, 1 circle, 2 rect, 3 triangle, 4 star, 5 heart, 6 arrow
    int shapePos = 0, shapeSize = 100, shapeColor = 0;

    java.util.List<Captions.Cue> cues;   // speech cues for this clip, not saved to the project file

    int trans = 0;             // transition to the NEXT clip, index into Filters.TRANS
    int transMs = 600;

    Clip() {}

    Clip(String path, String name, long startMs, long endMs) {
        this.path = path; this.name = name;
        this.startMs = startMs; this.endMs = endMs;
    }

    long srcLen() { return Math.max(0, endMs - startMs); }

    /** Length on the timeline after speed and freeze. */
    long effMs() {
        long v = (long) (srcLen() / Math.max(0.25f, speed));
        return Math.max(100, v + freezeMs);
    }

    boolean hasLook() {
        return filter != 0 || bright != 0 || contrast != 100 || sat != 100 || hue != 0
                || gamma != 100 || rSh != 0 || gSh != 0 || bSh != 0;
    }

    boolean hasOverlay() {
        return !text.trim().isEmpty() || !sticker.trim().isEmpty() || shape != 0;
    }

    JSONObject toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("path", path); o.put("name", name);
            o.put("startMs", startMs); o.put("endMs", endMs); o.put("srcDurMs", srcDurMs);
            o.put("srcW", srcW); o.put("srcH", srcH); o.put("rotation", rotation);
            o.put("hasAudio", hasAudio);
            o.put("speed", speed); o.put("reverse", reverse); o.put("freezeMs", freezeMs);
            o.put("motion", motion); o.put("rotate", rotate);
            o.put("filter", filter); o.put("bright", bright); o.put("contrast", contrast);
            o.put("sat", sat); o.put("hue", hue); o.put("gamma", gamma);
            o.put("rSh", rSh); o.put("gSh", gSh); o.put("bSh", bSh);
            o.put("volume", volume); o.put("normalizeAudio", normalizeAudio);
            o.put("text", text); o.put("textPos", textPos); o.put("textSize", textSize);
            o.put("textColor", textColor); o.put("textFont", textFont);
            o.put("sticker", sticker); o.put("stickerPos", stickerPos); o.put("stickerSize", stickerSize);
            o.put("shape", shape); o.put("shapePos", shapePos); o.put("shapeSize", shapeSize); o.put("shapeColor", shapeColor);
            o.put("trans", trans); o.put("transMs", transMs);
            if (cues != null && !cues.isEmpty()) {
                JSONArray a = new JSONArray();
                for (Captions.Cue q : cues) {
                    JSONObject cq = new JSONObject();
                    cq.put("s", q.startMs); cq.put("e", q.endMs); cq.put("t", q.text);
                    a.put(cq);
                }
                o.put("cues", a);
            }
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static Clip fromJson(JSONObject o) {
        Clip c = new Clip();
        c.path = o.optString("path", "");
        c.name = o.optString("name", "");
        c.startMs = o.optLong("startMs"); c.endMs = o.optLong("endMs"); c.srcDurMs = o.optLong("srcDurMs");
        c.srcW = o.optInt("srcW"); c.srcH = o.optInt("srcH"); c.rotation = o.optInt("rotation");
        c.hasAudio = o.optBoolean("hasAudio");
        c.speed = (float) o.optDouble("speed", 1); c.reverse = o.optBoolean("reverse"); c.freezeMs = o.optLong("freezeMs");
        c.motion = o.optInt("motion"); c.rotate = o.optInt("rotate");
        c.filter = o.optInt("filter"); c.bright = o.optInt("bright"); c.contrast = o.optInt("contrast", 100);
        c.sat = o.optInt("sat", 100); c.hue = o.optInt("hue"); c.gamma = o.optInt("gamma", 100);
        c.rSh = o.optInt("rSh"); c.gSh = o.optInt("gSh"); c.bSh = o.optInt("bSh");
        c.volume = o.optInt("volume", 100); c.normalizeAudio = o.optBoolean("normalizeAudio");
        c.text = o.optString("text", ""); c.textPos = o.optInt("textPos"); c.textSize = o.optInt("textSize", 100);
        c.textColor = o.optInt("textColor"); c.textFont = o.optInt("textFont");
        c.sticker = o.optString("sticker", ""); c.stickerPos = o.optInt("stickerPos"); c.stickerSize = o.optInt("stickerSize", 100);
        c.shape = o.optInt("shape"); c.shapePos = o.optInt("shapePos"); c.shapeSize = o.optInt("shapeSize", 100);
        c.shapeColor = o.optInt("shapeColor");
        c.trans = o.optInt("trans"); c.transMs = o.optInt("transMs", 600);
        JSONArray a = o.optJSONArray("cues");
        if (a != null && a.length() > 0) {
            c.cues = new java.util.ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject q = a.optJSONObject(i);
                if (q == null) continue;
                c.cues.add(new Captions.Cue(q.optLong("s"), q.optLong("e"), q.optString("t", "")));
            }
        }
        return c;
    }
}
