package com.todo.pocket;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

final class UpdateChecks {
    static final String REPOSITORY = "https://github.com/fig-tea/ByThen";
    static final String RELEASES = REPOSITORY + "/releases";
    private static final String API = "https://api.github.com/repos/fig-tea/ByThen/releases?per_page=30";
    private static final Pattern VERSION = Pattern.compile("v?[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}");
    private static final long DAY_MS = 86400000L;
    private final SharedPreferences prefs;

    UpdateChecks(Context context) {
        prefs = context.getSharedPreferences("bythen_updates", Context.MODE_PRIVATE);
        // Public release checks never read or transmit the old private-repo credential.
        if (prefs.contains("credential")) prefs.edit().remove("credential").apply();
    }
    boolean auto() { return prefs.getBoolean("foreground_check", false); }
    void setAuto(boolean value) { prefs.edit().putBoolean("foreground_check", value).apply(); }
    boolean due() {
        long elapsed = System.currentTimeMillis() - prefs.getLong("last_attempt", 0);
        return auto() && (elapsed >= DAY_MS || elapsed < 0);
    }

    static int compare(String a, String b) {
        String[] x = a.replaceFirst("^v", "").split("\\."), y = b.replaceFirst("^v", "").split("\\.");
        for (int i=0; i<3; i++) {
            int cmp = Integer.compare(Integer.parseInt(x[i]), Integer.parseInt(y[i]));
            if (cmp != 0) return cmp;
        }
        return 0;
    }
    static String bestVersion(JSONArray releases) {
        String best = "";
        for (int i=0; i<releases.length(); i++) {
            JSONObject release = releases.optJSONObject(i);
            if (release == null || release.optBoolean("draft")) continue;
            String tag = release.optString("tag_name");
            if (!VERSION.matcher(tag).matches()) continue;
            JSONArray assets = release.optJSONArray("assets");
            if (assets == null) continue;
            for (int j=0; j<assets.length(); j++) {
                JSONObject asset = assets.optJSONObject(j);
                if (asset == null || !"uploaded".equals(asset.optString("state")) || asset.optLong("size")<=0
                    || !asset.optString("name").toLowerCase(Locale.ROOT).endsWith(".apk")) continue;
                if (best.isEmpty() || compare(tag, best)>0) best=tag;
                break;
            }
        }
        return best.replaceFirst("^v", "");
    }
    private static JSONObject result(String state, String version) {
        JSONObject o = new JSONObject();
        try { o.put("state", state).put("version",version); } catch (Exception ignored) {}
        return o;
    }
    JSONObject check(String current) {
        prefs.edit().putLong("last_attempt",System.currentTimeMillis()).apply();
        HttpsURLConnection c = null;
        try {
            c = (HttpsURLConnection) new URL(API).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(7000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Accept","application/vnd.github+json");
            c.setRequestProperty("User-Agent","ByThen-Android");
            int status = c.getResponseCode();
            if (status == 429 || (status == 403 && ("0".equals(c.getHeaderField("X-RateLimit-Remaining"))
                || c.getHeaderField("Retry-After") != null))) return result("limited","");
            if (status == 401 || status == 403 || status == 404) return result("access","");
            if (status != 200) return result("network","");
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                long deadline = android.os.SystemClock.elapsedRealtime()+15000;
                int total = 0;
                for (int n; (n=in.read(buffer))!=-1;) {
                    total+=n;
                    if (total>2*1024*1024 || android.os.SystemClock.elapsedRealtime()>deadline) return result("network","");
                    out.write(buffer,0,n);
                }
                String best = bestVersion(new JSONArray(new String(out.toByteArray(),StandardCharsets.UTF_8)));
                if (best.isEmpty()) return result("empty","");
                if (!VERSION.matcher(current).matches()) return result("uncompared",best);
                return result(compare(best,current)>0?"available":"current",best);
            }
        } catch (Exception e) { return result("network",""); }
        finally { if (c!=null) c.disconnect(); }
    }
}
