package com.apptv.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.net.URLEncoder;

/** أداة الاتصال بالتلفاز: ترسل رمز الاقتران، تغلق الاتصال دائماً، وتُظهر رسالة عند الفشل. */
public final class Net {
    private Net() {}

    public interface Result { void done(String body); }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean pinDialogShown = false;

    private static volatile Context app;

    public static SharedPreferences prefs(Context c) {
        if (app == null) app = c.getApplicationContext();
        return c.getSharedPreferences("Settings", Context.MODE_PRIVATE);
    }

    // ================= العمل بدون إنترنت =================
    // إذا كانت شبكة Wi-Fi بلا إنترنت، أندرويد قد يرسل اتصالات التطبيق عبر بيانات الجوال فلا يصل للتلفاز.
    // لذلك نوجّه أي اتصال بعنوان داخل شبكة الـ Wi-Fi إلى الـ Wi-Fi مباشرة.

    /** شبكة الـ Wi-Fi التي يقع العنوان داخلها، أو null (مثل نقطة اتصال الجوال نفسه أو الإنترنت) */
    static android.net.Network lanNetwork(String host) {
        Context c = app;
        if (c == null || android.os.Build.VERSION.SDK_INT < 23 || !isPrivate(host)) return null;
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            byte[] target = java.net.InetAddress.getByName(host).getAddress();
            for (android.net.Network n : cm.getAllNetworks()) {
                android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc == null || !nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) continue;
                android.net.LinkProperties lp = cm.getLinkProperties(n);
                if (lp == null) continue;
                for (android.net.LinkAddress la : lp.getLinkAddresses()) {
                    byte[] mine = la.getAddress().getAddress();
                    if (mine.length == 4 && sameSubnet(mine, target, la.getPrefixLength())) return n;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static boolean sameSubnet(byte[] a, byte[] b, int prefix) {
        for (int i = 0; i < 4; i++) {
            int bits = Math.max(0, Math.min(8, prefix - i * 8));
            int mask = bits == 0 ? 0 : (0xFF << (8 - bits)) & 0xFF;
            if ((a[i] & mask) != (b[i] & mask)) return false;
        }
        return true;
    }

    /** عناوين الشبكات المنزلية فقط (وليس Tailscale أو الإنترنت) */
    static boolean isPrivate(String host) {
        if (!host.matches("\\d+\\.\\d+\\.\\d+\\.\\d+")) return false;
        String[] p = host.split("\\.");
        int a = Integer.parseInt(p[0]), b = Integer.parseInt(p[1]);
        return a == 10 || (a == 192 && b == 168) || (a == 172 && b >= 16 && b <= 31);
    }

    /** يفتح الاتصال عبر الـ Wi-Fi إن كان العنوان داخله */
    static HttpURLConnection connect(String url) throws Exception {
        URL u = new URL(url);
        android.net.Network n = lanNetwork(u.getHost());
        return (HttpURLConnection) (n != null ? n.openConnection(u) : u.openConnection());
    }
    /** عنوان التلفاز داخل المنزل (Wi-Fi) */
    public static String ip(Context c) { return prefs(c).getString("tv_ip", "").trim(); }
    /** عنوان التلفاز من خارج المنزل (Tailscale) */
    public static String remote(Context c) { return prefs(c).getString("tv_remote", "").trim(); }
    public static String pin(Context c) { return prefs(c).getString("pin", ""); }

    /** العنوان المستخدم الآن: المنزل إن كان متاحاً، وإلا من الخارج */
    public static final String RELAY = "relay";

    public static String active(Context c) {
        String a = prefs(c).getString("active_ip", "");
        if (a.equals(RELAY) && Relay.configured(c)) return RELAY;
        return a.isEmpty() || (!a.equals(ip(c)) && !a.equals(remote(c))) ? (ip(c).isEmpty() ? remote(c) : ip(c)) : a;
    }
    public static boolean viaRelay(Context c) { return RELAY.equals(active(c)); }
    public static boolean isRemote(Context c) {
        return viaRelay(c) || (!remote(c).isEmpty() && active(c).equals(remote(c)) && !remote(c).equals(ip(c)));
    }
    public static boolean configured(Context c) { return !ip(c).isEmpty() || !remote(c).isEmpty() || Relay.configured(c); }
    public static String base(Context c) {
        if (viaRelay(c)) { Relay.ensureProxy(c); return "http://127.0.0.1:" + Relay.PORT + "/"; }
        return "http://" + active(c) + ":8080/";
    }

    /** يختار تلقائياً: Wi-Fi المنزل أولاً ثم الوصول من الخارج. يعيد [العنوان، اسم التلفاز] أو null */
    public static String[] resolve(Context c) {
        String home = ip(c), out = remote(c);
        String name = home.isEmpty() ? null : ping(home, 1200);
        if (name != null) { prefs(c).edit().putString("active_ip", home).apply(); return new String[]{home, name}; }
        name = out.isEmpty() ? null : ping(out, 3500);
        if (name != null) { prefs(c).edit().putString("active_ip", out).apply(); return new String[]{out, name}; }
        // عبر الإنترنت (مدمج في التطبيق)
        if (Relay.configured(c)) {
            Relay.ensureProxy(c);
            name = ping("127.0.0.1", Relay.PORT, 15000);
            if (name != null) { prefs(c).edit().putString("active_ip", RELAY).apply(); return new String[]{RELAY, name}; }
        }
        return null;
    }

    public static String q(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    public static HttpURLConnection open(Context c, String url) throws Exception {
        HttpURLConnection con = connect(url);
        con.setConnectTimeout(3000);
        con.setReadTimeout(8000);
        con.setRequestProperty("X-Pin", pin(c));
        con.setRequestProperty("X-Device", deviceId(c));
        con.setRequestProperty("X-Device-Name", q(android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL));
        return con;
    }

    /** معرّف ثابت لهذا الجوال (يوافق عليه التلفاز مرة واحدة) */
    public static String deviceId(Context c) {
        String id = prefs(c).getString("device_id", null);
        if (id == null) { id = java.util.UUID.randomUUID().toString(); prefs(c).edit().putString("device_id", id).apply(); }
        return id;
    }

    /** رسالة 403: بانتظار الموافقة على التلفاز */
    public static void approval(Context c) {
        toast(c, "بانتظار موافقتك على التلفاز · اضغط «سماح» بالريموت");
    }

    /** طلب GET؛ يستدعي onOk على خيط الواجهة عند النجاح. */
    public static void get(final Activity act, final String url, final Result onOk) {
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = open(act, url);
                final int code = c.getResponseCode();
                if (code == 401) { askPin(act); return; }
                if (code == 403) { approval(act); return; }
                final String body = code == 200 ? readAll(c.getInputStream()) : null;
                act.runOnUiThread(() -> {
                    if (body != null) { if (onOk != null) onOk.done(body); }
                    else toast(act, "التلفاز رد بخطأ " + code);
                });
            } catch (Exception e) {
                fail(act);
            } finally {
                if (c != null) c.disconnect();
            }
        }).start();
    }

    /** إرسال صامت (للماوس والأوامر السريعة) */
    public static void send(final Context ctx, final String url) {
        new Thread(() -> {
            HttpURLConnection c = null;
            try { c = open(ctx, url); c.getResponseCode(); } catch (Exception ignored) {
            } finally { if (c != null) c.disconnect(); }
        }).start();
    }

    /** إرسال من خارج الواجهة (مثل المشاركة) مع رسالة نتيجة. */
    public static void fire(final Context ctx, final String url, final String okMsg) {
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = open(app, url);
                int code = c.getResponseCode();
                toast(app, code == 200 ? okMsg : code == 401 ? "رمز الاقتران غير صحيح. افتح Remote M92 وأدخله"
                        : code == 403 ? "بانتظار موافقتك على التلفاز" : "فشل الإرسال (" + code + ")");
            } catch (Exception e) {
                toast(app, "تعذر الاتصال بالتلفاز");
            } finally { if (c != null) c.disconnect(); }
        }).start();
    }

    /** فحص سريع: يعيد اسم التلفاز إن كان تطبيق TV_M92 يعمل على هذا العنوان. */
    public static String ping(String ip, int timeout) { return ping(ip, 8080, timeout); }

    public static String ping(String ip, int port, int timeout) {
        HttpURLConnection c = null;
        try {
            android.net.Network n = lanNetwork(ip);
            Socket s = n != null ? n.getSocketFactory().createSocket() : new Socket();
            s.connect(new InetSocketAddress(ip, port), Math.min(timeout, 3000));
            s.close();
            c = connect("http://" + ip + ":" + port + "/ping");
            c.setConnectTimeout(timeout); c.setReadTimeout(timeout * 2);
            if (c.getResponseCode() != 200) return null;
            String body = readAll(c.getInputStream()).trim();
            return body.startsWith("TV_M92") ? (body.contains("|") ? body.substring(body.indexOf('|') + 1) : "TV") : null;
        } catch (Exception e) {
            return null;
        } finally { if (c != null) c.disconnect(); }
    }

    public static void askPin(final Activity act) {
        act.runOnUiThread(() -> {
            if (act.isFinishing() || pinDialogShown) { toast(act, "رمز الاقتران مطلوب"); return; }
            pinDialogShown = true;
            final EditText in = new EditText(act);
            in.setInputType(InputType.TYPE_CLASS_NUMBER);
            in.setHint("مثال: 4821");
            in.setText(pin(act));
            new AlertDialog.Builder(act)
                .setTitle("رمز الاقتران")
                .setMessage("أدخل الرمز الظاهر على شاشة تطبيق التلفاز")
                .setView(in)
                .setPositiveButton("حفظ", (d, w) -> {
                    prefs(act).edit().putString("pin", in.getText().toString().trim()).apply();
                    toast(act, "تم حفظ الرمز، أعد المحاولة");
                })
                .setNegativeButton("إلغاء", null)
                .setOnDismissListener(d -> pinDialogShown = false)
                .show();
        });
    }

    /** يفتح نتائج بحث يوتيوب على التلفاز (يفتحها تطبيق YouTube للتلفاز) */
    public static void youtube(final Activity act, String query) {
        if (query == null || query.trim().isEmpty()) return;
        get(act, base(act) + "open?url=" + q("https://www.youtube.com/results?search_query=" + q(query.trim())),
            body -> toast(act, "يبحث الآن في يوتيوب على التلفاز"));
    }

    public static void fail(Activity act) {
        toast(act, "تعذر الاتصال بالتلفاز. تأكد من الـ IP وأن التطبيق يعمل");
    }

    public static void toast(final Context c, final String m) {
        MAIN.post(() -> Toast.makeText(c.getApplicationContext(), m, Toast.LENGTH_SHORT).show());
    }

    public static String readAll(InputStream is) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[8192]; int r;
        while ((r = is.read(b)) != -1) bo.write(b, 0, r);
        is.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    public static byte[] readBytes(InputStream is) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[8192]; int r;
        while ((r = is.read(b)) != -1) bo.write(b, 0, r);
        is.close();
        return bo.toByteArray();
    }
}
