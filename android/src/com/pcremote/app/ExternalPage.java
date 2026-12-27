package com.pcremote.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;

final class ExternalPage {
    private static final String WINDOWS = "https://github.com/JukeNews/BloodyRemote/releases/latest";

    private ExternalPage() {}

    static void confirmWindowsServer(Activity activity) {
        new AlertDialog.Builder(activity)
            .setTitle(R.string.windows_question)
            .setMessage(R.string.windows_details)
            .setPositiveButton(R.string.open_yes, (d, which) -> open(activity, WINDOWS))
            .setNegativeButton(R.string.open_no, null)
            .setNeutralButton(R.string.copy_link, (d, which) -> copy(activity, WINDOWS))
            .show();
    }

    static void open(Activity activity, String url) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            new AlertDialog.Builder(activity)
                .setMessage(R.string.page_failed)
                .setPositiveButton(R.string.copy_link, (d, which) -> copy(activity, url))
                .setNegativeButton(R.string.close, null)
                .show();
        }
    }

    private static void copy(Activity activity, String url) {
        ClipboardManager clipboard = activity.getSystemService(ClipboardManager.class);
        if (clipboard != null) {
            try {
                clipboard.setPrimaryClip(ClipData.newPlainText(activity.getString(R.string.app_name), url));
                // Android 13 and later show their own clipboard confirmation.
                if (Build.VERSION.SDK_INT < 33) {
                    Toast.makeText(activity, R.string.link_copied, Toast.LENGTH_SHORT).show();
                }
                return;
            } catch (SecurityException blocked) {
                // Managed devices may disable clipboard access.
            }
        }
        Toast.makeText(activity, R.string.copy_failed, Toast.LENGTH_SHORT).show();
    }
}
