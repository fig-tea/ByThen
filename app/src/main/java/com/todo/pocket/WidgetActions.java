package com.todo.pocket;

import android.app.Activity;
import android.os.Bundle;

/** Handles stale activity PendingIntents until pinned widgets refresh after upgrade. */
public final class WidgetActions extends Activity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(state==null)WidgetCommandReceiver.handle(this,getIntent(),true);
        if(isTaskRoot())finishAndRemoveTask();else finish();
        overridePendingTransition(0,0);
    }
}
