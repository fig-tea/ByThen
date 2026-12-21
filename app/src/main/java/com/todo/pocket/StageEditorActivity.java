package com.todo.pocket;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public final class StageEditorActivity extends Activity {
    static final String GROUP_ID="group_id";
    private static final class DraftStep {
        String id,title,weight; long due; boolean done;
        EditText titleField,weightField; TextView dateLabel;
        DraftStep(String id,String title,long due,String weight,boolean done) {
            this.id=id;this.title=title;this.due=due;this.weight=weight;this.done=done;
        }
        Bundle snapshot() {
            Bundle b=new Bundle(); b.putString("id",id); b.putString("title",title); b.putString("weight",weight);
            b.putLong("due",due); b.putBoolean("done",done); return b;
        }
    }
    private final List<DraftStep> steps=new ArrayList<>();
    private Palette color;
    private String groupId,title="";
    private boolean manual,dirty,programmatic;
    private LinearLayout stepList;
    private TextView error;
    private EditText groupTitle;
    private ScrollView scroll;

    @Override public void onCreate(Bundle state) {
        color=new Palette(this);
        if(color.night) setTheme(R.style.TodoThemeNight);
        super.onCreate(state);
        getWindow().setStatusBarColor(color.bg);
        getWindow().setNavigationBarColor(color.bg);
        getWindow().getDecorView().setSystemUiVisibility(color.night?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
            (Build.VERSION.SDK_INT>=26?View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0));
        groupId=getIntent().getStringExtra(GROUP_ID);
        if(state!=null) {
            title=state.getString("title","");
            manual=state.getBoolean("manual"); dirty=state.getBoolean("dirty");
            ArrayList<Bundle> rows=state.getParcelableArrayList("steps");
            if(rows!=null) for(Bundle row:rows)
                steps.add(new DraftStep(row.getString("id"),row.getString("title"),row.getLong("due"),row.getString("weight"),row.getBoolean("done")));
        } else if(groupId!=null) {
            StageStore.Group g=StageStore.find(this,groupId);
            if(g==null){finish();return;}
            title=g.title; manual=g.manual;
            for(StageStore.Step s:g.steps) steps.add(new DraftStep(s.id,s.title,s.due,StageRules.percent(s.weight),s.done));
        }
        if(steps.isEmpty()) steps.add(new DraftStep(StageStore.newId(),"",0,"100",false));
        build();
        if(state!=null) {
            String savedError=state.getString("error","");
            if(!savedError.isEmpty()) showError(savedError);
            scroll.post(()->scroll.scrollTo(0,state.getInt("scroll")));
        }
    }

    @Override public void onSaveInstanceState(Bundle b) {
        b.putString("title",title);b.putBoolean("manual",manual);b.putBoolean("dirty",dirty);
        ArrayList<Bundle> rows=new ArrayList<>();
        for(DraftStep d:steps) rows.add(d.snapshot());
        b.putParcelableArrayList("steps",rows);
        if(scroll!=null)b.putInt("scroll",scroll.getScrollY());
        if(error!=null && error.getVisibility()==View.VISIBLE)b.putString("error",error.getText().toString());
        super.onSaveInstanceState(b);
    }

    private void build() {
        LinearLayout root=column();
        root.setPadding(dp(24),dp(18),dp(24),dp(12));
        root.setBackgroundColor(color.bg); root.setFocusableInTouchMode(true);
        setContentView(root); root.requestFocus();
        scroll=new ScrollView(this);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=column();
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        TextView back=button("‹",29,false,this::leave);
        back.setContentDescription("返回");
        body.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView header=label(groupId==null?"添加分阶段待办":"编辑分阶段待办",28,color.ink,true);
        header.setPadding(0,dp(12),0,dp(16));body.addView(header);
        groupTitle=field("待办名称",title,false);
        watch(groupTitle,s->{title=s;dirty=true;});body.addView(groupTitle);
        divider(body);
        stepList=column();
        body.addView(stepList);
        for(DraftStep d:steps) appendRow(d);
        TextView addStep=button("＋ 添加阶段",16,false,()->{
            dirty=true;
            DraftStep d=new DraftStep(StageStore.newId(),"",0,"",false);
            steps.add(d);appendRow(d);redistribute();
            d.titleField.requestFocus();
            d.titleField.post(()->scroll.smoothScrollTo(0,Math.max(0,stepList.getBottom()-scroll.getHeight()+dp(45))));
        });
        addStep.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        body.addView(addStep,new LinearLayout.LayoutParams(-1,dp(52)));
        error=label("",14,color.overdue,true);
        error.setPadding(0,dp(8),0,dp(9));error.setVisibility(View.GONE);
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(error);
        LinearLayout footer=new LinearLayout(this);footer.setGravity(Gravity.END);
        TextView save=button(groupId==null?"添加":"保存",17,true,this::save);
        save.setPadding(dp(28),0,dp(28),0);footer.addView(save,new LinearLayout.LayoutParams(-2,dp(50)));
        root.addView(footer);
    }

    private void appendRow(DraftStep d) {
        LinearLayout row=column();row.setPadding(0,dp(12),0,dp(6));
        stepList.addView(row);
        LinearLayout titleLine=new LinearLayout(this);titleLine.setGravity(Gravity.CENTER_VERTICAL);row.addView(titleLine);
        d.titleField=field("阶段名称",d.title,false);
        titleLine.addView(d.titleField,new LinearLayout.LayoutParams(0,-2,1));
        TextView remove=button("移除",13,false,()->{
            if(steps.size()<=1){showError("至少保留一个阶段");return;}
            boolean hasDetails=!d.title.trim().isEmpty() || d.due>0 || d.done;
            Runnable action=()->{steps.remove(d);stepList.removeView(row);dirty=true;redistribute();};
            if(hasDetails) new AlertDialog.Builder(this).setTitle("移除这个阶段？")
                .setNegativeButton("取消",null).setPositiveButton("移除",(v,i)->action.run()).show();
            else action.run();
        });
        titleLine.addView(remove,new LinearLayout.LayoutParams(dp(55),dp(46)));
        watch(d.titleField,s->{d.title=s;dirty=true;});
        LinearLayout more=new LinearLayout(this);more.setGravity(Gravity.CENTER_VERTICAL);row.addView(more);
        d.dateLabel=button(dueText(d.due),14,false,()->pickDate(d));
        d.dateLabel.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        more.addView(d.dateLabel,new LinearLayout.LayoutParams(0,dp(48),1));
        d.weightField=field("权重",d.weight,true);d.weightField.setContentDescription("阶段权重（百分比）");
        d.weightField.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        more.addView(d.weightField,new LinearLayout.LayoutParams(dp(75),dp(48)));
        more.addView(label("%",15,color.muted,false));
        watch(d.weightField,s->{d.weight=s;manual=true;dirty=true;});
        if(d.done) {
            TextView restore=button("恢复未完成",13,false,()->{d.done=false;dirty=true;View last=row.getChildAt(row.getChildCount()-2);row.removeView(last);});
            restore.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            row.addView(restore,new LinearLayout.LayoutParams(-1,dp(48)));
        }
        divider(row);
    }

    private void redistribute() {
        if(manual) return;
        programmatic=true;
        try {
            for(int i=0;i<steps.size();i++) {
                DraftStep d=steps.get(i);
                d.weight=StageRules.percent(StageRules.equalPart(i,steps.size()));
                d.weightField.setText(d.weight);
            }
        } finally { programmatic=false; }
    }

    private void pickDate(DraftStep d) {
        View focused=getCurrentFocus();
        if(focused!=null) getSystemService(InputMethodManager.class).hideSoftInputFromWindow(focused.getWindowToken(),0);
        if(d.due>0) new AlertDialog.Builder(this).setItems(new String[]{"修改截止时间","清除截止时间"},(v,i)->{
            if(i==0) datePicker(d);
            else {d.due=0; dirty=true;d.dateLabel.setText(dueText(0));}
        }).setNegativeButton("取消",null).show();
        else datePicker(d);
    }
    private void datePicker(DraftStep d) {
        Calendar base=Calendar.getInstance();
        if(d.due>0)base.setTimeInMillis(d.due);else base.add(Calendar.HOUR_OF_DAY,1);
        new DatePickerDialog(this,(v,y,m,day)->new TimePickerDialog(this,(tv,h,min)->{
            Calendar value=Calendar.getInstance();value.clear();value.set(y,m,day,h,min);
            d.due=value.getTimeInMillis();dirty=true;d.dateLabel.setText(dueText(d.due));
        },base.get(Calendar.HOUR_OF_DAY),base.get(Calendar.MINUTE),true).show(),
        base.get(Calendar.YEAR),base.get(Calendar.MONTH),base.get(Calendar.DAY_OF_MONTH)).show();
    }

    private String dueText(long due) {return due==0?"设截止时间":MainActivity.format(due,"MM/dd HH:mm");}
    private void save() {
        List<Integer> weights=new ArrayList<>();
        long total=0;
        for(DraftStep d:steps) {
            int w=StageRules.parseWeight(d.weight);
            if(w<0){showError("每个阶段都要填 0–100% 的权重，最多两位小数。");d.weightField.requestFocus();return;}
            total+=w;weights.add(w);
        }
        if(!StageRules.validWeights(weights)){
            showError(total<=Integer.MAX_VALUE?"权重合计必须是 100%，现在是 "+StageRules.percent((int)total)+"%。":"权重合计必须是 100%。");return;
        }
        if(title.trim().isEmpty()) {showError("请输入待办名称。");groupTitle.requestFocus();return;}
        List<StageStore.Step> clean=new ArrayList<>();
        for(int i=0;i<steps.size();i++) {
            DraftStep d=steps.get(i);
            if(d.title.trim().isEmpty()){showError("请输入阶段名称。");d.titleField.requestFocus();return;}
            clean.add(new StageStore.Step(d.id,d.title.trim(),d.due,weights.get(i),d.done));
        }
        if(StageStore.put(this,new StageStore.Group(groupId==null?StageStore.newId():groupId,title.trim(),manual,clean))) finish();
        else showError("未能保存，当前编辑已保留。");
    }
    private void showError(String s){error.setText(s);error.setVisibility(View.VISIBLE);}
    private interface OnText{void change(String s);}
    private void watch(EditText e,OnText callback) {
        e.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){if(!programmatic)callback.change(s.toString());}
            public void afterTextChanged(Editable s){}
        });
    }
    private void leave(){
        if(!dirty){finish();return;}
        new AlertDialog.Builder(this).setTitle("放弃修改？").setNegativeButton("继续编辑",null)
            .setPositiveButton("放弃",(v,i)->finish()).show();
    }
    @SuppressWarnings("deprecation") @Override public void onBackPressed(){leave();}
    private EditText field(String hint,String value,boolean number){
        EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(color.ink);e.setHintTextColor(color.muted);
        e.setTextSize(number?16:18);e.setPadding(0,dp(8),dp(6),dp(8));e.setMinimumHeight(dp(48));
        if(number)e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(number?8:200)});
        e.setBackgroundColor(Color.TRANSPARENT);e.setHint(hint);e.setText(value);return e;
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private TextView label(String s,int size,int ink,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(ink);
        if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;
    }
    private TextView button(String s,int size,boolean primary,Runnable click){
        TextView v=label(s,size,primary?color.addInk:color.ink,primary);v.setGravity(Gravity.CENTER);
        v.setFocusable(true);v.setOnClickListener(w->click.run());
        GradientDrawable bg=new GradientDrawable();bg.setColor(primary?color.addSurface:Color.TRANSPARENT);bg.setCornerRadius(dp(13));
        v.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(color.ripple),bg,mask()));return v;
    }
    private GradientDrawable mask(){GradientDrawable d=new GradientDrawable();d.setColor(Color.WHITE);d.setCornerRadius(dp(13));return d;}
    private void divider(LinearLayout p){View v=new View(this);v.setBackgroundColor(color.line);p.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
}
