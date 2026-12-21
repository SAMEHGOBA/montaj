package com.samgoba.montaj;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Video timeline: thumbnail strip + seconds ruler + draggable trim handles +
 * playhead + pinch zoom + horizontal scroll. Times in ms.
 */
public class TimelineView extends View {

    public interface Listener {
        void onSeek(long ms);
        void onSegmentEdited();
    }

    private Listener listener;
    private long durationMs = 0;
    private List<Segment> segments = new ArrayList<>();
    private int selected = -1;
    private long playheadMs = 0;

    private float pxPerSec = 60f;
    private float scrollX = 0;

    private final Paint rulerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint();
    private final Paint segPaint = new Paint();
    private final Paint segBorder = new Paint();
    private final Paint handlePaint = new Paint();
    private final Paint playPaint = new Paint();
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    private final HashMap<Integer, Bitmap> thumbs = new HashMap<>();
    private final HashSet<Integer> requested = new HashSet<>();
    private ExecutorService ex;
    private MediaMetadataRetriever retriever;
    private final Handler main = new Handler(Looper.getMainLooper());

    private static final int DRAG_NONE = 0, DRAG_PLAY = 1, DRAG_LEFT = 2, DRAG_RIGHT = 3, DRAG_SCROLL = 4;
    private int dragging = DRAG_NONE;
    private float lastX = 0;
    private float focusTimeSec = 0;

    private ScaleGestureDetector scaleDetector;

    public TimelineView(Context ctx) { super(ctx); init(ctx); }
    public TimelineView(Context ctx, AttributeSet a) { super(ctx, a); init(ctx); }

    private void init(Context ctx) {
        rulerPaint.setColor(Color.rgb(30, 32, 36));
        tickPaint.setColor(Color.rgb(120, 124, 130));
        tickPaint.setStrokeWidth(dp(1));
        textPaint.setColor(Color.rgb(200, 204, 210));
        textPaint.setTextSize(dp(11));
        trackPaint.setColor(Color.rgb(22, 24, 28));
        segPaint.setColor(Color.argb(110, 0, 200, 83));
        segBorder.setColor(Color.rgb(0, 230, 100));
        segBorder.setStyle(Paint.Style.STROKE);
        segBorder.setStrokeWidth(dp(2));
        handlePaint.setColor(Color.WHITE);
        playPaint.setColor(Color.rgb(255, 60, 60));
        playPaint.setStrokeWidth(dp(2));

        scaleDetector = new ScaleGestureDetector(ctx, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                float old = pxPerSec;
                float min = durationMs > 0 ? Math.max(2f, getWidth() / (durationMs / 1000f)) : 2f;
                pxPerSec = clamp(pxPerSec * d.getScaleFactor(), min, 1500f);
                scrollX = focusTimeSec * pxPerSec - d.getFocusX();
                clampScroll();
                if ((int) (thumbWpx() / pxPerSec * 10) != (int) (thumbWpx() / old * 10)) clearThumbs();
                invalidate();
                return true;
            }
        });
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    public void setListener(Listener l) { listener = l; }

    public void setVideo(Context ctx, Uri uri, long durMs) {
        durationMs = durMs;
        scrollX = 0;
        pxPerSec = durationMs > 0 ? Math.max(4f, getWidth() > 0 ? getWidth() / Math.min(10f, durationMs / 1000f) : 60f) : 60f;
        clearThumbs();
        try {
            retriever = new MediaMetadataRetriever();
            retriever.setDataSource(ctx, uri);
        } catch (Exception e) {
            retriever = null;
        }
        if (ex == null) ex = Executors.newSingleThreadExecutor();
        invalidate();
    }

    public void setSegments(List<Segment> segs, int sel) {
        segments = segs;
        selected = sel;
        invalidate();
    }

    public void setPlayhead(long ms) {
        playheadMs = Math.max(0, Math.min(ms, durationMs));
        invalidate();
    }

    public long getPlayhead() { return playheadMs; }

    private float rulerH() { return dp(24); }
    private float thumbWpx() { return Math.min(dp(160), (getHeight() - rulerH()) * 1.7f); }

    private void clearThumbs() {
        synchronized (thumbs) { thumbs.clear(); }
        synchronized (requested) { requested.clear(); }
    }

    private void clampScroll() {
        float totalW = durationMs / 1000f * pxPerSec;
        scrollX = Math.max(0, Math.min(scrollX, Math.max(0, totalW - getWidth())));
    }

    private long xToMs(float x) {
        return (long) ((x + scrollX) / pxPerSec * 1000f);
    }

    private float msToX(long ms) {
        return ms / 1000f * pxPerSec - scrollX;
    }

    private static String fmtSec(long sec) {
        return String.format(Locale.US, "%d:%02d", sec / 60, sec % 60);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float rH = rulerH();
        float trackH = h - rH;

        c.drawRect(0, rH, w, h, trackPaint);

        // thumbnails
        if (durationMs > 0 && retriever != null) {
            float tW = thumbWpx();
            float bucketSec = tW / pxPerSec;
            int first = (int) Math.floor(scrollX / tW);
            int last = (int) Math.ceil((scrollX + w) / tW);
            for (int i = first; i <= last; i++) {
                if (i < 0) continue;
                long tMs = (long) (i * bucketSec * 1000f);
                if (tMs >= durationMs) break;
                float x = i * tW - scrollX;
                Bitmap b;
                synchronized (thumbs) { b = thumbs.get(i); }
                if (b != null) {
                    c.drawBitmap(b, null, new android.graphics.RectF(x, rH, x + tW, h), bmpPaint);
                } else {
                    c.drawRect(x, rH, x + tW, h, trackPaint);
                    tickPaint.setStyle(Paint.Style.STROKE);
                    c.drawRect(x, rH, x + tW, h, tickPaint);
                    tickPaint.setStyle(Paint.Style.FILL);
                    requestThumb(i, tMs, (int) tW, (int) trackH);
                }
            }
        }

        // ruler
        c.drawRect(0, 0, w, rH, rulerPaint);
        if (durationMs > 0) {
            long durSec = (durationMs + 999) / 1000;
            long[] steps = {1, 2, 5, 10, 15, 30, 60, 120, 300, 600};
            long step = 600;
            for (long s : steps) {
                if (s * pxPerSec >= dp(50)) { step = s; break; }
            }
            for (long t = 0; t <= durSec; t += step) {
                float x = t * pxPerSec - scrollX;
                if (x < -dp(40) || x > w + dp(40)) continue;
                c.drawLine(x, rH - dp(8), x, rH, tickPaint);
                c.drawText(fmtSec(t), x + dp(3), rH - dp(10), textPaint);
            }
        }

        // segments
        for (int i = 0; i < segments.size(); i++) {
            Segment s = segments.get(i);
            float x0 = msToX(s.startMs), x1 = msToX(s.endMs);
            if (x1 < 0 || x0 > w) continue;
            c.drawRect(x0, rH, x1, h, segPaint);
            c.drawRect(x0, rH, x1, h, segBorder);
            if (i == selected) {
                float hw = dp(8);
                c.drawRect(x0 - hw / 2, rH, x0 + hw / 2, h, handlePaint);
                c.drawRect(x1 - hw / 2, rH, x1 + hw / 2, h, handlePaint);
            }
        }

        // playhead
        float px = msToX(playheadMs);
        if (px >= -dp(6) && px <= w + dp(6)) {
            c.drawLine(px, 0, px, h, playPaint);
            Path tri = new Path();
            tri.moveTo(px - dp(6), 0);
            tri.lineTo(px + dp(6), 0);
            tri.lineTo(px, dp(8));
            tri.close();
            c.drawPath(tri, playPaint);
        }
    }

    private void requestThumb(final int idx, final long tMs, final int tw, final int th) {
        synchronized (requested) {
            if (requested.contains(idx)) return;
            requested.add(idx);
        }
        if (ex == null || retriever == null) return;
        ex.execute(() -> {
            try {
                Bitmap b = retriever.getFrameAtTime(tMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST);
                if (b != null) {
                    Bitmap scaled = Bitmap.createScaledBitmap(b, Math.max(1, tw), Math.max(1, th), true);
                    if (scaled != b) b.recycle();
                    synchronized (thumbs) { thumbs.put(idx, scaled); }
                    main.post(TimelineView.this::invalidate);
                }
            } catch (Exception ignored) {}
        });
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getPointerCount() > 1) {
            focusTimeSec = (scrollX + e.getX()) / pxPerSec;
            dragging = DRAG_NONE;
            scaleDetector.onTouchEvent(e);
            return true;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                float px = e.getX() + scrollX;
                if (selected >= 0 && selected < segments.size()) {
                    Segment s = segments.get(selected);
                    if (Math.abs(px - s.startMs / 1000f * pxPerSec) < dp(16)) { dragging = DRAG_LEFT; return true; }
                    if (Math.abs(px - s.endMs / 1000f * pxPerSec) < dp(16)) { dragging = DRAG_RIGHT; return true; }
                }
                if (e.getY() < rulerH()) {
                    dragging = DRAG_PLAY;
                    setPlayhead(xToMs(e.getX()));
                    if (listener != null) listener.onSeek(playheadMs);
                } else {
                    dragging = DRAG_SCROLL;
                    lastX = e.getX();
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (dragging == DRAG_PLAY) {
                    setPlayhead(xToMs(e.getX()));
                    if (listener != null) listener.onSeek(playheadMs);
                } else if (dragging == DRAG_LEFT || dragging == DRAG_RIGHT) {
                    Segment s = segments.get(selected);
                    long ms = Math.max(0, Math.min(xToMs(e.getX()), durationMs));
                    if (dragging == DRAG_LEFT) s.startMs = Math.min(ms, s.endMs - 100);
                    else s.endMs = Math.max(ms, s.startMs + 100);
                    invalidate();
                    if (listener != null) listener.onSegmentEdited();
                } else if (dragging == DRAG_SCROLL) {
                    scrollX -= (e.getX() - lastX);
                    lastX = e.getX();
                    clampScroll();
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = DRAG_NONE;
                return true;
        }
        return super.onTouchEvent(e);
    }

    private float clamp(float v, float a, float b) { return Math.max(a, Math.min(v, b)); }

    public void release() {
        try { if (retriever != null) retriever.release(); } catch (Exception ignored) {}
        retriever = null;
        if (ex != null) ex.shutdownNow();
        ex = null;
    }
}
