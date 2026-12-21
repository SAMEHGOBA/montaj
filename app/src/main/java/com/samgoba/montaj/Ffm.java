package com.samgoba.montaj;

import android.os.Handler;
import android.os.Looper;

import com.arthenica.ffmpegkit.FFmpegKit;
import com.arthenica.ffmpegkit.ReturnCode;

public class Ffm {

    public interface Callback {
        void onProgress(int pct);
        void onDone(boolean ok, String logTail);
    }

    private static final Handler H = new Handler(Looper.getMainLooper());

    public static void run(String cmd, long durMs, Callback cb) {
        FFmpegKit.executeAsync(cmd,
                session -> {
                    boolean ok = ReturnCode.isSuccess(session.getReturnCode());
                    String logs = "";
                    try {
                        logs = session.getAllLogsAsString();
                    } catch (Exception ignored) {}
                    if (logs == null) logs = "";
                    if (logs.length() > 500) logs = logs.substring(logs.length() - 500);
                    final boolean okF = ok;
                    final String tail = logs;
                    H.post(() -> cb.onDone(okF, tail));
                },
                log -> {},
                statistics -> {
                    int pct = 0;
                    if (durMs > 0) {
                        long t = (long) statistics.getTime();
                        pct = (int) Math.min(100, Math.max(0, t * 100 / durMs));
                    }
                    final int p = pct;
                    H.post(() -> cb.onProgress(p));
                });
    }
}
