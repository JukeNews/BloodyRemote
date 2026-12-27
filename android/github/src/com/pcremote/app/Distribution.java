package com.pcremote.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import static com.pcremote.app.UiKit.*;

final class Distribution {
    private final Activity activity;
    private final AppUpdates updates;

    Distribution(Activity activity) {
        this.activity = activity;
        updates = new AppUpdates(activity);
    }

    void resume() { updates.resume(); }
    void pause() { updates.pause(); }

    void addSettings(LinearLayout wrap) {
        wrap.addView(updates.card());
        wrap.addView(sectionTitle(activity, activity.getString(R.string.support)));
        wrap.addView(supportCard(activity, activity.getString(R.string.gfm_heading),
            activity.getString(R.string.gfm_body), "GoFundMe", Color.parseColor("#02A95C"),
            v -> ExternalPage.open(activity, "https://gofund.me/267a0abd9")));
        wrap.addView(supportCard(activity, activity.getString(R.string.kofi_heading),
            activity.getString(R.string.kofi_body), "Ko-fi", Color.parseColor("#FF5E5B"),
            v -> ExternalPage.open(activity, "https://ko-fi.com/juke")));
    }

    private static LinearLayout supportCard(Context ctx, String heading, String body, String badge, int color, View.OnClickListener onClick) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(rounded(ctx, SURFACE, withAlpha(color, 0x55), 14f));
        int p = dp(ctx, 14f);
        box.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(ctx, 12f);
        box.setLayoutParams(lp);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(ctx);
        title.setText(heading);
        title.setTextColor(FG);
        title.setTextSize(14f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(title);

        TextView sub = new TextView(ctx);
        sub.setText(body);
        sub.setTextColor(MUTED);
        sub.setTextSize(12f);
        col.addView(sub);

        TextView pill = new TextView(ctx);
        pill.setText(badge);
        pill.setTextColor(Color.WHITE);
        pill.setTextSize(12f);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setBackground(rounded(ctx, color, 0, 99f));
        pill.setPadding(dp(ctx, 14f), dp(ctx, 7f), dp(ctx, 14f), dp(ctx, 7f));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        plp.leftMargin = dp(ctx, 10f);
        pill.setLayoutParams(plp);

        box.addView(col);
        box.addView(pill);
        box.setOnClickListener(onClick);
        return box;
    }
}
