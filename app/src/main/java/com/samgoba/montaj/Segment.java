package com.samgoba.montaj;

public class Segment {
    long startMs;
    long endMs;
    float speed = 1f;        // 0.5 .. 2
    float volume = 1f;       // 0 .. 2
    float brightness = 0f;   // -1 .. 1
    float contrast = 1f;     // 0 .. 2
    float saturation = 1f;   // 0 .. 2
    int rotate = 0;          // 0 / 90 / 180 / 270
    boolean fade = false;
    String text = "";
    int textPos = 0;         // index into position list

    Segment(long s, long e) { startMs = s; endMs = e; }

    Segment(Segment o) {
        startMs = o.startMs; endMs = o.endMs;
        speed = o.speed; volume = o.volume;
        brightness = o.brightness; contrast = o.contrast; saturation = o.saturation;
        rotate = o.rotate; fade = o.fade;
        text = o.text; textPos = o.textPos;
    }

    long durationMs() { return endMs - startMs; }

    long effectiveDurationMs() { return (long) (durationMs() / speed); }

    boolean hasFilters() {
        return speed != 1f || volume != 1f || brightness != 0f || contrast != 1f
                || saturation != 1f || rotate != 0 || fade || !text.trim().isEmpty();
    }
}
