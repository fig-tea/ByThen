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
import java.util.List;
import android.widget.RemoteViews;

public final class TodoWidget extends AppWidgetProvider {
    private static final String LEGACY_COMPLETE="com.todo.pocket.COMPLETE";

    static String expansionKey(int id){return "widget_expanded_"+id;}
    static String expanded(Context c,int id){return TaskStore.prefs(c).getString(expansionKey(id),"");}
    static void toggleExpanded(Context c,int widget,String id,boolean legacy){
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        String data=MainActivity.readTasks(c);
        String previous=expanded(c,widget);
        List<WidgetItems> before=WidgetItems.build(data,previous);
        if(before.stream().noneMatch(row->row.group&&row.id.equals(id)))return;
        java.util.LinkedHashSet<String> opened=WidgetItems.openIds(previous);
        if(!opened.remove(id))opened.add(id);
        String next=new org.json.JSONArray(opened).toString();
        TaskStore.prefs(c).edit().putString(expansionKey(widget),next).apply();
        List<WidgetItems> rows=WidgetItems.build(data,next);
        boolean direct=usesDirectRows(data,rows);
        if(legacy||usesDirectRows(data,before)!=direct){
            render(c,manager,new int[]{widget});
        }else if(direct){
            boolean blue=AppTheme.isBlue(c);
            RemoteViews list=new RemoteViews(c.getPackageName(),scrollLayout(blue));
            attachRows(c,list,rows,new WidgetRows.Palette(c,blue));
            manager.partiallyUpdateAppWidget(widget,list);
        }else{
            manager.notifyAppWidgetViewDataChanged(widget,R.id.widget_rows);
        }
    }

    static boolean isChinese(){return "zh".equals(java.util.Locale.getDefault().getLanguage());}

    static void refresh(Context c){
        AppWidgetManager m=AppWidgetManager.getInstance(c);
        render(c,m,m.getAppWidgetIds(new ComponentName(c,TodoWidget.class)));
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
        boolean blue=AppTheme.isBlue(c),zh=isChinese();
        WidgetRows.Palette p=new WidgetRows.Palette(c,blue);
        int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open=PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),flags);
        PendingIntent add=PendingIntent.getActivity(c,1,new Intent(c,WidgetAddActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),flags);
        String data=MainActivity.readTasks(c);
        for(int id:ids){
            List<WidgetItems> rows=WidgetItems.build(data,expanded(c,id));
            boolean empty=rows.isEmpty();
            int layout=empty?(blue?R.layout.todo_widget_compat_blue:R.layout.todo_widget_compat)
                :scrollLayout(blue);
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
            boolean direct=usesDirectRows(data,rows);
            if(direct) attachRows(c,v,rows,p);
            else {
                Intent adapter=new Intent(c,WidgetRows.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
                    .setData(Uri.parse("pockettodo://widget/list/"+id));
                v.setRemoteAdapter(R.id.widget_rows,adapter);
            }
            Intent action=new Intent(c,WidgetCommandReceiver.class).setData(Uri.parse("pockettodo://widget/control/"+id))
                .putExtra("widget",id);
            int mutable=Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0;
            v.setPendingIntentTemplate(R.id.widget_rows,PendingIntent.getBroadcast(c,id,action,PendingIntent.FLAG_UPDATE_CURRENT|mutable));
            m.updateAppWidget(id,v);
            if(!direct)m.notifyAppWidgetViewDataChanged(id,R.id.widget_rows);
        }
    }

    private static int scrollLayout(boolean blue){
        return blue?R.layout.todo_widget_scroll_blue:R.layout.todo_widget_scroll;
    }

    private static boolean usesDirectRows(String data,List<WidgetItems> rows){
        return Build.VERSION.SDK_INT>=31 && rows.size()<=80 && data.length()<=160_000;
    }

    @android.annotation.TargetApi(31)
    private static void attachRows(Context c,RemoteViews v,List<WidgetItems> rows,WidgetRows.Palette p){
        RemoteViews.RemoteCollectionItems.Builder b=new RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(2).setHasStableIds(true);
        for(int i=0;i<rows.size();i++)b.addItem(rows.get(i).stableId(),WidgetRows.makeRow(c,rows,i,p));
        v.setRemoteAdapter(R.id.widget_rows,b.build());
    }
}
