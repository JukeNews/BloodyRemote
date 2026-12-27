package com.pcremote.app;

import android.app.Activity;
import android.widget.LinearLayout;
import android.widget.TextView;

// Only the system store handles updates in this package.
final class Distribution {
    private final Activity activity;

    Distribution(Activity activity) { this.activity = activity; }
    void resume() {}
    void pause() {}

    void addSettings(LinearLayout wrap) {
        LinearLayout privacy = UiKit.card(activity);
        TextView notice = new TextView(activity);
        notice.setText(R.string.trusted_network);
        notice.setTextColor(UiKit.FG);
        notice.setPadding(0, 0, 0, UiKit.dp(activity, 12));
        privacy.addView(notice);
        privacy.addView(UiKit.btn(activity, activity.getString(R.string.privacy_policy),
            v -> ExternalPage.open(activity, "https://github.com/JukeNews/BloodyRemote/blob/main/android/play/PRIVACY.md")));
        wrap.addView(privacy);
    }
}
