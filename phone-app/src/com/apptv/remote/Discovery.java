package com.apptv.remote;

import android.app.Activity;
import android.app.AlertDialog;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** يبحث عن تطبيق TV M92 في شبكة Wi-Fi ويحفظ عنوانه. */
public final class Discovery {
    private Discovery() {}

    public interface Found { void chosen(String ip, String name); }

    private static volatile boolean scanning;

    public static void scan(final Activity act, final Found onChosen) {
        if (scanning) return;
        Net.prefs(act); // يجهّز سياق الشبكة
        final List<String> selves = localIps();
        if (selves.isEmpty()) { Net.toast(act, "اتصل بشبكة Wi-Fi أو شغّل نقطة الاتصال أولاً"); return; }
        scanning = true;
        Net.toast(act, "جاري البحث عن التلفاز...");
        new Thread(() -> {
            final List<String[]> found = Collections.synchronizedList(new ArrayList<>());
            ExecutorService ex = Executors.newFixedThreadPool(48);
            java.util.Set<String> prefixes = new java.util.LinkedHashSet<>();
            for (String self : selves) prefixes.add(self.substring(0, self.lastIndexOf('.') + 1));
            for (String prefix : prefixes) for (int i = 1; i < 255; i++) {
                final String ip = prefix + i;
                if (selves.contains(ip)) continue;
                ex.submit(() -> {
                    String name = Net.ping(ip, 700);
                    if (name != null) found.add(new String[]{ip, name});
                });
            }
            ex.shutdown();
            try { ex.awaitTermination(40, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
            act.runOnUiThread(() -> { scanning = false; show(act, found, onChosen); });
        }).start();
    }

    /**
     * إعادة اتصال صامتة: يمسح الشبكة في الخلفية بلا رسائل أو نوافذ، وإن وجد تلفازاً واحداً يحفظ
     * عنوانه الجديد ويعيد الاتصال تلقائياً. يُستدعى عند فتح الريموت إذا فشل العنوان المحفوظ (مثلاً
     * تغيّر IP التلفاز). لا يفعل شيئاً إن لم يجد شيئاً أو وجد أكثر من تلفاز (يترك الاختيار للمستخدم).
     */
    public static void autoReconnect(final Activity act, final Found onChosen) {
        if (scanning) return;
        final List<String> selves = localIps();
        if (selves.isEmpty()) return;
        scanning = true;
        new Thread(() -> {
            final List<String[]> found = Collections.synchronizedList(new ArrayList<>());
            ExecutorService ex = Executors.newFixedThreadPool(48);
            java.util.Set<String> prefixes = new java.util.LinkedHashSet<>();
            for (String self : selves) prefixes.add(self.substring(0, self.lastIndexOf('.') + 1));
            for (String prefix : prefixes) for (int i = 1; i < 255; i++) {
                final String ip = prefix + i;
                if (selves.contains(ip)) continue;
                ex.submit(() -> { String name = Net.ping(ip, 600); if (name != null) found.add(new String[]{ip, name}); });
            }
            ex.shutdown();
            try { ex.awaitTermination(25, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
            act.runOnUiThread(() -> {
                scanning = false;
                if (act.isFinishing()) return;
                if (found.size() == 1) choose(act, found.get(0), onChosen); // تلفاز واحد: اتصال تلقائي
            });
        }).start();
    }

    private static void show(final Activity act, final List<String[]> found, final Found onChosen) {
        if (act.isFinishing()) return;
        if (found.isEmpty()) {
            new AlertDialog.Builder(act).setTitle("لم يتم العثور على التلفاز")
                .setMessage("تأكد أن تطبيق TV M92 مفتوح على التلفاز وأن الجهازين على نفس شبكة Wi-Fi.")
                .setPositiveButton("حسناً", null).show();
            return;
        }
        if (found.size() == 1) { choose(act, found.get(0), onChosen); return; }
        String[] names = new String[found.size()];
        for (int i = 0; i < names.length; i++) names[i] = found.get(i)[1] + "  (" + found.get(i)[0] + ")";
        new AlertDialog.Builder(act).setTitle("اختر التلفاز").setItems(names, (d, w) -> choose(act, found.get(w), onChosen)).show();
    }

    private static void choose(Activity act, String[] tv, Found onChosen) {
        Net.prefs(act).edit().putString("tv_ip", tv[0]).apply();
        Net.toast(act, "تم الاتصال بـ " + tv[1]);
        if (onChosen != null) onChosen.chosen(tv[0], tv[1]);
    }

    /**
     * عناوين الجوال على الشبكات المحلية: Wi-Fi أولاً، ثم نقطة الاتصال إن كان الجوال هو المضيف.
     * نتجاهل بيانات الجوال (rmnet/ccmni) والـ VPN.
     */
    static List<String> localIps() {
        List<String> wifi = new ArrayList<>(), hotspot = new ArrayList<>(), other = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName().toLowerCase();
                if (n.startsWith("rmnet") || n.startsWith("ccmni") || n.startsWith("clat") || n.startsWith("v4-")
                        || n.startsWith("tun") || n.startsWith("ipsec") || n.startsWith("dummy") || n.startsWith("ppp")) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || !Net.isPrivate(a.getHostAddress())) continue;
                    String ip = a.getHostAddress();
                    if (n.startsWith("ap") || n.startsWith("swlan") || n.startsWith("softap") || n.startsWith("rndis") || n.startsWith("bt-pan")) hotspot.add(ip);
                    else if (n.startsWith("wlan") || n.startsWith("eth")) wifi.add(ip);
                    else other.add(ip);
                }
            }
        } catch (Exception ignored) {}
        List<String> all = new ArrayList<>(wifi);
        all.addAll(hotspot);
        all.addAll(other);
        return all.size() > 3 ? all.subList(0, 3) : all;
    }
}
