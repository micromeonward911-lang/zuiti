package com.heunions.floatask;

import android.content.Context;
import android.content.SharedPreferences;

public final class Config {
    public static final String PREFS = "floatask";
    public static final String DEFAULT_BASE = "http://192.168.31.68:8080/v1";
    public static final String DEFAULT_MODEL = "Qwen3.8-Flash-Next NVIDIA-NVFP4";

    private Config() {}

    public static String base(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString("base", DEFAULT_BASE);
    }

    public static String model(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString("model", DEFAULT_MODEL);
    }

    public static void save(Context ctx, String base, String model) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("base", base.trim())
                .putString("model", model.trim())
                .apply();
    }
}
