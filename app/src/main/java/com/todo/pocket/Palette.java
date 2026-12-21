package com.todo.pocket;

import android.content.Context;
import android.content.res.Configuration;

final class Palette {
    final boolean night;
    final int bg, ink, muted, line, accent, addSurface, addInk, ripple, overdue, circle;
    Palette(Context c) {
        night = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        bg = night ? 0xff202124 : 0xffedf1f8;
        ink = night ? 0xfff4f1eb : 0xff202b3f;
        muted = night ? 0xffb6b6bc : 0xff52627a;
        line = night ? 0xff37393f : 0xffd7deea;
        accent = night ? 0xff2e49b6 : 0xff002fd1;
        addSurface = night ? accent : 0xffdce5ff;
        addInk = night ? 0xffffffff : accent;
        ripple = night ? 0x20ffffff : 0x18002fd1;
        overdue = night ? 0xffffaaa0 : 0xffa6372c;
        circle = night ? 0xffa1a2ac : 0xff68758a;
    }
}
