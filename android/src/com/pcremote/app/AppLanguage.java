package com.pcremote.app;

import android.app.Activity;
import android.app.LocaleManager;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;

final class AppLanguage {
    private AppLanguage() {}

    static Context localized(Context base) {
        if (Build.VERSION.SDK_INT >= 33) return base;
        String saved = base.getSharedPreferences("bloody_ui", 0).getString("language", "");
        if (saved.isEmpty()) return base;
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocales(LocaleList.forLanguageTags(saved));
        return base.createConfigurationContext(config);
    }

    static boolean spanish(Context context) {
        return "es".equals(context.getResources().getConfiguration().getLocales().get(0).getLanguage());
    }

    static void select(Activity activity, String language) {
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager.class)
                .setApplicationLocales(LocaleList.forLanguageTags(language));
        } else {
            activity.getSharedPreferences("bloody_ui", 0).edit().putString("language", language).apply();
            activity.recreate();
        }
    }

    static void refreshWidgets(Context context) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(context);
        if (mgr == null) return;
        int[] ids = mgr.getAppWidgetIds(new ComponentName(context, PcRemoteWidgetProvider.class));
        if (ids.length > 0) new PcRemoteWidgetProvider().onUpdate(context, mgr, ids);
    }
}
