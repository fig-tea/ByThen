package com.todo.pocket;

import android.content.Context;

/** The App owns the setting. Widget renderers only read it. */
final class AppTheme {
    static final String KEY="preview_skin";

    private AppTheme(){}

    static String current(Context context){
        return "blue".equals(TaskStore.prefs(context).getString(KEY,"mint"))?"blue":"mint";
    }

    static boolean isBlue(Context context){return "blue".equals(current(context));}

    static int background(Context context){
        return context.getColor(isBlue(context)?R.color.app_blue_bg:R.color.app_mint_bg);
    }
}
