package com.pcremote.app;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

public class PcRemoteWidgetProvider extends AppWidgetProvider {
    private static final String ACTION_WIDGET = "com.pcremote.app.WIDGET_ACTION";

    @Override
    public void onUpdate(Context context, AppWidgetManager mgr, int[] appWidgetIds) {
        Context strings = AppLanguage.localized(context);
        for (int id : appWidgetIds) {
            RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_pc_remote);
            rv.setTextViewText(R.id.w_play, strings.getString(R.string.widget_play));
            rv.setTextViewText(R.id.w_mute, strings.getString(R.string.widget_mute));
            rv.setTextViewText(R.id.w_lock, strings.getString(R.string.widget_lock));
            bind(context, rv, R.id.w_play, "key:media_play_pause", 101);
            bind(context, rv, R.id.w_mute, "key:volume_mute", 102);
            bind(context, rv, R.id.w_vol_up, "key:volume_up", 103);
            bind(context, rv, R.id.w_lock, "power:lock", 104);
            mgr.updateAppWidget(id, rv);
        }
    }

    private void bind(Context ctx, RemoteViews rv, int viewId, String action, int reqCode) {
        Intent i = new Intent(ctx, PcRemoteWidgetProvider.class);
        i.setAction(ACTION_WIDGET);
        i.putExtra("action", action);
        PendingIntent pi = PendingIntent.getBroadcast(
            ctx, reqCode, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        rv.setOnClickPendingIntent(viewId, pi);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_WIDGET.equals(intent.getAction())) {
            String act = intent.getStringExtra("action");
            if (act != null && !act.isEmpty()) {
                PcApi.runActionAsync(context, act);
            }
        }
    }
}
