package com.todo.pocket;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

public final class Reminders extends BroadcastReceiver {
    private static final String ALARM = "com.todo.pocket.REMIND";
    private static final String CHANNEL = "todo_reminders";
    private static final int FLAGS = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;

    static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "待办提醒", NotificationManager.IMPORTANCE_DEFAULT);
            c.getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }
    static boolean allowed(Context c) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            return false;
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        if (!manager.areNotificationsEnabled()) return false;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
            if (channel != null && channel.getImportance() == NotificationManager.IMPORTANCE_NONE) return false;
        }
        return true;
    }
    private static Uri key(String id) {
        return Uri.parse("pockettodo://reminder/" + id);
    }
    static void sync(Context c, TaskStore.Task t) {
        Intent intent = new Intent(c, Reminders.class).setAction(ALARM).setData(key(t.id)).putExtra("id",t.id);
        PendingIntent pi = PendingIntent.getBroadcast(c,0,intent,FLAGS);
        AlarmManager manager = c.getSystemService(AlarmManager.class);
        manager.cancel(pi);
        c.getSystemService(NotificationManager.class).cancel(t.id,0);
        if (t.done || t.reminder <= System.currentTimeMillis()) return;
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,t.reminder,pi);
    }
    @Override public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action) ||
            Intent.ACTION_TIME_CHANGED.equals(action)) {
            for (TaskStore.Task t : TaskStore.read(c)) sync(c,t);
            TodoWidget.refresh(c);
            return;
        }
        if (!ALARM.equals(action)) return;
        TaskStore.Task t = TaskStore.find(c,intent.getStringExtra("id"));
        if (t == null || t.done || t.reminder == 0 || t.reminder > System.currentTimeMillis()) return;
        ensureChannel(c);
        if (!allowed(c)) return;
        PendingIntent open = PendingIntent.getActivity(c,0,
            new Intent(c,MainActivity.class).setAction(MainActivity.OPEN_TASK).setData(key(t.id))
                .putExtra("id",t.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),FLAGS);
        Notification.Builder n = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c,CHANNEL) : new Notification.Builder(c);
        n.setSmallIcon(R.drawable.notification_icon)
            .setContentTitle(t.title).setContentText(t.deadline > 0 ? "截止 " + MainActivity.format(t.deadline,"MM/dd HH:mm") : "待办提醒")
            .setContentIntent(open).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE);
        if (Build.VERSION.SDK_INT < 26) n.setDefaults(Notification.DEFAULT_ALL);
        try { c.getSystemService(NotificationManager.class).notify(t.id,0,n.build()); }
        catch (SecurityException ignored) { /* Permission can be revoked between check and delivery. */ }
    }
}
