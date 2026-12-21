package com.samgoba.montaj;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;

import com.arthenica.ffmpegkit.FFprobeKit;
import com.arthenica.ffmpegkit.MediaInformation;
import com.arthenica.ffmpegkit.MediaInformationSession;
import com.arthenica.ffmpegkit.StreamInformation;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;

public class Util {

    static String fmt(long ms) {
        long s = ms / 1000;
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.US, "%d:%02d", m, sec);
    }

    static String displayName(Context ctx, Uri uri) {
        String name = null;
        try (Cursor c = ctx.getContentResolver().query(uri, null, null, null, null)) {
            if (c != null) {
                int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0 && c.moveToFirst()) name = c.getString(i);
            }
        } catch (Exception ignored) {}
        return name == null ? "file" : name;
    }

    static String extOf(String name, String def) {
        int i = name.lastIndexOf('.');
        if (i > 0 && i < name.length() - 1 && name.length() - i <= 5) return name.substring(i);
        return def;
    }

    /** Copies a content:// uri into the app cache so ffmpeg can read it. Returns null on failure. */
    static File copyToCache(Context ctx, Uri uri, String prefix, String defExt) {
        try {
            String name = displayName(ctx, uri);
            File out = new File(ctx.getCacheDir(), prefix + "_" + System.currentTimeMillis() + extOf(name, defExt));
            try (InputStream in = ctx.getContentResolver().openInputStream(uri);
                 OutputStream os = new FileOutputStream(out)) {
                byte[] buf = new byte[1024 * 512];
                int r;
                while ((r = in.read(buf)) != -1) os.write(buf, 0, r);
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    static long durationMs(String path) {
        try {
            MediaInformationSession s = FFprobeKit.getMediaInformation(path);
            MediaInformation mi = s.getMediaInformation();
            if (mi == null || mi.getDuration() == null) return 0;
            return (long) (Double.parseDouble(mi.getDuration()) * 1000);
        } catch (Exception e) {
            return 0;
        }
    }

    static boolean hasAudio(String path) {
        try {
            MediaInformationSession s = FFprobeKit.getMediaInformation(path);
            MediaInformation mi = s.getMediaInformation();
            if (mi == null) return false;
            List<StreamInformation> streams = mi.getStreams();
            if (streams == null) return false;
            for (StreamInformation si : streams) {
                if ("audio".equalsIgnoreCase(si.getType())) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    static boolean ensureWritePermission(Activity a) {
        if (Build.VERSION.SDK_INT >= 29) return true;
        if (a.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) return true;
        a.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 77);
        return false;
    }

    /** Saves an output file into Movies/مونتاج (video) or Music/مونتاج (audio). */
    static boolean saveToStore(Context ctx, File file, String mime, String display, boolean isAudio) {
        ContentResolver resolver = ctx.getContentResolver();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, display);
                v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, (isAudio ? Environment.DIRECTORY_MUSIC : Environment.DIRECTORY_MOVIES) + "/مونتاج");
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri col = isAudio
                        ? MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        : MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                Uri item = resolver.insert(col, v);
                if (item == null) return false;
                try (OutputStream os = resolver.openOutputStream(item);
                     FileInputStream in = new FileInputStream(file)) {
                    byte[] buf = new byte[1024 * 512];
                    int r;
                    while ((r = in.read(buf)) != -1) os.write(buf, 0, r);
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                resolver.update(item, done, null, null);
                return true;
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(
                        isAudio ? Environment.DIRECTORY_MUSIC : Environment.DIRECTORY_MOVIES), "مونتاج");
                if (!dir.exists() && !dir.mkdirs()) return false;
                File dst = new File(dir, display);
                try (FileInputStream in = new FileInputStream(file);
                     FileOutputStream os = new FileOutputStream(dst)) {
                    byte[] buf = new byte[1024 * 512];
                    int r;
                    while ((r = in.read(buf)) != -1) os.write(buf, 0, r);
                }
                MediaScannerConnection.scanFile(ctx, new String[]{dst.getAbsolutePath()}, null, null);
                return true;
            }
        } catch (Exception e) {
            return false;
        }
    }

    static void clearCache(Context ctx) {
        File[] fs = ctx.getCacheDir().listFiles();
        if (fs == null) return;
        for (File f : fs) {
            try { f.delete(); } catch (Exception ignored) {}
        }
    }
}
