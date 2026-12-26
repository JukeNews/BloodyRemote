package com.pcremote.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.Toast;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

final class AppUpdates {
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static final long DAY = 86_400_000L;
    private final Activity activity;
    private final SharedPreferences prefs;
    private boolean active;
    private UpdateFeed awaitingPermission;

    AppUpdates(Activity activity) {
        this.activity = activity;
        prefs = activity.getSharedPreferences("updates", 0);
    }

    LinearLayout card() {
        LinearLayout card = UiKit.card(activity);
        card.addView(UiKit.sectionTitle(activity, activity.getString(R.string.updates)));
        Switch auto = new Switch(activity);
        auto.setText(R.string.updates_auto);
        auto.setTextColor(UiKit.FG);
        auto.setMinimumHeight(UiKit.dp(activity, 52));
        auto.setSwitchPadding(UiKit.dp(activity, 12));
        auto.setChecked(enabled());
        auto.setOnCheckedChangeListener((button, enabled) ->
                prefs.edit().putBoolean("automatic", enabled).apply());
        card.addView(auto);
        card.addView(UiKit.row(activity, UiKit.btn(activity,
                activity.getString(R.string.updates_check), v -> check(true))));
        return card;
    }

    private boolean enabled() { return prefs.getBoolean("automatic", true); }
    private boolean visible() { return active && !activity.isFinishing() && !activity.isDestroyed(); }
    private void tell(int id) { Toast.makeText(activity, id, Toast.LENGTH_LONG).show(); }

    void pause() { active = false; }

    void resume() {
        active = true;
        if (awaitingPermission != null) {
            UpdateFeed feed = awaitingPermission;
            awaitingPermission = null;
            if (activity.getPackageManager().canRequestPackageInstalls()) install(feed);
            else tell(R.string.updates_denied);
            return;
        }
        long elapsed = System.currentTimeMillis() - prefs.getLong("checked", 0);
        if (enabled() && (elapsed < 0 || elapsed >= DAY)) check(false);
    }

    private void check(boolean manual) {
        if (!BUSY.compareAndSet(false, true)) {
            if (manual) tell(R.string.updates_busy);
            return;
        }
        if (manual) tell(R.string.updates_checking);
        new Thread(() -> {
            try {
                UpdateFeed feed = UpdateFeed.latest();
                int current = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionCode;
                activity.runOnUiThread(() -> {
                    BUSY.set(false);
                    if (!visible() || (!manual && !enabled())) return;
                    prefs.edit().putLong("checked", System.currentTimeMillis()).apply();
                    if (feed.build <= current) {
                        if (manual) tell(R.string.updates_current);
                        return;
                    }
                    new AlertDialog.Builder(activity)
                        .setTitle(R.string.updates_available)
                        .setMessage(activity.getString(R.string.updates_prompt, feed.version, feed.build))
                        .setPositiveButton(R.string.updates_download, (dialog, which) -> requestInstall(feed))
                        .setNegativeButton(android.R.string.cancel, null).show();
                });
            } catch (Exception failure) {
                fail(manual);
            }
        }, "ReleaseCheck").start();
    }

    private void requestInstall(UpdateFeed feed) {
        if (activity.getPackageManager().canRequestPackageInstalls()) {
            install(feed);
            return;
        }
        new AlertDialog.Builder(activity)
            .setMessage(R.string.updates_permission)
            .setPositiveButton(R.string.updates_settings, (d, w) -> {
                try {
                    awaitingPermission = feed;
                    activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + activity.getPackageName())));
                } catch (RuntimeException unavailable) {
                    awaitingPermission = null;
                    tell(R.string.updates_denied);
                }
            }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void install(UpdateFeed feed) {
        if (!BUSY.compareAndSet(false, true)) { tell(R.string.updates_busy); return; }
        tell(R.string.updates_downloading);
        new Thread(() -> {
            File temp = new File(activity.getCacheDir(), "pending.apk");
            try {
                Files.write(temp.toPath(), feed.download());
                PackageManager pm = activity.getPackageManager();
                PackageInfo installed = pm.getPackageInfo(activity.getPackageName(), PackageManager.GET_SIGNATURES);
                PackageInfo candidate = pm.getPackageArchiveInfo(temp.getPath(), PackageManager.GET_SIGNATURES);
                if (candidate == null || !installed.packageName.equals(candidate.packageName) ||
                        candidate.versionCode != feed.build || candidate.versionCode <= installed.versionCode ||
                        !feed.version.equals(candidate.versionName) || installed.signatures == null ||
                        installed.signatures.length == 0 || !Arrays.equals(installed.signatures, candidate.signatures))
                    throw new SecurityException();
                if (!temp.renameTo(UpdateProvider.file(activity))) throw new java.io.IOException();
                activity.runOnUiThread(() -> {
                    BUSY.set(false);
                    if (!visible()) return;
                    try {
                        activity.startActivity(new Intent(Intent.ACTION_VIEW)
                                .setDataAndType(UpdateProvider.URI, UpdateProvider.MIME)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                    } catch (RuntimeException unavailable) {
                        tell(R.string.updates_denied);
                    }
                });
            } catch (Exception failure) {
                temp.delete();
                fail(true);
            }
        }, "ReleaseDownload").start();
    }

    private void fail(boolean manual) {
        activity.runOnUiThread(() -> {
            BUSY.set(false);
            if (manual && visible()) tell(R.string.updates_failed);
        });
    }
}
