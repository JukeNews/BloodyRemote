#![allow(dead_code)]

extern "C" {
    fn pcr_mouse_move(dx: i32, dy: i32) -> i32;
    fn pcr_mouse_button(button: i32, action: i32) -> i32;
    fn pcr_mouse_scroll(dx: i32, dy: i32) -> i32;
    fn pcr_mouse_abs_click(x: i32, y: i32, button: i32) -> i32;
    fn pcr_key_vk(vk: u16, action: i32) -> i32;
    fn pcr_key_unicode(code_unit: u16) -> i32;
    fn pcr_power_action(kind: i32) -> i32;
    fn pcr_screen_width() -> i32;
    fn pcr_screen_height() -> i32;
    fn pcr_cursor_x() -> i32;
    fn pcr_cursor_y() -> i32;
    fn pcr_logical_drives() -> u32;
    fn pcr_shell_open(utf8: *const u8, len: usize) -> i32;
    fn pcr_capture_screen_rgba(out_rgba: *mut u8, dst_w: i32, dst_h: i32) -> i32;
    fn pcr_clipboard_get(out_utf8: *mut u8, max_len: i32) -> i32;
    fn pcr_clipboard_set(utf8: *const u8, len: usize) -> i32;
    fn pcr_hostname(out_utf8: *mut u8, max_len: i32) -> i32;
    fn pcr_start_udp_services(http_port: u16) -> i32;
    fn pcr_start_tls(http_port: u16) -> i32;
    fn pcr_udp_register_token(tok: *const u8, len: usize) -> i32;
    fn pcr_is_text_cursor() -> i32;
    fn pcr_is_paused() -> i32;
    fn pcr_tray_start(port: u16, pin_utf8: *const u8, pin_len: usize) -> i32;
    fn pcr_tray_set_stats(active_conns: i32, total_paired: i32) -> i32;
    fn pcr_log_line(utf8: *const u8, len: usize) -> i32;
    fn pcr_lan_ip(out_utf8: *mut u8, max_len: i32) -> i32;
    fn pcr_platform_id(out_utf8: *mut u8, max_len: i32) -> i32;
    fn pcr_home_dir(out_utf8: *mut u8, max_len: i32) -> i32;
}

pub fn mouse_move(dx: i32, dy: i32) -> i32 {
    unsafe { pcr_mouse_move(dx, dy) }
}
pub fn mouse_button(button: i32, action: i32) -> i32 {
    unsafe { pcr_mouse_button(button, action) }
}
pub fn mouse_scroll(dx: i32, dy: i32) -> i32 {
    unsafe { pcr_mouse_scroll(dx, dy) }
}
pub fn mouse_abs_click(x: i32, y: i32, button: i32) -> i32 {
    unsafe { pcr_mouse_abs_click(x, y, button) }
}
pub fn key_vk(vk: u16, action: i32) -> i32 {
    unsafe { pcr_key_vk(vk, action) }
}
pub fn key_unicode(code_unit: u16) -> i32 {
    unsafe { pcr_key_unicode(code_unit) }
}
pub fn power_action(kind: i32) -> i32 {
    unsafe { pcr_power_action(kind) }
}
pub fn screen_width() -> i32 {
    unsafe { pcr_screen_width() }
}
pub fn screen_height() -> i32 {
    unsafe { pcr_screen_height() }
}
pub fn cursor_x() -> i32 {
    unsafe { pcr_cursor_x() }
}
pub fn cursor_y() -> i32 {
    unsafe { pcr_cursor_y() }
}
pub fn is_text_cursor() -> bool {
    unsafe { pcr_is_text_cursor() != 0 }
}
pub fn is_paused() -> bool {
    unsafe { pcr_is_paused() != 0 }
}
pub fn logical_drives() -> u32 {
    unsafe { pcr_logical_drives() }
}
pub fn shell_open(target: &str) -> i32 {
    unsafe { pcr_shell_open(target.as_ptr(), target.len()) }
}
pub fn capture_screen_rgba(out_rgba: &mut [u8], dst_w: i32, dst_h: i32) -> bool {
    let needed = (dst_w as usize)
        .saturating_mul(dst_h as usize)
        .saturating_mul(4);
    if out_rgba.len() < needed {
        return false;
    }
    unsafe { pcr_capture_screen_rgba(out_rgba.as_mut_ptr(), dst_w, dst_h) != 0 }
}
pub fn get_clipboard_text() -> String {
    let mut buf = vec![0u8; 65536];
    let n = unsafe { pcr_clipboard_get(buf.as_mut_ptr(), buf.len() as i32) };
    if n <= 0 {
        return String::new();
    }
    String::from_utf8_lossy(&buf[..n as usize]).into_owned()
}
pub fn set_clipboard_text(text: &str) -> bool {
    unsafe { pcr_clipboard_set(text.as_ptr(), text.len()) != 0 }
}
pub fn get_hostname() -> String {
    let mut buf = vec![0u8; 256];
    let n = unsafe { pcr_hostname(buf.as_mut_ptr(), buf.len() as i32) };
    if n <= 0 {
        return "PC".to_string();
    }
    String::from_utf8_lossy(&buf[..n as usize]).into_owned()
}
pub fn get_lan_ip() -> String {
    let mut buf = vec![0u8; 64];
    let n = unsafe { pcr_lan_ip(buf.as_mut_ptr(), buf.len() as i32) };
    if n <= 0 {
        return "127.0.0.1".to_string();
    }
    String::from_utf8_lossy(&buf[..n as usize]).into_owned()
}
pub fn get_platform_id() -> String {
    let mut buf = vec![0u8; 32];
    let n = unsafe { pcr_platform_id(buf.as_mut_ptr(), buf.len() as i32) };
    if n <= 0 {
        return std::env::consts::OS.to_string();
    }
    String::from_utf8_lossy(&buf[..n as usize]).into_owned()
}
pub fn get_home_dir() -> String {
    let mut buf = vec![0u8; 512];
    let n = unsafe { pcr_home_dir(buf.as_mut_ptr(), buf.len() as i32) };
    if n <= 0 {
        return "/".to_string();
    }
    String::from_utf8_lossy(&buf[..n as usize]).into_owned()
}
pub fn start_udp_services(http_port: u16) {
    unsafe {
        let _ = pcr_start_udp_services(http_port);
    }
}
pub fn start_tls(http_port: u16) {
    unsafe {
        let _ = pcr_start_tls(http_port);
    }
}
pub fn register_udp_token(tok: &str) {
    unsafe {
        let _ = pcr_udp_register_token(tok.as_ptr(), tok.len());
    }
}
pub fn tray_start(port: u16, pin: &str) {
    unsafe {
        let _ = pcr_tray_start(port, pin.as_ptr(), pin.len());
    }
}
pub fn tray_set_stats(active_conns: i32, total_paired: i32) {
    unsafe {
        let _ = pcr_tray_set_stats(active_conns, total_paired);
    }
}
pub fn log_line(msg: &str) {
    unsafe {
        let _ = pcr_log_line(msg.as_ptr(), msg.len());
    }
}

pub fn lookup_vk(name: &str) -> Option<u16> {
    match name {
        "backspace" | "bksp" => Some(0x08),
        "tab" => Some(0x09),
        "enter" | "return" => Some(0x0D),
        "shift" => Some(0x10),
        "ctrl" | "control" => Some(0x11),
        "alt" => Some(0x12),
        "esc" | "escape" => Some(0x1B),
        "space" => Some(0x20),
        "pageup" => Some(0x21),
        "pagedown" => Some(0x22),
        "end" => Some(0x23),
        "home" => Some(0x24),
        "left" => Some(0x25),
        "up" => Some(0x26),
        "right" => Some(0x27),
        "down" => Some(0x28),
        "delete" | "del" => Some(0x2E),
        "win" | "super" => Some(0x5B),
        "f1" => Some(0x70),
        "f2" => Some(0x71),
        "f3" => Some(0x72),
        "f4" => Some(0x73),
        "f5" => Some(0x74),
        "f6" => Some(0x75),
        "f7" => Some(0x76),
        "f8" => Some(0x77),
        "f9" => Some(0x78),
        "f10" => Some(0x79),
        "f11" => Some(0x7A),
        "f12" => Some(0x7B),
        "volume_mute" | "mute" => Some(0xAD),
        "volume_down" | "vol_down" => Some(0xAE),
        "volume_up" | "vol_up" => Some(0xAF),
        "media_next" | "next" => Some(0xB0),
        "media_prev" | "previous" => Some(0xB1),
        "media_stop" | "stop" => Some(0xB2),
        "media_play_pause" | "play_pause" => Some(0xB3),
        _ => None,
    }
}

pub fn lookup_button(name: &str) -> i32 {
    match name {
        "right" => 1,
        "middle" => 2,
        _ => 0,
    }
}

pub fn lookup_action(name: &str) -> i32 {
    match name {
        "down" => 1,
        "up" => 2,
        "double" => 3,
        _ => 0,
    }
}

pub fn lookup_power(name: &str) -> i32 {
    match name {
        "lock" => 1,
        "sleep" => 2,
        "hibernate" => 3,
        "monitor_off" => 4,
        "logoff" => 5,
        "shutdown" => 6,
        _ => 0,
    }
}

pub fn type_text(text: &str) -> i32 {
    let mut sent = 0;
    for unit in text.encode_utf16() {
        sent += key_unicode(unit);
    }
    sent
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn vk_and_power_lookup() {
        assert_eq!(lookup_vk("play_pause"), Some(0xB3));
        assert_eq!(lookup_vk("volume_up"), Some(0xAF));
        assert_eq!(lookup_vk("enter"), Some(0x0D));
        assert_eq!(lookup_vk("nonexistent"), None);
        assert_eq!(lookup_power("lock"), 1);
        assert_eq!(lookup_power("shutdown"), 6);
        assert_eq!(lookup_power("unknown"), 0);
    }
}
