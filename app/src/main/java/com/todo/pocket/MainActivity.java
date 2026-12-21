package com.todo.pocket;
import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.io.ByteArrayInputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class MainActivity extends Activity {
    static final String QUICK_ADD = "com.todo.pocket.ADD";
    static final String OPEN_TASK = "com.todo.pocket.OPEN_TASK";
    private static final String PAGE = "file:///android_asset/index.html";
    static final String KEY = "preview_groups_v1";
    private WebView web;
    private UpdateChecks updates;
    private final java.util.concurrent.atomic.AtomicBoolean checkRunning = new java.util.concurrent.atomic.AtomicBoolean();
    private String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(),0).versionName; }
        catch (PackageManager.NameNotFoundException e) { return ""; }
    }
    private void checkUpdate(boolean foregroundAuto) {
        if (updates==null || (foregroundAuto && !updates.due()) ||
            !checkRunning.compareAndSet(false,true)) return;
        final String installed=versionName();
        new Thread(()->{
            JSONObject response=updates.check(installed);
            runOnUiThread(()->{
                checkRunning.set(false);
                if (ready && web!=null) web.evaluateJavascript("window.todoUpdateResult?.("+response+")",null);
            });
        },"bythen-update-check").start();
    }
    private boolean ready;
    private Intent pending;
    private boolean awaitingReminderPermission, closeAfterPermission;
    boolean isWidgetAdd(){return false;}
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (p,key)->{
        if (("items".equals(key) || KEY.equals(key)) && ready && web != null)
            runOnUiThread(()->{ if(ready&&web!=null)web.evaluateJavascript("window.todoSync?.()",null); });
    };
    static String format(long date,String pattern) {
        return new SimpleDateFormat(pattern,Locale.getDefault()).format(new Date(date));
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        pending = state==null?getIntent():null;
        if(!isWidgetAdd()){updateBars();updates=new UpdateChecks(this);}
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setAllowFileAccessFromFileURLs(false);
        web.getSettings().setAllowUniversalAccessFromFileURLs(false);
        web.getSettings().setBlockNetworkLoads(true);
        web.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
        web.getSettings().setSupportMultipleWindows(false);
        web.addJavascriptInterface(new Bridge(),"TodoNative");
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r) {return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r) {
                String u=r.getUrl().toString();
                if(PAGE.equals(u)||u.matches("file:///android_asset/NotoSC-(Regular|Bold)\\.woff"))return null;
                return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
            @Override public void onPageFinished(WebView v,String url) {
                if(PAGE.equals(url)){ready=true;dispatch();checkUpdate(true);}
            }
        });
        web.setBackgroundColor(isWidgetAdd()?Color.TRANSPARENT:Color.parseColor("blue".equals(TaskStore.prefs(this).getString("preview_skin","mint"))?"#EDF1F8":"#FCFDFA"));
        setContentView(web);
        TaskStore.prefs(this).registerOnSharedPreferenceChangeListener(listener);
        web.loadUrl(PAGE);
    }
    @Override protected void onNewIntent(Intent i) {super.onNewIntent(i);setIntent(i);pending=i;dispatch();}
    @Override protected void onResume(){
        super.onResume();
        if(ready&&web!=null){web.evaluateJavascript("window.todoSync?.()",null);checkUpdate(true);}
    }
    @Override public void onBackPressed(){
        if(!ready||web==null){super.onBackPressed();return;}
        web.evaluateJavascript("window.todoBack?.()===true",v->{if(!"true".equals(v)) finish();});
    }
    @Override protected void onDestroy(){
        TaskStore.prefs(this).unregisterOnSharedPreferenceChangeListener(listener);
        ready=false;
        if(web!=null){web.removeJavascriptInterface("TodoNative");web.destroy();web=null;}
        super.onDestroy();
    }
    private void dispatch(){
        if(!ready||pending==null)return;
        Intent i=pending;pending=null;
        if(QUICK_ADD.equals(i.getAction()))web.evaluateJavascript("window.todoQuickAdd?.()",null);
        if(OPEN_TASK.equals(i.getAction())){
            String id=i.getStringExtra("id");
            if(id!=null)web.evaluateJavascript("window.todoOpen?.("+JSONObject.quote(id)+")",null);
        }
    }
    private void updateBars(){
        boolean blue="blue".equals(TaskStore.prefs(this).getString("preview_skin","mint"));
        int bg=Color.parseColor(blue?"#EDF1F8":"#FCFDFA");
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
            (Build.VERSION.SDK_INT>=26?View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0));
    }
    static String readTasks(Context context){
            try {
                SharedPreferences p=TaskStore.prefs(context);
                java.util.LinkedHashMap<String,JSONObject> records=new java.util.LinkedHashMap<>();
                for(TaskStore.Task t:TaskStore.read(context))
                    records.put(t.id,new JSONObject().put("id",t.id).put("title",t.title)
                        .put("done",t.done).put("due",t.deadline).put("remind",t.reminder));
                if(p.contains(KEY)){
                    JSONArray groups=new JSONArray(p.getString(KEY,"[]"));
                    for(int n=0;n<groups.length();n++){
                        JSONObject g=groups.getJSONObject(n);records.put(g.getString("id"),g);
                    }
                }else{
                    for(StageStore.Group old:StageStore.read(context)){
                        JSONArray steps=new JSONArray();
                        for(StageStore.Step st:old.steps)steps.put(new JSONObject().put("title",st.title)
                            .put("due",st.due).put("done",st.done).put("weight",st.weight/100.0));
                        records.put(old.id,new JSONObject().put("id",old.id).put("title",old.title)
                            .put("manual",old.manual).put("steps",steps));
                    }
                }
                JSONArray ordered=new JSONArray(), ids=new JSONArray(p.getString("preview_order","[]"));
                for(int n=0;n<ids.length();n++){
                    JSONObject g=records.remove(ids.optString(n));if(g!=null)ordered.put(g);
                }
                for(JSONObject left:records.values())ordered.put(left);
                return ordered.toString();
            }catch(JSONException e){return "[]";}
        }
    private final class Bridge {
        @JavascriptInterface public String updateVersion(){return updates==null?"":versionName();}
        @JavascriptInterface public boolean updateConfigured(){return updates!=null&&updates.configured();}
        @JavascriptInterface public boolean updateAuto(){return updates!=null&&updates.auto();}
        @JavascriptInterface public void setUpdateAuto(boolean enabled){if(updates!=null)updates.setAuto(enabled);}
        @JavascriptInterface public boolean saveUpdateAccess(String value){return updates!=null&&!checkRunning.get()&&updates.save(value);}
        @JavascriptInterface public boolean clearUpdateAccess(){return updates!=null&&!checkRunning.get()&&updates.clear();}
        @JavascriptInterface public void checkForUpdate(){checkUpdate(false);}
        @JavascriptInterface public boolean updateChecking(){return checkRunning.get();}
        @JavascriptInterface public void openReleasePage(){
            if(updates==null)return;
            runOnUiThread(()->{
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(UpdateChecks.RELEASES))
                        .addCategory(Intent.CATEGORY_BROWSABLE));
                } catch(android.content.ActivityNotFoundException e) {
                    if(ready&&web!=null)web.evaluateJavascript("window.todoUpdateResult?.({state:'browser'})",null);
                }
            });
        }
        @JavascriptInterface public boolean widgetAdd(){return isWidgetAdd();}
        @JavascriptInterface public void closeWidgetAdd(){
            if(!isWidgetAdd())return;
            runOnUiThread(()->{
                if(awaitingReminderPermission)closeAfterPermission=true;
                else finish();
            });
        }
        @JavascriptInterface public String language(){return Locale.getDefault().toLanguageTag();}
        @JavascriptInterface public String skin(){return TaskStore.prefs(MainActivity.this).getString("preview_skin","mint");}
        @JavascriptInterface public void setSkin(String skin){
            if (isWidgetAdd()||!"mint".equals(skin)&&!"blue".equals(skin))return;
            TaskStore.prefs(MainActivity.this).edit().putString("preview_skin",skin).apply();
            runOnUiThread(()->updateBars());
            TodoWidget.refresh(MainActivity.this);
        }
        @JavascriptInterface public String newId(){return UUID.randomUUID().toString();}
        @JavascriptInterface public String read(){ return readTasks(MainActivity.this); }
        @JavascriptInterface public boolean appendWidgetTask(String serialized){
            if(!isWidgetAdd()||serialized==null||serialized.length()>4_000_000)return false;
            synchronized(TaskStore.class){
                try{
                    JSONObject task=new JSONObject(serialized);
                    JSONArray latest=new JSONArray(readTasks(MainActivity.this));
                    latest.put(task);
                    return saveTasks(latest.toString());
                }catch(JSONException e){return false;}
            }
        }
        @JavascriptInterface public boolean save(String serialized){
            return !isWidgetAdd()&&saveTasks(serialized);
        }
        private boolean saveTasks(String serialized){
            if(serialized==null||serialized.length()>4_000_000)return false;
            try {
                JSONArray input=new JSONArray(serialized), groups=new JSONArray(), order=new JSONArray();
                List<TaskStore.Task> ordinary=new ArrayList<>();HashSet<String> seen=new HashSet<>();
                for(int n=0;n<input.length();n++){
                    JSONObject g=input.getJSONObject(n);String id=g.getString("id");
                    if(!id.matches("[a-zA-Z0-9_-]{1,64}")||!seen.add(id))return false;
                    order.put(id);
                    if(g.optJSONArray("steps")!=null)groups.put(g);
                    else ordinary.add(new TaskStore.Task(id,g.getString("title"),g.optBoolean("done"),
                        g.optLong("due"),g.optLong("remind")));
                }
                synchronized(TaskStore.class){
                if(!TaskStore.prefs(MainActivity.this).edit()
                    .putString(KEY,groups.toString()).putString("preview_order",order.toString()).commit())return false;
                TaskStore.replaceFromPreview(MainActivity.this,ordinary);
                }
                return true;
            }catch(JSONException e){return false;}
        }
        @JavascriptInterface public void requestReminderPermission(){
            runOnUiThread(()->{
                Reminders.ensureChannel(MainActivity.this);
                if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                   !=PackageManager.PERMISSION_GRANTED&&!awaitingReminderPermission){
                    awaitingReminderPermission=true;
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},19);
                }
            });
        }
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){
        super.onRequestPermissionsResult(requestCode,permissions,results);
        if(requestCode==19){
            awaitingReminderPermission=false;
            if(closeAfterPermission)finish();
        }
    }
}
