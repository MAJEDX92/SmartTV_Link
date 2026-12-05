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
        final String self = localIp();
        if (self == null) { Net.toast(act, "اتصل بشبكة Wi-Fi أولاً"); return; }
        scanning = true;
        Net.toast(act, "جاري البحث عن التلفاز...");
        final String prefix = self.substring(0, self.lastIndexOf('.') + 1);
        new Thread(() -> {
            final List<String[]> found = Collections.synchronizedList(new ArrayList<>());
            ExecutorService ex = Executors.newFixedThreadPool(48);
            for (int i = 1; i < 255; i++) {
                final String ip = prefix + i;
                if (ip.equals(self)) continue;
                ex.submit(() -> {
                    String name = Net.ping(ip, 700);
                    if (name != null) found.add(new String[]{ip, name});
                });
            }
            ex.shutdown();
            try { ex.awaitTermination(25, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
            act.runOnUiThread(() -> { scanning = false; show(act, found, onChosen); });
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

    static String localIp() {
        String fallback = null;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address)) continue;
                    if (ni.getName().startsWith("wlan")) return a.getHostAddress();
                    if (fallback == null && a.isSiteLocalAddress()) fallback = a.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return fallback;
    }
}
