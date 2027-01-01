package zuiti.floatask;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

public final class Theme {
    public static final String AUTO = "auto";
    public static final String DARK = "dark";
    public static final String LIGHT = "light";

    private Theme() {}

    public static String mode(Context ctx) {
        return ctx.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE)
                .getString("theme", DARK);
    }

    public static void setMode(Context ctx, String m) {
        ctx.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE)
                .edit().putString("theme", m).apply();
    }

    public static boolean dark(Context ctx) {
        String m = mode(ctx);
        if (DARK.equals(m)) return true;
        if (LIGHT.equals(m)) return false;
        return (ctx.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int panelBg(Context ctx) {
        return dark(ctx) ? Color.argb(246, 20, 22, 28) : Color.argb(240, 250, 250, 252);
    }

    public static int panelStroke(Context ctx) {
        return dark(ctx) ? Color.argb(61, 255, 255, 255) : Color.argb(40, 0, 0, 0);
    }

    public static int fieldBg(Context ctx) {
        return dark(ctx) ? Color.argb(20, 255, 255, 255) : Color.argb(14, 0, 0, 0);
    }

    public static int fieldStroke(Context ctx) {
        return dark(ctx) ? Color.argb(26, 255, 255, 255) : Color.argb(20, 0, 0, 0);
    }

    public static int text(Context ctx) {
        return dark(ctx) ? Color.WHITE : Color.rgb(24, 24, 28);
    }

    public static int subText(Context ctx) {
        return dark(ctx) ? Color.argb(150, 255, 255, 255) : Color.argb(150, 24, 24, 28);
    }

    public static int hint(Context ctx) {
        return dark(ctx) ? Color.argb(140, 255, 255, 255) : Color.argb(120, 24, 24, 28);
    }

    public static int primary() { return Color.rgb(255, 106, 0); }

    public static int accentText(Context ctx) {
        return dark(ctx) ? Color.argb(180, 255, 255, 255) : Color.argb(180, 24, 24, 28);
    }
}
