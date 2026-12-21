package com.todo.pocket;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;

final class UpdateChecks {
    static final String RELEASES = "https://github.com/fig-tea/ByThen/releases";
    private static final String API = "https://api.github.com/repos/fig-tea/ByThen/releases?per_page=30";
    private static final String ALIAS = "bythen_release_reader_v1";
    private static final Pattern VERSION = Pattern.compile("v?[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}");
    private static final long DAY_MS = 86400000L;
    private final SharedPreferences prefs;

    UpdateChecks(Context context) { prefs = context.getSharedPreferences("bythen_updates", Context.MODE_PRIVATE); }
    boolean configured() { return prefs.contains("credential"); }
    boolean auto() { return prefs.getBoolean("foreground_check", false); }
    void setAuto(boolean value) { prefs.edit().putBoolean("foreground_check", configured() && value).apply(); }
    boolean due() {
        long elapsed = System.currentTimeMillis() - prefs.getLong("last_attempt", 0);
        return configured() && auto() && (elapsed >= DAY_MS || elapsed < 0);
    }

    private static SecretKey key(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey key = (SecretKey) store.getKey(ALIAS, null);
        if (key != null || !create) return key;
        KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build());
        return gen.generateKey();
    }
    synchronized boolean save(String value) {
        if (value == null || !value.trim().matches("github_pat_[A-Za-z0-9_]{20,250}")) return false;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(true));
            String data = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + ":"
                + Base64.encodeToString(cipher.doFinal(value.trim().getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
            return prefs.edit().putString("credential", data).remove("last_attempt").commit();
        } catch (Exception e) { return false; }
    }
    synchronized boolean clear() {
        return prefs.edit().remove("credential").remove("last_attempt").remove("foreground_check").commit();
    }
    private synchronized String read() throws Exception {
        String data = prefs.getString("credential", "");
        if (data.isEmpty()) return "";
        String[] parts = data.split(":", -1);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false),
            new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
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
        String token;
        try { token = read(); }
        catch (Exception e) { return result("access",""); }
        if (token.isEmpty()) return result("unset","");
        prefs.edit().putLong("last_attempt",System.currentTimeMillis()).apply();
        HttpsURLConnection c = null;
        try {
            c = (HttpsURLConnection) new URL(API).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(7000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Authorization","Bearer "+token);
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
