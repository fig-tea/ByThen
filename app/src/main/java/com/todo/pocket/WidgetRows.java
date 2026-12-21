package com.todo.pocket;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;
import java.util.Collections;
import java.util.List;

public final class WidgetRows extends RemoteViewsService {
    static final class Palette {
        final int text,muted,rule,percent,fill,track,outline;
        final boolean blue;
        Palette(Context c,boolean blue){
            this.blue=blue;
            text=c.getColor(blue?R.color.app_blue_ink:R.color.app_mint_ink);
            muted=c.getColor(blue?R.color.app_blue_muted:R.color.app_mint_muted);
            rule=c.getColor(blue?R.color.app_blue_line:R.color.app_mint_line);
            percent=c.getColor(blue?R.color.app_blue_stage_percent:R.color.app_mint_stage_percent);
            fill=c.getColor(blue?R.color.app_blue_stage_fill:R.color.app_mint_stage_fill);
            track=c.getColor(blue?R.color.app_blue_track:R.color.app_mint_track);
            outline=c.getColor(blue?R.color.app_blue_stage_outline:R.color.app_mint_stage_outline);
        }
    }
    @Override public RemoteViewsFactory onGetViewFactory(Intent intent){
        final int widget=intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
        return new RemoteViewsFactory(){
            private List<WidgetItems> items=Collections.emptyList();
            private Palette palette;
            @Override public void onCreate(){}
            @Override public void onDataSetChanged(){
                palette=new Palette(WidgetRows.this,AppTheme.isBlue(WidgetRows.this));
                items=WidgetItems.build(MainActivity.readTasks(WidgetRows.this),TodoWidget.expanded(WidgetRows.this,widget));
            }
            @Override public void onDestroy(){items=Collections.emptyList();}
            @Override public int getCount(){return items.size();}
            @Override public int getViewTypeCount(){return 2;}
            @Override public long getItemId(int position){return position;}
            @Override public boolean hasStableIds(){return false;}
            @Override public RemoteViews getLoadingView(){return null;}
            @Override public RemoteViews getViewAt(int position){
                if(position<0||position>=items.size())return null;
                return makeRow(WidgetRows.this,items,position,palette,null);
            }
        };
    }
    static RemoteViews makeRow(Context c,List<WidgetItems> items,int position,Palette palette,android.util.SparseArray<Bitmap> meters){
        WidgetItems t=items.get(position);
        boolean zh=TodoWidget.isChinese();
        RemoteViews r=new RemoteViews(c.getPackageName(),t.group?R.layout.widget_group:R.layout.widget_row);
        r.setInt(R.id.widget_row_rule,"setBackgroundColor",palette.rule);
        r.setViewVisibility(R.id.widget_row_rule,position+1<items.size()&&!items.get(position+1).child?View.VISIBLE:View.INVISIBLE);
        String title=t.title.length()>180?t.title.substring(0,180):t.title;
        CharSequence label=title;
        if(t.done){
            android.text.SpannableString struck=new android.text.SpannableString(title);
            struck.setSpan(new android.text.style.StrikethroughSpan(),0,title.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            label=struck;
        }
        r.setTextViewText(R.id.widget_task,label);
        r.setTextColor(R.id.widget_task,t.done?palette.muted:palette.text);
        r.setTextColor(R.id.widget_due,palette.text);
        r.setTextColor(R.id.widget_time,palette.muted);
        r.setViewVisibility(R.id.widget_dates,t.summary?View.GONE:t.due>0&&!t.done?View.VISIBLE:View.INVISIBLE);
        r.setTextViewText(R.id.widget_due,t.due>0?MainActivity.format(t.due,"M/d"):"");
        r.setTextViewText(R.id.widget_time,t.due>0?MainActivity.format(t.due,"HH:mm"):"");
        r.setViewVisibility(R.id.widget_check,t.summary?View.GONE:View.VISIBLE);
        r.setViewPadding(R.id.widget_row,t.child?Math.round(10*c.getResources().getDisplayMetrics().density):0,0,0,0);
        Intent open=new Intent().putExtra("op","open").putExtra("id",t.id);
        r.setOnClickFillInIntent(R.id.widget_task,open);
        if(!t.summary){
            String checkName=t.group?t.stepTitle:t.title;
            r.setImageViewResource(R.id.widget_check,t.done?(palette.blue?R.drawable.widget_box_done_blue:R.drawable.widget_box_done):(palette.blue?R.drawable.widget_box_blue:R.drawable.widget_box));
            r.setContentDescription(R.id.widget_check,(t.done?(zh?"撤销完成：":"Undo completion: "):(zh?"完成：":"Complete: "))+checkName);
            r.setOnClickFillInIntent(R.id.widget_check,new Intent().putExtra("op","done").putExtra("id",t.id)
                .putExtra("step",t.step).putExtra("stepTitle",t.stepTitle).putExtra("due",t.due).putExtra("wasDone",t.done));
        }
        if(t.group){
            r.setImageViewResource(R.id.widget_toggle,t.expanded?(palette.blue?R.drawable.widget_up_blue:R.drawable.widget_up)
                :(palette.blue?R.drawable.widget_down_blue:R.drawable.widget_down));
            r.setContentDescription(R.id.widget_toggle,(zh?(t.expanded?"收起：":"展开："):(t.expanded?"Collapse: ":"Expand: "))+t.title);
            r.setOnClickFillInIntent(R.id.widget_toggle,new Intent().putExtra("op","expand").putExtra("id",t.id));
            r.setViewVisibility(R.id.widget_short_meter_area,t.summary?View.VISIBLE:View.GONE);
            r.setViewVisibility(R.id.widget_long_meter_area,t.summary?View.GONE:View.VISIBLE);
            int bitmap=t.summary?R.id.widget_short_meter:R.id.widget_meter;
            int pct=t.summary?R.id.widget_short_percent:R.id.widget_percent;
            r.setImageViewBitmap(bitmap,cachedMeter(t.progress,palette,meters));
            r.setTextViewText(pct,t.progress+"%");
            r.setTextColor(pct,palette.percent);
            r.setContentDescription(pct,(zh?"整组进度 ":"Group progress ")+t.progress+"%");
        }
        return r;
    }
    private static Bitmap cachedMeter(int progress,Palette palette,android.util.SparseArray<Bitmap> meters){
        if(meters==null)return meter(progress,palette);
        Bitmap b=meters.get(progress);
        if(b==null){b=meter(progress,palette);meters.put(progress,b);}
        return b;
    }
    private static Bitmap meter(int progress,Palette palette){
        Bitmap b=Bitmap.createBitmap(160,14,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF box=new RectF(1,1,159,13);
        Path path=new Path();path.addRoundRect(box,6,6,Path.Direction.CW);
        p.setColor(palette.track);
        c.drawPath(path,p);
        c.save();
        c.clipPath(path);
        p.setColor(palette.fill);
        c.drawRect(1,1,1+158*progress/100f,13,p);
        c.restore();
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(palette.outline);
        c.drawPath(path,p);
        return b;
    }
}
