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
    // Active palette (set by applyTheme before any UI is built)
    public static int BG, SURFACE, SURFACE2, BORDER, FG, MUTED, ACCENT, ON_ACCENT;
    public static boolean LIGHT = false;
    public static final int OK       = Color.parseColor("#10B981");
    public static final int DANGER   = Color.parseColor("#F43F5E");
    public static final int DANGER_T = Color.parseColor("#FDA4AF");
    public static final int KOFI     = Color.parseColor("#FF5E5B");

    public static final class Theme {
        public final String name, bg, surface, surface2, border, fg, muted, accent, onAccent;
        public final boolean light;
        Theme(String name, String bg, String surface, String surface2, String border,
              String fg, String muted, String accent, String onAccent, boolean light) {
            this.name = name; this.bg = bg; this.surface = surface; this.surface2 = surface2;
            this.border = border; this.fg = fg; this.muted = muted; this.accent = accent;
            this.onAccent = onAccent; this.light = light;
        }
    }

    // Index 0 = default (Obsidian + Blood Crimson)
    public static final Theme[] THEMES = {
        new Theme("Crimson",  "#0B0D12", "#13161E", "#1B1F2A", "#2A2F3D", "#F8FAFC", "#94A3B8", "#E11D48", "#FFFFFF", false),
        new Theme("Arterial", "#0C0C0E", "#151517", "#1F1F23", "#2E2E34", "#F4F4F5", "#A1A1AA", "#F43F5E", "#FFFFFF", false),
        new Theme("Venous",   "#080B16", "#0F1424", "#161D33", "#232D4A", "#EEF1FB", "#8C97B8", "#4F6BFF", "#FFFFFF", false),
        new Theme("Plasma",   "#0F0C06", "#18140B", "#231D10", "#3A3019", "#FBF5E6", "#B5A580", "#F5B82E", "#1A1204", false),
        new Theme("Clot",     "#070304", "#0F0607", "#170A0C", "#2A1014", "#E9D9DB", "#8E6E72", "#9E1B32", "#FFFFFF", false),
        new Theme("AB-",      "#0D0810", "#160E1B", "#201427", "#35213F", "#F5EDF8", "#A891B3", "#C0306B", "#FFFFFF", false),
        new Theme("Marrow",   "#F6EFE6", "#FFFFFF", "#F1E6DA", "#E0CFC0", "#2A1416", "#7D6460", "#B3122A", "#FFFFFF", true),
    };

    private static final String PREFS = "bloody_ui";
    private static final String KEY_THEME = "theme";

    public static int themeIndex(Context ctx) {
        int i = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_THEME, 0);
        return (i < 0 || i >= THEMES.length) ? 0 : i;
    }

    public static void setTheme(Context ctx, int idx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_THEME, idx).apply();
    }

    public static void applyTheme(Context ctx) {
        Theme t = THEMES[themeIndex(ctx)];
        BG = Color.parseColor(t.bg);
        SURFACE = Color.parseColor(t.surface);
        SURFACE2 = Color.parseColor(t.surface2);
        BORDER = Color.parseColor(t.border);
        FG = Color.parseColor(t.fg);
        MUTED = Color.parseColor(t.muted);
        ACCENT = Color.parseColor(t.accent);
        ON_ACCENT = Color.parseColor(t.onAccent);
        LIGHT = t.light;
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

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
        b.setMinimumHeight(dp(ctx, 48f));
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
        return makeButton(ctx, text, ACCENT, ON_ACCENT, ACCENT, onClick);
    }

    public static Button dangerBtn(Context ctx, String text, View.OnClickListener onClick) {
        return makeButton(ctx, text, SURFACE2, LIGHT ? DANGER : DANGER_T, Color.parseColor("#55F43F5E"), onClick);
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

    static String themeName(Context context, int index) {
        int[] names = {R.string.theme_crimson, R.string.theme_arterial, R.string.theme_venous,
            R.string.theme_plasma, R.string.theme_clot, R.string.theme_ab, R.string.theme_marrow};
        return context.getString(names[index]);
    }

    static View preference(Context context, int title, String value, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 52));
        row.setFocusable(true);
        row.setOnClickListener(click);
        row.setContentDescription(context.getString(title) + ", " + value);
        TextView label = new TextView(context);
        label.setText(title);
        label.setTextSize(16);
        label.setTextColor(FG);
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView current = new TextView(context);
        current.setText(value + "  ›");
        current.setTextColor(LIGHT ? ACCENT : FG);
        current.setTextSize(15);
        current.setGravity(Gravity.END);
        row.addView(current, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        android.util.TypedValue ripple = new android.util.TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)) {
            row.setForeground(context.getDrawable(ripple.resourceId));
        }
        return row;
    }

    public static LinearLayout kofiSupportCard(Context ctx, View.OnClickListener onClick) {
        return supportCard(ctx, ctx.getString(R.string.kofi_heading),
            ctx.getString(R.string.kofi_body),
            "Ko-fi", KOFI, onClick);
    }

    public static LinearLayout gofundmeSupportCard(Context ctx, View.OnClickListener onClick) {
        return supportCard(ctx, ctx.getString(R.string.gfm_heading),
            ctx.getString(R.string.gfm_body),
            "GoFundMe", Color.parseColor("#02A95C"), onClick);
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
