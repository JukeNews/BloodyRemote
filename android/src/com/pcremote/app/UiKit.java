package com.pcremote.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class UiKit {
    public static final int BG       = Color.parseColor("#0B0F17");
    public static final int SURFACE  = Color.parseColor("#131924");
    public static final int SURFACE2 = Color.parseColor("#1B2333");
    public static final int BORDER   = Color.parseColor("#242E42");
    public static final int FG       = Color.parseColor("#F1F5F9");
    public static final int MUTED    = Color.parseColor("#8B9BB4");
    public static final int ACCENT   = Color.parseColor("#3B82F6");
    public static final int OK       = Color.parseColor("#10B981");
    public static final int DANGER   = Color.parseColor("#F43F5E");
    public static final int DANGER_T = Color.parseColor("#FDA4AF");
    public static final int KOFI     = Color.parseColor("#FF5E5B");

    public static int dp(Context ctx, float v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable rounded(Context ctx, int fill, int stroke, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(ctx, radiusDp));
        if (stroke != 0) d.setStroke(dp(ctx, 1f), stroke);
        return d;
    }

    public static LinearLayout card(Context ctx) {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(rounded(ctx, SURFACE, BORDER, 16f));
        int p = dp(ctx, 14f);
        l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(ctx, 12f);
        l.setLayoutParams(lp);
        return l;
    }

    public static TextView sectionTitle(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(MUTED);
        tv.setTextSize(12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(ctx, 8f);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static Button makeButton(Context ctx, String text, int bg, int fg, int stroke, View.OnClickListener onClick) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(fg);
        b.setTextSize(14f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(rounded(ctx, bg, stroke, 12f));
        b.setMinimumHeight(dp(ctx, 46f));
        b.setPadding(dp(ctx, 10f), dp(ctx, 10f), dp(ctx, 10f), dp(ctx, 10f));
        b.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            if (onClick != null) onClick.onClick(v);
        });
        return b;
    }

    public static Button btn(Context ctx, String text, View.OnClickListener onClick) {
        return makeButton(ctx, text, SURFACE2, FG, BORDER, onClick);
    }

    public static Button primaryBtn(Context ctx, String text, View.OnClickListener onClick) {
        return makeButton(ctx, text, ACCENT, Color.WHITE, ACCENT, onClick);
    }

    public static Button dangerBtn(Context ctx, String text, View.OnClickListener onClick) {
        return makeButton(ctx, text, SURFACE2, DANGER_T, Color.parseColor("#55F43F5E"), onClick);
    }

    public static LinearLayout row(Context ctx, View... views) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rlp.bottomMargin = dp(ctx, 8f);
        r.setLayoutParams(rlp);
        for (int i = 0; i < views.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = dp(ctx, 8f);
            views[i].setLayoutParams(lp);
            r.addView(views[i]);
        }
        return r;
    }

    public static LinearLayout kofiSupportCard(Context ctx, View.OnClickListener onClick) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(rounded(ctx, Color.parseColor("#1A1F2E"), Color.parseColor("#55FF5E5B"), 14f));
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
        title.setText("Enjoying PC Remote?");
        title.setTextColor(FG);
        title.setTextSize(14f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(title);

        TextView sub = new TextView(ctx);
        sub.setText("Optional support for free open-source development — never required.");
        sub.setTextColor(MUTED);
        sub.setTextSize(12f);
        col.addView(sub);

        TextView pill = new TextView(ctx);
        pill.setText("Ko-fi");
        pill.setTextColor(Color.WHITE);
        pill.setTextSize(12f);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setBackground(rounded(ctx, KOFI, 0, 99f));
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
