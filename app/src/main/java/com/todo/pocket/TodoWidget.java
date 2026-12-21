package com.todo.pocket;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.graphics.Bitmap;
import android.util.SparseArray;
import java.util.List;
import android.widget.RemoteViews;

public final class TodoWidget extends AppWidgetProvider {
    private static final String LEGACY_COMPLETE="com.todo.pocket.COMPLETE";

    static String expansionKey(int id){return "widget_expanded_"+id;}
    static String expanded(Context c,int id){return TaskStore.prefs(c).getString(expansionKey(id),"");}
    static void toggleExpanded(Context c,int widget,String id){
        java.util.LinkedHashSet<String> opened=WidgetItems.openIds(expanded(c,widget));
        if(!opened.remove(id))opened.add(id);
        TaskStore.prefs(c).edit().putString(expansionKey(widget),new org.json.JSONArray(opened).toString()).apply();
    }
    static boolean isBlue(Context c){return "blue".equals(TaskStore.prefs(c).getString("preview_skin","mint"));}
    static boolean isChinese(){return "zh".equals(java.util.Locale.getDefault().getLanguage());}

    static void refresh(Context c){
        AppWidgetManager m=AppWidgetManager.getInstance(c);
        render(c,m,m.getAppWidgetIds(new ComponentName(c,TodoWidget.class)));
    }

    static void refreshList(Context c,int id){
        AppWidgetManager m=AppWidgetManager.getInstance(c);
        render(c,m,new int[]{id});
    }

    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){render(c,m,ids);}
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options){render(c,m,new int[]{id});}
    @Override public void onDeleted(Context c,int[] ids){
        android.content.SharedPreferences.Editor edit=TaskStore.prefs(c).edit();
        for(int id:ids)edit.remove(expansionKey(id));
        edit.apply();
    }
    @Override public void onReceive(Context c,Intent intent){
        super.onReceive(c,intent);
        if(LEGACY_COMPLETE.equals(intent.getAction())){
            String id=intent.getStringExtra("id");
            if(id!=null)TaskStore.setDone(c,id,true);
        }
    }

    private static void render(Context c,AppWidgetManager m,int[] ids){
        if(ids.length==0)return;
        boolean blue=isBlue(c),zh=isChinese();
        WidgetRows.Palette p=new WidgetRows.Palette(blue);
        int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open=PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),flags);
        PendingIntent add=PendingIntent.getActivity(c,1,new Intent(c,WidgetAddActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),flags);
        String data=MainActivity.readTasks(c);
        SparseArray<Bitmap> meters=new SparseArray<>();
        for(int id:ids){
            List<WidgetItems> rows=WidgetItems.build(data,expanded(c,id));
            boolean empty=rows.isEmpty();
            int layout=empty?(blue?R.layout.todo_widget_compat_blue:R.layout.todo_widget_compat)
                :(blue?R.layout.todo_widget_scroll_blue:R.layout.todo_widget_scroll);
            RemoteViews v=new RemoteViews(c.getPackageName(),layout);
            v.setTextViewText(R.id.widget_title,MainActivity.format(System.currentTimeMillis(),zh?"M/d E":"M/d EEE'.'"));
            v.setTextViewText(R.id.widget_empty,zh?"没有未完成待办":"No pending tasks");
            v.setViewVisibility(R.id.widget_empty,empty?android.view.View.VISIBLE:android.view.View.GONE);
            v.setContentDescription(R.id.widget_add,zh?"添加待办":"Add task");
            v.setOnClickPendingIntent(R.id.widget_title,open);
            v.setOnClickPendingIntent(R.id.widget_add,add);
            v.setOnClickPendingIntent(R.id.widget_empty,open);
            if(empty){
                m.updateAppWidget(id,v);
                continue;
            }
            boolean direct=Build.VERSION.SDK_INT>=31 && rows.size()<=80 && data.length()<=160_000;
            if(direct) attachRows(c,v,rows,p,meters);
            else {
                Intent adapter=new Intent(c,WidgetRows.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
                    .setData(Uri.parse("pockettodo://widget/list/"+id));
                v.setRemoteAdapter(R.id.widget_rows,adapter);
            }
            Intent action=new Intent(c,WidgetActions.class).setData(Uri.parse("pockettodo://widget/control/"+id))
                .putExtra("widget",id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NO_ANIMATION);
            int mutable=Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0;
            v.setPendingIntentTemplate(R.id.widget_rows,PendingIntent.getActivity(c,id,action,PendingIntent.FLAG_UPDATE_CURRENT|mutable));
            m.updateAppWidget(id,v);
            if(!direct)m.notifyAppWidgetViewDataChanged(id,R.id.widget_rows);
        }
    }

    @android.annotation.TargetApi(31)
    private static void attachRows(Context c,RemoteViews v,List<WidgetItems> rows,WidgetRows.Palette p,SparseArray<Bitmap> meters){
        RemoteViews.RemoteCollectionItems.Builder b=new RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(2);
        for(int i=0;i<rows.size();i++)b.addItem(i,WidgetRows.makeRow(c,rows,i,p,meters));
        v.setRemoteAdapter(R.id.widget_rows,b.build());
    }
}
