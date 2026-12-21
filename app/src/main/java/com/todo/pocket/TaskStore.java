package com.todo.pocket;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class TaskStore {
    static final class Task {
        final String id, title;
        final boolean done;
        final long deadline, reminder;
        Task(String id, String title, boolean done, long deadline, long reminder) {
            this.id = id; this.title = title; this.done = done;
            this.deadline = deadline; this.reminder = reminder;
        }
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("tasks", Context.MODE_PRIVATE);
    }

    static List<Task> read(Context c) {
        List<Task> tasks = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs(c).getString("items", "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.optJSONObject(i);
                if (o != null && o.has("id") && o.has("title"))
                    tasks.add(new Task(o.getString("id"), o.getString("title"), o.optBoolean("done"), o.optLong("deadline"), o.optLong("reminder")));
            }
        } catch (JSONException ignored) {}
        return tasks;
    }

    private static void save(Context c, List<Task> tasks) {
        JSONArray array = new JSONArray();
        for (Task t : tasks) {
            JSONObject o = new JSONObject();
            try { o.put("id", t.id); o.put("title", t.title); o.put("done", t.done); o.put("deadline", t.deadline); o.put("reminder", t.reminder); }
            catch (JSONException impossible) { throw new IllegalStateException(impossible); }
            array.put(o);
        }
        prefs(c).edit().putString("items", array.toString()).apply();
        TodoWidget.refresh(c);
    }

    static synchronized void replaceFromPreview(Context c, List<Task> next) {
        List<Task> old = read(c);
        java.util.Map<String,Task> byId = new java.util.HashMap<>();
        for (Task t : old) byId.put(t.id,t);
        save(c,next);
        for (Task t : next) {
            Task before = byId.remove(t.id);
            if (before == null || before.done != t.done || before.reminder != t.reminder ||
                before.deadline != t.deadline || !before.title.equals(t.title)) Reminders.sync(c,t);
        }
        for (Task deleted : byId.values()) Reminders.sync(c,new Task(deleted.id,deleted.title,true,0,0));
    }

    static Task find(Context c, String id) {
        if (id == null) return null;
        for (Task t : read(c)) if (id.equals(t.id)) return t;
        return null;
    }

    static synchronized Task put(Context c, String id, String title, long due, long remind) {
        List<Task> tasks = read(c);
        if (id == null) {
            Task t = new Task(UUID.randomUUID().toString(), title, false, due, remind);
            tasks.add(0, t);
            save(c, tasks);
            Reminders.sync(c, t);
            return t;
        }
        for (int i = 0; i < tasks.size(); i++) {
            Task before = tasks.get(i);
            if (id.equals(before.id)) {
                Task t = new Task(id, title, before.done, due, remind);
                tasks.set(i,t);
                save(c,tasks);
                Reminders.sync(c,t);
                return t;
            }
        }
        return null;
    }

    static synchronized void setDone(Context c, String id, boolean done) {
        List<Task> tasks = read(c);
        for (int i = 0; i < tasks.size(); i++) {
            Task t = tasks.get(i);
            if (t.id.equals(id)) {
                if (t.done != done) {
                    Task changed = new Task(t.id, t.title, done, t.deadline, t.reminder);
                    tasks.set(i, changed);
                    save(c, tasks);
                    Reminders.sync(c, changed);
                }
                return;
            }
        }
    }
}
