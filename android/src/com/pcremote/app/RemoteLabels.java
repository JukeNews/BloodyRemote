package com.pcremote.app;

import android.content.Context;

/** Map built-in host text only. Preserve custom labels, filenames and action identifiers. */
final class RemoteLabels {
    private RemoteLabels() {}

    static String localize(Context context, String label) {
        switch (label) {
            case "Address Bar": return context.getString(R.string.address_bar);
            case "App Launcher": return context.getString(R.string.remote_launcher);
            case "Back": return context.getString(R.string.back);
            case "Black Screen": return context.getString(R.string.black_screen);
            case "Browse drives and folders, launch files on PC": return context.getString(R.string.remote_files_desc);
            case "Browser": return context.getString(R.string.remote_browser);
            case "Calculator": return context.getString(R.string.calculator);
            case "Captions": return context.getString(R.string.captions);
            case "Clipboard, undo/redo, desktop, and window switching": return context.getString(R.string.remote_macros_desc);
            case "Close Tab": return context.getString(R.string.close_tab);
            case "Close Win": return context.getString(R.string.close_window);
            case "Copy": return context.getString(R.string.copy);
            case "Cut": return context.getString(R.string.cut);
            case "Desktop": return context.getString(R.string.desktop);
            case "End (Esc)": return context.getString(R.string.end_slide);
            case "Enter": return context.getString(R.string.enter_key);
            case "Explorer": return context.getString(R.string.explorer);
            case "File Manager": return context.getString(R.string.remote_files);
            case "First": return context.getString(R.string.first);
            case "Forward": return context.getString(R.string.forward);
            case "Fullscreen": return context.getString(R.string.fullscreen);
            case "Global system volume and media transport": return context.getString(R.string.remote_media_desc);
            case "Hibernate": return context.getString(R.string.hibernate);
            case "Last": return context.getString(R.string.last);
            case "Left": return context.getString(R.string.left);
            case "Live desktop viewer with tap-to-click": return context.getString(R.string.remote_screen_desc);
            case "Lock PC": return context.getString(R.string.sc_lock);
            case "Lock, display off, sleep, hibernate, and log off": return context.getString(R.string.remote_power_desc);
            case "Log Off": return context.getString(R.string.logoff);
            case "Media & Volume": return context.getString(R.string.remote_media);
            case "Middle": return context.getString(R.string.middle);
            case "Monitor Off": return context.getString(R.string.monitor_off);
            case "Mute": return context.getString(R.string.widget_mute);
            case "New Tab": return context.getString(R.string.new_tab);
            case "Next": return context.getString(R.string.next);
            case "Next Slide": return context.getString(R.string.next_slide);
            case "Next Tab": return context.getString(R.string.next_tab);
            case "Notepad": return context.getString(R.string.notepad);
            case "Numeric keypad with operators and Enter": return context.getString(R.string.remote_numpad_desc);
            case "Numpad": return context.getString(R.string.remote_numpad);
            case "Paste": return context.getString(R.string.paste);
            case "Play / Pause": return context.getString(R.string.sc_play_pause);
            case "Play, seek ±10s, captions, theater, and fullscreen": return context.getString(R.string.remote_youtube_desc);
            case "Playback, shuffle, repeat, and track volume": return context.getString(R.string.remote_spotify_desc);
            case "Power & System": return context.getString(R.string.remote_power);
            case "Presentation": return context.getString(R.string.remote_presentation);
            case "Prev": return context.getString(R.string.prev);
            case "Prev Slide": return context.getString(R.string.prev_slide);
            case "Prev Tab": return context.getString(R.string.prev_tab);
            case "Quick-launch Windows apps": return context.getString(R.string.remote_launcher_desc);
            case "Redo": return context.getString(R.string.redo);
            case "Reload": return context.getString(R.string.reload);
            case "Reopen": return context.getString(R.string.reopen);
            case "Repeat": return context.getString(R.string.repeat_track);
            case "Right": return context.getString(R.string.right);
            case "Screen Mirror": return context.getString(R.string.remote_screen);
            case "Search": return context.getString(R.string.search);
            case "Select All": return context.getString(R.string.select_all);
            case "Settings": return context.getString(R.string.settings);
            case "Shortcuts & Macros": return context.getString(R.string.remote_macros);
            case "Shuffle": return context.getString(R.string.shuffle);
            case "Sleep": return context.getString(R.string.sleep);
            case "Slide deck controls, black screen, and navigation": return context.getString(R.string.remote_presentation_desc);
            case "Snip": return context.getString(R.string.snip);
            case "Space": return context.getString(R.string.space);
            case "Spotify & Music": return context.getString(R.string.remote_spotify);
            case "Start (F5)": return context.getString(R.string.start_slide);
            case "Stop": return context.getString(R.string.stop);
            case "Sub-ms UDP trackpad, multitouch scroll, and full keyboard": return context.getString(R.string.remote_pad_desc);
            case "Switch App": return context.getString(R.string.switch_app);
            case "Tabs, history, zoom, and address bar": return context.getString(R.string.remote_browser_desc);
            case "Task Manager": return context.getString(R.string.task_manager);
            case "Task Mgr": return context.getString(R.string.task_mgr);
            case "Task View": return context.getString(R.string.task_view);
            case "Theater": return context.getString(R.string.theater);
            case "Touchpad & Keyboard": return context.getString(R.string.remote_pad);
            case "Undo": return context.getString(R.string.undo);
            case "YouTube & Video": return context.getString(R.string.remote_youtube);
            default: return label;
        }
    }
}
