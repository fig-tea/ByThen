package com.todo.pocket;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

public final class WidgetActions extends Activity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        Intent i=getIntent();
        int widget=i.getIntExtra("widget",AppWidgetManager.INVALID_APPWIDGET_ID);
        String id=i.getStringExtra("id"), op=i.getStringExtra("op");
        if(state==null&&widget!=AppWidgetManager.INVALID_APPWIDGET_ID&&id!=null&&op!=null){
            switch(op){
                case "open":
                    startActivity(new Intent(this,MainActivity.class).setAction(MainActivity.OPEN_TASK)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("id",id));
                    break;
                case "expand":
                    TodoWidget.toggleExpanded(this,widget,id);
                    TodoWidget.refreshList(this,widget);
                    break;
                case "done":
                    int step=i.getIntExtra("step",-1);
                    if(step<0)TaskStore.setDone(this,id,true);
                    else if(completeStep(id,step,i.getStringExtra("stepTitle"),i.getLongExtra("due",0),i.getBooleanExtra("wasDone",false)))TodoWidget.refresh(this);
                    break;
            }
        }
        if(isTaskRoot())finishAndRemoveTask();else finish();
        overridePendingTransition(0,0);
    }

    private boolean completeStep(String id,int index,String title,long due,boolean wasDone){
        synchronized(TaskStore.class){
            try {
                JSONArray all=new JSONArray(MainActivity.readTasks(this)),groups=new JSONArray();
                boolean changed=false;
                for(int k=0;k<all.length();k++){
                    JSONObject g=all.getJSONObject(k);
                    JSONArray steps=g.optJSONArray("steps");
                    if(steps==null)continue;
                    if(id.equals(g.optString("id"))){
                        JSONObject s=steps.optJSONObject(index);
                        if(s==null||s.optBoolean("done")!=wasDone||!s.optString("title").equals(title)||s.optLong("due")!=due)return false;
                        long latest=0;
                        for(int j=0;j<steps.length();j++){
                            JSONObject step=steps.optJSONObject(j);
                            if(step!=null)latest=Math.max(latest,step.optLong("completedAt"));
                        }
                        s.put("done",!wasDone);
                        if(wasDone)s.remove("completedAt");
                        else s.put("completedAt",Math.max(System.currentTimeMillis(),latest+1));
                        changed=true;
                    }
                    groups.put(g);
                }
                return changed&&TaskStore.prefs(this).edit().putString(MainActivity.KEY,groups.toString()).commit();
            }catch(JSONException ignored){ return false; }
        }
    }
}
