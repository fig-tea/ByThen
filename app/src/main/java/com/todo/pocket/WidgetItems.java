package com.todo.pocket;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.List;

final class WidgetItems {
    final String id,title,stepTitle;
    final int step, progress;
    final long due;
    final boolean group, child, expanded, done, summary;
    WidgetItems(String id,String title,String stepTitle,int step,int progress,long due,boolean group,boolean child,boolean expanded,boolean done,boolean summary){
        this.id=id;this.title=title;this.stepTitle=stepTitle;this.step=step;this.progress=progress;
        this.due=due;this.group=group;this.child=child;this.expanded=expanded;this.done=done;this.summary=summary;
    }

    // Group and its collapsed preview keep one identity; each step keeps its own.
    long stableId(){
        long value=0xcbf29ce484222325L;
        for(int i=0;i<id.length();i++)value=(value^id.charAt(i))*0x100000001b3L;
        return (value^(group?-1:step))*0x100000001b3L;
    }

    static java.util.LinkedHashSet<String> openIds(String saved){
        java.util.LinkedHashSet<String> ids=new java.util.LinkedHashSet<>();
        if(saved==null||saved.isEmpty())return ids;
        if(!saved.startsWith("[")){ids.add(saved);return ids;}
        try{
            JSONArray arr=new JSONArray(saved);
            for(int i=0;i<arr.length();i++){String id=arr.optString(i);if(!id.isEmpty())ids.add(id);}
        }catch(JSONException ignored){}
        return ids;
    }

    static List<WidgetItems> build(String json,String open){return build(json,open,System.currentTimeMillis());}

    static List<WidgetItems> build(String json,String open,long now){
        java.util.Set<String> opened=openIds(open);
        List<WidgetItems> rows=new ArrayList<>();
        try {
            JSONArray list=new JSONArray(json);
            for(int i=0;i<list.length();i++){
                JSONObject g=list.optJSONObject(i);
                if(g==null)continue;
                String id=g.optString("id"),title=g.optString("title");
                if(id.isEmpty())continue;
                JSONArray steps=g.optJSONArray("steps");
                if(steps==null){
                    if(!g.optBoolean("done")) rows.add(new WidgetItems(id,title,"",-1,-1,g.optLong("due"),false,false,false,false,false));
                    continue;
                }
                int next=-1;
                long best=Long.MAX_VALUE;
                double percent=0;
                for(int j=0;j<steps.length();j++){
                    JSONObject step=steps.optJSONObject(j);
                    if(step==null)continue;
                    if(step.optBoolean("done")){percent+=step.optDouble("weight",0);continue;}
                    long due=step.optLong("due"), rank=due>0?due:Long.MAX_VALUE;
                    if(next<0||rank<best){ next=j;best=rank; }
                }
                if(next<0)continue;
                boolean expanded=opened.contains(id);
                JSONObject preview=steps.getJSONObject(next);
                String label=preview.optString("title");
                int progress=(int)Math.max(0,Math.min(100,Math.round(percent)));
                List<Integer> urgent=new ArrayList<>();
                int future=-1;
                for(int j=0;j<steps.length();j++){
                    JSONObject stage=steps.optJSONObject(j);
                    if(stage==null||stage.optBoolean("done"))continue;
                    long deadline=stage.optLong("due");
                    if(deadline>0&&deadline<=now+86_400_000L)urgent.add(j);
                    if(deadline>=now&&(future<0||deadline<steps.optJSONObject(future).optLong("due")))future=j;
                }
                urgent.sort((a,b)->Long.compare(steps.optJSONObject(a).optLong("due"),steps.optJSONObject(b).optLong("due")));
                if(!urgent.isEmpty()&&future>=0&&steps.optJSONObject(urgent.get(urgent.size()-1)).optLong("due")<now)urgent.add(future);
                boolean summary=expanded||!urgent.isEmpty();
                rows.add(new WidgetItems(id,summary||label.isEmpty()?title:title+" · "+label,label,summary?-1:next,
                    progress,preview.optLong("due"),true,false,expanded,false,summary));
                if(expanded){
                    for(int j=0;j<steps.length();j++)addStep(rows,id,steps.optJSONObject(j),j,true);
                }else{
                    for(int j:urgent)addStep(rows,id,steps.optJSONObject(j),j,false);
                }
            }
        }catch(JSONException ignored){}
        return rows;
    }
    private static void addStep(List<WidgetItems> rows,String id,JSONObject step,int index,boolean child){
        if(step==null)return;
        String title=step.optString("title");
        rows.add(new WidgetItems(id,title,title,index,-1,step.optLong("due"),false,child,false,step.optBoolean("done"),false));
    }
}
