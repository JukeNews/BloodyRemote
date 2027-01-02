use serde::{Deserialize, Serialize};

use crate::ffi;

#[derive(Serialize)]
pub struct RemoteButton {
    pub id: String,
    pub label: String,
    pub icon: String,
    pub action: String,
    pub color: String,
}

#[derive(Serialize)]
pub struct RemoteRow {
    pub buttons: Vec<RemoteButton>,
}

#[derive(Serialize)]
pub struct RemoteDef {
    pub id: String,
    pub name: String,
    pub category: String,
    pub description: String,
    pub kind: String,
    pub rows: Vec<RemoteRow>,
}

#[derive(Serialize)]
pub struct RemotesResp {
    pub ok: bool,
    pub remotes: Vec<RemoteDef>,
}

#[derive(Deserialize)]
pub struct RunActionReq {
    #[allow(dead_code)]
    pub remote_id: String,
    pub action: String,
    #[allow(dead_code)]
    #[serde(default)]
    pub arg: String,
}

fn btn(label: &str, action: &str) -> RemoteButton {
    RemoteButton {
        id: action.to_string(),
        label: label.to_string(),
        icon: String::new(),
        action: action.to_string(),
        color: String::new(),
    }
}

fn row(buttons: Vec<RemoteButton>) -> RemoteRow {
    RemoteRow { buttons }
}

pub fn builtin_remotes() -> Vec<RemoteDef> {
    vec![
        RemoteDef {
            id: "basic_input".into(),
            name: "Touchpad & Keyboard".into(),
            category: "input".into(),
            description: "Sub-ms UDP trackpad, multitouch scroll, and full keyboard".into(),
            kind: "touchpad".into(),
            rows: vec![
                row(vec![
                    btn("Left", "mouse:left"),
                    btn("Middle", "mouse:middle"),
                    btn("Right", "mouse:right"),
                ]),
                row(vec![
                    btn("Esc", "key:esc"),
                    btn("Tab", "key:tab"),
                    btn("Win", "key:win"),
                    btn("Enter", "key:enter"),
                ]),
            ],
        },
        RemoteDef {
            id: "media".into(),
            name: "Media & Volume".into(),
            category: "media".into(),
            description: "Global system volume and media transport".into(),
            kind: "grid".into(),
            rows: vec![
                row(vec![
                    btn("Vol -", "key:volume_down"),
                    btn("Mute", "key:volume_mute"),
                    btn("Vol +", "key:volume_up"),
                ]),
                row(vec![
                    btn("Prev", "key:media_prev"),
                    btn("Play / Pause", "key:media_play_pause"),
                    btn("Next", "key:media_next"),
                ]),
                row(vec![
                    btn("Stop", "key:media_stop"),
                    btn("Space", "key:space"),
                    btn("Fullscreen", "key:f11"),
                ]),
            ],
        },
        RemoteDef {
            id: "youtube".into(),
            name: "YouTube & Video".into(),
            category: "media".into(),
            description: "Play, seek ±10s, captions, theater, and fullscreen".into(),
            kind: "grid".into(),
            rows: vec![
                row(vec![
                    btn("-10s", "key:j"),
                    btn("Play / Pause", "key:k"),
                    btn("+10s", "key:l"),
                ]),
                row(vec![
                    btn("-5s", "key:left"),
                    btn("Mute", "key:m"),
                    btn("+5s", "key:right"),
                ]),
                row(vec![
                    btn("Captions", "key:c"),
                    btn("Theater", "key:t"),
                    btn("Fullscreen", "key:f"),
                ]),
                row(vec![
                    btn("Prev", "combo:shift+p"),
                    btn("Mini", "key:i"),
                    btn("Next", "combo:shift+n"),
                ]),
            ],
        },
        RemoteDef {
            id: "spotify".into(),
            name: "Spotify & Music".into(),
            category: "media".into(),
            description: "Playback, shuffle, repeat, and track volume".into(),
            kind: "grid".into(),
            rows: vec![
                row(vec![
                    btn("Vol -", "combo:ctrl+down"),
                    btn("Mute", "key:volume_mute"),
                    btn("Vol +", "combo:ctrl+up"),
                ]),
                row(vec![
                    btn("Prev", "combo:ctrl+left"),
                    btn("Play / Pause", "key:space"),
                    btn("Next", "combo:ctrl+right"),
                ]),
                row(vec![
                    btn("Shuffle", "combo:ctrl+s"),
                    btn("Repeat", "combo:ctrl+r"),
                    btn("Search", "combo:ctrl+l"),
                ]),
            ],
        },
        RemoteDef {
            id: "power".into(),
            name: "Power & System".into(),
            category: "system".into(),
            description: "Lock, display off, sleep, hibernate, log off, and safely shut down"
                .into(),
            kind: "grid".into(),
            rows: vec![
                row(vec![
                    btn("Lock PC", "power:lock"),
                    btn("Monitor Off", "power:monitor_off"),
                ]),
                row(vec![
                    btn("Sleep", "power:sleep"),
                    btn("Hibernate", "power:hibernate"),
                ]),
                row(vec![
                    btn("Log Off", "power:logoff"),
                    btn("Shut Down", "power:shutdown"),
                ]),
            ],
        },
        RemoteDef {
            id: "file_manager".into(),
            name: "File Manager".into(),
            category: "utility".into(),
            description: "Browse drives and folders, launch files on PC".into(),
            kind: "files".into(),
            rows: vec![],
        },
        RemoteDef {
            id: "screen_mirror".into(),
            name: "Screen Mirror".into(),
            category: "utility".into(),
            description: "Live desktop viewer with tap-to-click".into(),
            kind: "screen".into(),
            rows: vec![],
        },
        RemoteDef {
            id: "browser".into(),
            name: "Browser".into(),
            category: "apps".into(),
            description: "Tabs, history, zoom, and address bar".into(),
            kind: "grid".into(),
            rows: vec![
                row(vec![
                    btn("Back", "combo:alt+left"),
                    btn("Reload", "combo:ctrl+r"),
                    btn("Forward", "combo:alt+right"),
                ]),
                row(vec![
                    btn("New Tab", "combo:ctrl+t"),
                    btn("Close Tab", "combo:ctrl+w"),
                    btn("Reopen", "combo:ctrl+shift+t"),
                ]),
                row(vec![
                    btn("Prev Tab", "combo:ctrl+pageup"),
                    btn("Address Bar", "combo:ctrl+l"),
                    btn("Next Tab", "combo:ctrl+pagedown"),
                ]),
                row(vec![
                    btn("Zoom -", "combo:ctrl+minus"),
                    btn("100%", "combo:ctrl+0"),
                    btn("Zoom +", "combo:ctrl+plus"),
                ]),
            ],
        },
        RemoteDef {
            id: "presentation".into(),
            name: "Presentation".into(),
            category: "productivity".into(),
            description: "Slide deck controls, black screen, and navigation".into(),
            kind: "grid".into(),
            rows: vec![
                row(vec![
                    btn("Start (F5)", "key:f5"),
                    btn("Black Screen", "key:b"),
                    btn("End (Esc)", "key:esc"),
                ]),
                row(vec![
                    btn("Prev Slide", "key:left"),
                    btn("Next Slide", "key:right"),
                ]),
                row(vec![btn("First", "key:home"), btn("Last", "key:end")]),
            ],
        },
        RemoteDef {
            id: "macros".into(),
            name: "Shortcuts & Macros".into(),
            category: "system".into(),
            description: "Clipboard, undo/redo, desktop, and window switching".into(),
            kind: "grid".into(),
            rows: vec![
                row(vec![
                    btn("Copy", "combo:ctrl+c"),
                    btn("Cut", "combo:ctrl+x"),
                    btn("Paste", "combo:ctrl+v"),
                ]),
                row(vec![
                    btn("Undo", "combo:ctrl+z"),
                    btn("Redo", "combo:ctrl+y"),
                    btn("Select All", "combo:ctrl+a"),
                ]),
                row(vec![
                    btn("Desktop", "combo:win+d"),
                    btn("Switch App", "combo:alt+tab"),
                    btn("Task View", "combo:win+tab"),
                ]),
                row(vec![
                    btn("Snip", "combo:win+shift+s"),
                    btn("Task Mgr", "combo:ctrl+shift+esc"),
                    btn("Close Win", "combo:alt+f4"),
                ]),
            ],
        },
        RemoteDef {
            id: "numpad".into(),
            name: "Numpad".into(),
            category: "input".into(),
            description: "Numeric keypad with operators and Enter".into(),
            kind: "grid".into(),
            rows: vec![
                row(vec![
                    btn("7", "key:7"),
                    btn("8", "key:8"),
                    btn("9", "key:9"),
                    btn("⌫", "key:backspace"),
                ]),
                row(vec![
                    btn("4", "key:4"),
                    btn("5", "key:5"),
                    btn("6", "key:6"),
                    btn("-", "key:minus"),
                ]),
                row(vec![
                    btn("1", "key:1"),
                    btn("2", "key:2"),
                    btn("3", "key:3"),
                    btn("+", "key:plus"),
                ]),
                row(vec![
                    btn("0", "key:0"),
                    btn("Tab", "key:tab"),
                    btn("Enter", "key:enter"),
                ]),
            ],
        },
        RemoteDef {
            id: "launcher".into(),
            name: "App Launcher".into(),
            category: "apps".into(),
            description: "Quick-launch Windows apps".into(),
            kind: "grid".into(),
            rows: vec![
                row(vec![
                    btn("Explorer", "launch:explorer.exe"),
                    btn("Notepad", "launch:notepad.exe"),
                    btn("Calculator", "launch:calc.exe"),
                ]),
                row(vec![
                    btn("Terminal", "launch:wt.exe"),
                    btn("Task Manager", "launch:taskmgr.exe"),
                    btn("Settings", "launch:ms-settings:"),
                ]),
            ],
        },
    ]
}

pub fn lookup_combo_key(tok: &str) -> Option<u16> {
    if tok.len() == 1 {
        let ch = tok.as_bytes()[0];
        if ch.is_ascii_lowercase() {
            return Some((ch - 32) as u16);
        }
        if ch.is_ascii_uppercase() || ch.is_ascii_digit() {
            return Some(ch as u16);
        }
    }
    match tok {
        "plus" => Some(0xBB),
        "minus" => Some(0xBD),
        _ => ffi::lookup_vk(tok),
    }
}

pub fn run_combo(combo: &str) -> i32 {
    let mut vks = Vec::new();
    for part in combo.split('+') {
        match lookup_combo_key(part) {
            Some(vk) => vks.push(vk),
            None => return 0,
        }
    }
    if vks.is_empty() {
        return 0;
    }
    let mut total = 0;
    for &vk in &vks {
        total += ffi::key_vk(vk, 1);
    }
    for &vk in vks.iter().rev() {
        total += ffi::key_vk(vk, 2);
    }
    total
}

const ALLOWED_LAUNCH_TARGETS: &[&str] = &[
    "explorer.exe",
    "notepad.exe",
    "calc.exe",
    "wt.exe",
    "taskmgr.exe",
    "ms-settings:",
];

pub fn is_allowed_launch_target(target: &str) -> bool {
    ALLOWED_LAUNCH_TARGETS.contains(&target)
}

pub fn dispatch_remote_action(action: &str) -> i32 {
    if let Some(name) = action.strip_prefix("key:") {
        return match lookup_combo_key(name) {
            Some(vk) => ffi::key_vk(vk, 0),
            None => 0,
        };
    }
    if let Some(combo) = action.strip_prefix("combo:") {
        return run_combo(combo);
    }
    if let Some(btn_name) = action.strip_prefix("mouse:") {
        return ffi::mouse_button(ffi::lookup_button(btn_name), 0);
    }
    if let Some(pwr) = action.strip_prefix("power:") {
        let kind = ffi::lookup_power(pwr);
        return if kind == 0 {
            0
        } else {
            ffi::power_action(kind)
        };
    }
    if let Some(target) = action.strip_prefix("launch:") {
        if !is_allowed_launch_target(target) {
            return 0;
        }
        return ffi::shell_open(target);
    }
    0
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn remotes_and_combos() {
        assert_eq!(builtin_remotes().len(), 12);
        assert_eq!(lookup_combo_key("c"), Some(0x43));
        assert_eq!(lookup_combo_key("ctrl"), Some(0x11));
        assert_eq!(lookup_combo_key("plus"), Some(0xBB));
        assert!(is_allowed_launch_target("notepad.exe"));
        assert!(!is_allowed_launch_target("cmd.exe"));
        assert!(!is_allowed_launch_target("\\\\evil\\share\\payload.exe"));
    }
}
