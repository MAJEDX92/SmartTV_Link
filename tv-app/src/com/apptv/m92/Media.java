package com.apptv.m92;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** مكتبة الوسائط: تصنيف الملفات، مجلداتها، وسجل الملفات المستلمة. */
public final class Media {
    private Media() {}

    public static final String VIDEOS = "Videos", PICTURES = "Pictures", MUSIC = "Music", DOCUMENTS = "Documents", APPS = "Apps";
    public static final String[] CATEGORIES = {VIDEOS, PICTURES, MUSIC, DOCUMENTS, APPS};

    public static File root() { return new File(Environment.getExternalStorageDirectory(), "Download/TV_Inbox"); }
    public static File folder(String cat) { return new File(root(), cat); }

    public static String label(String cat) {
        switch (cat) {
            case VIDEOS: return "الفيديو";
            case PICTURES: return "الصور";
            case MUSIC: return "الموسيقى";
            case APPS: return "التطبيقات";
            default: return "المستندات";
        }
    }

    public static int icon(String cat) {
        switch (cat) {
            case VIDEOS: return R.drawable.ic_video;
            case PICTURES: return R.drawable.ic_image;
            case MUSIC: return R.drawable.ic_music;
            case APPS: return R.drawable.ic_apps;
            default: return R.drawable.ic_doc;
        }
    }

    public static String ext(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.US);
    }

    public static String category(String name) {
        String e = ext(name);
        if (e.matches("jpg|jpeg|png|gif|webp|heic|heif|bmp")) return PICTURES;
        if (e.matches("mp4|mkv|mov|avi|webm|3gp|m4v|ts")) return VIDEOS;
        if (e.matches("mp3|m4a|aac|wav|ogg|flac|opus|amr")) return MUSIC;
        if (e.equals("apk")) return APPS;
        return DOCUMENTS;
    }

    public static boolean isPdf(String name) { return ext(name).equals("pdf"); }

    public static boolean isText(String name) {
        return ext(name).matches("txt|md|json|csv|log|xml|srt|vtt|ini|conf|yml|yaml|html|htm|java|py|js|kt|sh");
    }

    /** الملفات داخل تصنيف، الأحدث أولاً */
    public static List<File> list(String cat) {
        List<File> out = new ArrayList<>();
        File[] files = folder(cat).listFiles();
        if (files != null) for (File f : files) if (f.isFile() && !f.getName().startsWith(".")) out.add(f);
        sortNewest(out);
        return out;
    }

    public static void sortNewest(List<File> files) {
        Collections.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
    }

    public static String size(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.0f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
        return String.format(Locale.US, "%.2f GB", bytes / 1073741824.0);
    }

    // ---------- سجل المستلمة ----------
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("Received", Context.MODE_PRIVATE); }

    /** يسجّل ملفاً وصل للتو ويزيد عدّاد غير المشاهد */
    public static synchronized void recordReceived(Context c, File f) {
        SharedPreferences p = prefs(c);
        String log = p.getString("log", "");
        String entry = f.getAbsolutePath();
        StringBuilder sb = new StringBuilder(entry);
        int n = 1;
        for (String line : log.split("\n")) {
            if (line.isEmpty() || line.equals(entry)) continue;
            if (n++ >= 200) break;
            sb.append('\n').append(line);
        }
        p.edit().putString("log", sb.toString()).putInt("unseen", p.getInt("unseen", 0) + 1).apply();
    }

    public static List<File> received(Context c) {
        List<File> out = new ArrayList<>();
        for (String line : prefs(c).getString("log", "").split("\n")) {
            if (line.isEmpty()) continue;
            File f = new File(line);
            if (f.exists()) out.add(f);
        }
        return out;
    }

    public static int unseen(Context c) { return prefs(c).getInt("unseen", 0); }
    public static void markSeen(Context c) { prefs(c).edit().putInt("unseen", 0).apply(); }
    public static void clearLog(Context c) { prefs(c).edit().clear().apply(); }

    /** يحذف من السجل أي مسار لم يعد موجوداً (مثلاً حُذف الملف يدوياً)، دون المساس بالملفات نفسها */
    public static synchronized void compactReceivedLog(Context c) {
        SharedPreferences p = prefs(c);
        StringBuilder sb = new StringBuilder();
        for (String line : p.getString("log", "").split("\n")) {
            if (line.isEmpty() || !new File(line).exists()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(line);
        }
        p.edit().putString("log", sb.toString()).apply();
    }
}
