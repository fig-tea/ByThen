package com.todo.pocket;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class StageStore {
    static final String KEY = "stage_groups";
    static final class Step {
        final String id, title; final long due;
        final int weight; final boolean done;
        Step(String id, String title, long due, int weight, boolean done) {
            this.id=id; this.title=title; this.due=due; this.weight=weight; this.done=done;
        }
    }
    static final class Group {
        final String id, title; final boolean manual;
        final List<Step> steps;
        Group(String id,String title,boolean manual,List<Step> steps) {
            this.id=id; this.title=title; this.manual=manual; this.steps=steps;
        }
        int progress() { int result=0; for(Step s:steps) if(s.done) result+=s.weight; return result; }
        boolean done() { if(steps.isEmpty()) return false; for(Step s:steps) if(!s.done) return false; return true; }
    }
    static String newId() { return UUID.randomUUID().toString(); }
    private static SharedPreferences prefs(Context c) { return TaskStore.prefs(c); }
    static List<Group> read(Context c) {
        List<Group> groups = new ArrayList<>();
        try {
            JSONArray data=new JSONArray(prefs(c).getString(KEY,"[]"));
            for(int i=0;i<data.length();i++){
                JSONObject g=data.optJSONObject(i);
                if(g==null) continue;
                JSONArray raw=g.optJSONArray("steps");
                if(raw==null) continue;
                List<Step> steps=new ArrayList<>();
                for(int j=0;j<raw.length();j++){
                    JSONObject s=raw.optJSONObject(j);
                    if(s!=null && s.has("id") && s.has("title"))
                        steps.add(new Step(s.optString("id"),s.optString("title"),s.optLong("due"),s.optInt("weight"),s.optBoolean("done")));
                }
                if(!steps.isEmpty()) groups.add(new Group(g.optString("id"),g.optString("title"),g.optBoolean("manual"),steps));
            }
        } catch(JSONException ignored) {}
        return groups;
    }
    static Group find(Context c,String id) {
        if(id==null) return null;
        for(Group g:read(c)) if(id.equals(g.id)) return g;
        return null;
    }
    private static void write(Context c,List<Group> all) {
        JSONArray data=new JSONArray();
        try {
            for(Group g:all) {
                JSONArray steps=new JSONArray();
                for(Step s:g.steps)
                    steps.put(new JSONObject().put("id",s.id).put("title",s.title).put("due",s.due).put("weight",s.weight).put("done",s.done));
                data.put(new JSONObject().put("id",g.id).put("title",g.title).put("manual",g.manual).put("steps",steps));
            }
        } catch(JSONException e) { throw new IllegalStateException(e); }
        prefs(c).edit().putString(KEY,data.toString()).apply();
    }
    static synchronized boolean put(Context c,Group group) {
        List<Integer> weights=new ArrayList<>();
        if(group.title.trim().isEmpty() || group.steps.isEmpty()) return false;
        for(Step s:group.steps) {
            if(s.title.trim().isEmpty()) return false;
            weights.add(s.weight);
        }
        if(!StageRules.validWeights(weights)) return false;
        List<Group> all=read(c);
        for(int i=0;i<all.size();i++) if(group.id.equals(all.get(i).id)){
            all.set(i,group); write(c,all); return true;
        }
        all.add(0,group); write(c,all); return true;
    }
    static synchronized void setDone(Context c,String groupId,String stepId,boolean done) {
        Group g=find(c,groupId);
        if(g==null) return;
        List<Step> result=new ArrayList<>();
        for(Step s:g.steps) result.add(s.id.equals(stepId)?new Step(s.id,s.title,s.due,s.weight,done):s);
        put(c,new Group(g.id,g.title,g.manual,result));
    }
}

