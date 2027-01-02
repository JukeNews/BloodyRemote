extern crate br_transport;
mod auth;
mod ffi;
mod files;
mod remotes;
mod screen;

use auth::{format_pin, AuthState, ACTIVE_WINDOW};
use rand::Rng;
use serde::{Deserialize, Serialize};
use std::fs;
use std::path::PathBuf;
use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::Duration;
use tiny_http::{Header, Method, Request, Response, Server, StatusCode};

const DEFAULT_PORT: u16 = 9524;
const MAX_CONCURRENT_REQUESTS: usize = 32;
const MAX_INPUT_TEXT_BYTES: usize = 4096;

static ACTIVE_REQUESTS: AtomicUsize = AtomicUsize::new(0);

struct RequestSlot;
impl RequestSlot {
    fn try_acquire() -> Option<Self> {
        let mut cur = ACTIVE_REQUESTS.load(Ordering::Relaxed);
        loop {
            if cur >= MAX_CONCURRENT_REQUESTS {
                return None;
            }
            match ACTIVE_REQUESTS.compare_exchange_weak(
                cur,
                cur + 1,
                Ordering::AcqRel,
                Ordering::Relaxed,
            ) {
                Ok(_) => return Some(Self),
                Err(next) => cur = next,
            }
        }
    }
}
impl Drop for RequestSlot {
    fn drop(&mut self) {
        ACTIVE_REQUESTS.fetch_sub(1, Ordering::AcqRel);
    }
}

fn sanitize_log_field(raw: &str) -> String {
    raw.chars()
        .filter(|&c| c != '\r' && c != '\n' && !c.is_control())
        .take(64)
        .collect()
}

fn is_allowed_host_header(host_header: &str, hostname: &str) -> bool {
    let trimmed = host_header.trim();
    if trimmed.is_empty() {
        return false;
    }
    let host_only = if trimmed.starts_with('[') {
        trimmed
            .split(']')
            .next()
            .map(|s| s.trim_start_matches('['))
            .unwrap_or("")
    } else {
        trimmed.split(':').next().unwrap_or("")
    };
    let lower = host_only.to_ascii_lowercase();
    if lower == "localhost"
        || lower == "127.0.0.1"
        || lower == "::1"
        || lower.ends_with(".local")
        || lower == hostname.to_ascii_lowercase()
    {
        return true;
    }
    lower.parse::<std::net::IpAddr>().is_ok()
}

fn request_host_valid(req: &Request, hostname: &str) -> bool {
    for h in req.headers() {
        if h.field.equiv("Host") {
            return is_allowed_host_header(h.value.as_str(), hostname);
        }
    }
    true
}

fn is_json_content_type(req: &Request) -> bool {
    for h in req.headers() {
        if h.field.equiv("Content-Type") {
            let v = h.value.as_str().trim().to_ascii_lowercase();
            return v.starts_with("application/json");
        }
    }
    false
}

fn with_security_headers(
    resp: Response<std::io::Cursor<Vec<u8>>>,
) -> Response<std::io::Cursor<Vec<u8>>> {
    resp.with_header(Header::from_bytes("X-Content-Type-Options", "nosniff").unwrap())
        .with_header(Header::from_bytes("X-Frame-Options", "DENY").unwrap())
        .with_header(Header::from_bytes("Referrer-Policy", "no-referrer").unwrap())
}

#[derive(Serialize)]
struct HealthResp {
    ok: bool,
    name: &'static str,
    hostname: String,
    platform: String,
    version: &'static str,
    screen_width: i32,
    screen_height: i32,
    udp_port: u16,
    auth_required: bool,
    paused: bool,
    active_connections: i32,
}

#[derive(Deserialize)]
struct PairReq {
    pin: String,
    #[serde(default = "default_unknown")]
    device: String,
}
fn default_unknown() -> String {
    "unknown".to_string()
}

#[derive(Serialize)]
struct PairResp {
    ok: bool,
    token: String,
    udp_port: u16,
}

#[derive(Serialize)]
struct OkResp {
    ok: bool,
    count: i32,
}

#[derive(Serialize)]
struct ErrResp {
    ok: bool,
    error: String,
}

#[derive(Deserialize)]
struct MouseMoveReq {
    dx: i32,
    dy: i32,
}

#[derive(Deserialize)]
struct MouseButtonReq {
    #[serde(default = "default_left")]
    button: String,
    #[serde(default = "default_click")]
    action: String,
}
fn default_left() -> String {
    "left".to_string()
}
fn default_click() -> String {
    "click".to_string()
}

#[derive(Deserialize)]
struct MouseScrollReq {
    #[serde(default)]
    dx: i32,
    #[serde(default)]
    dy: i32,
}

#[derive(Deserialize)]
struct MouseAbsReq {
    x: i32,
    y: i32,
    #[serde(default)]
    button: i32,
}

#[derive(Deserialize)]
struct KeyReq {
    #[serde(default)]
    key: String,
    #[serde(default)]
    vk: u16,
    #[serde(default = "default_tap")]
    action: String,
}
fn default_tap() -> String {
    "tap".to_string()
}

#[derive(Deserialize)]
struct TextReq {
    text: String,
}

#[derive(Deserialize)]
struct PowerReq {
    action: String,
}

#[derive(Deserialize)]
struct ListFilesReq {
    #[serde(default)]
    path: String,
}

#[derive(Serialize)]
struct ClipboardResp {
    ok: bool,
    text: String,
}

fn json_resp<T: Serialize>(status: u16, val: &T) -> Response<std::io::Cursor<Vec<u8>>> {
    let body = serde_json::to_vec(val).unwrap_or_default();
    with_security_headers(
        Response::from_data(body)
            .with_status_code(StatusCode(status))
            .with_header(Header::from_bytes("Content-Type", "application/json").unwrap()),
    )
}

fn json_err(status: u16, msg: impl Into<String>) -> Response<std::io::Cursor<Vec<u8>>> {
    json_resp(
        status,
        &ErrResp {
            ok: false,
            error: msg.into(),
        },
    )
}

fn query_param<'a>(query: &'a str, key: &str) -> Option<&'a str> {
    for part in query.split('&') {
        if let Some((k, v)) = part.split_once('=') {
            if k == key {
                return Some(v);
            }
        }
    }
    None
}

fn split_url(url: &str) -> (&str, &str) {
    url.split_once('?').unwrap_or((url, ""))
}

fn bearer_token(req: &Request) -> Option<String> {
    for h in req.headers() {
        if h.field.equiv("Authorization") {
            let v = h.value.as_str().trim();
            if let Some(tok) = v.strip_prefix("Bearer ") {
                return Some(tok.trim().to_string());
            }
        }
    }
    None
}

fn bounded_body(reader: impl std::io::Read, limit: u64) -> Option<String> {
    use std::io::Read;
    let mut s = String::new();
    reader.take(limit + 1).read_to_string(&mut s).ok()?;
    (s.len() as u64 <= limit).then_some(s)
}

#[derive(Default)]
struct PairFailures(Vec<(std::net::IpAddr, std::time::Instant)>);

impl PairFailures {
    fn blocked(&mut self, ip: std::net::IpAddr, now: std::time::Instant) -> bool {
        self.0
            .retain(|(_, t)| now.saturating_duration_since(*t) < Duration::from_secs(60));
        self.0.len() >= 1024 || self.0.iter().filter(|(peer, _)| *peer == ip).count() >= 5
    }
}

static PAIR_FAILURES: Mutex<PairFailures> = Mutex::new(PairFailures(Vec::new()));

#[cfg(test)]
mod request_tests {
    use super::*;

    #[test]
    fn body_limit_is_in_bytes() {
        assert_eq!(bounded_body("é".as_bytes(), 2).as_deref(), Some("é"));
        assert!(bounded_body("é".as_bytes(), 1).is_none());
        assert!(bounded_body(&[255u8][..], 1).is_none());
    }

    #[test]
    fn failures_expire_and_are_scoped_to_peer() {
        let mut failures = PairFailures::default();
        let now = std::time::Instant::now();
        let ip = "192.0.2.1".parse().unwrap();
        for _ in 0..5 {
            assert!(!failures.blocked(ip, now));
            failures.0.push((ip, now));
        }
        assert!(failures.blocked(ip, now));
        assert!(!failures.blocked("192.0.2.2".parse().unwrap(), now));
        assert!(!failures.blocked(ip, now + Duration::from_secs(60)));
    }
}

fn asset_path(rel: &str) -> PathBuf {
    let p = PathBuf::from(rel);
    if p.exists() {
        return p;
    }
    let alt = PathBuf::from("../server").join(rel);
    if alt.exists() {
        return alt;
    }
    if let Ok(exe) = std::env::current_exe() {
        if let Some(dir) = exe.parent() {
            let c1 = dir.join(rel);
            if c1.exists() {
                return c1;
            }
            let c2 = dir.join("../../../server").join(rel);
            if c2.exists() {
                return c2;
            }
        }
    }
    p
}

fn resolve_args() -> (u16, bool, bool) {
    let args: Vec<String> = std::env::args().collect();
    let mut port = DEFAULT_PORT;
    let mut no_tray = false;
    let mut usb_only = false;
    let mut i = 1;
    while i < args.len() {
        if args[i] == "--port" && i + 1 < args.len() {
            if let Ok(p) = args[i + 1].parse::<u16>() {
                if p >= 1 {
                    port = p;
                }
            }
            i += 1;
        } else if args[i] == "--no-tray" {
            no_tray = true;
        } else if args[i] == "--usb-only" {
            usb_only = true;
        }
        i += 1;
    }
    (port, no_tray, usb_only)
}

fn handle(mut req: Request, auth: &Arc<Mutex<AuthState>>, hostname: &str) {
    if !request_host_valid(&req, hostname) {
        let _ = req.respond(json_err(403, "invalid host header"));
        return;
    }
    let method = req.method().clone();
    let url = req.url().to_string();
    let (path, query) = split_url(&url);

    let resp = match (method, path) {
        (Method::Get, "/") => match fs::read(asset_path("web/index.html")) {
            Ok(bytes) => with_security_headers(
                Response::from_data([b"<!DOCTYPE html><script>if(location.protocol==='http:'&&!['localhost','127.0.0.1','[::1]'].includes(location.hostname)){try{localStorage.removeItem('pcr_token')}catch(e){}window.stop();location.replace('https://'+location.hostname+':9523/'+location.hash)}</script>".as_slice(), bytes.as_slice()].concat())
                    .with_header(Header::from_bytes("Content-Type", "text/html; charset=utf-8").unwrap()),
            ),
            Err(_) => Response::from_data(b"web/index.html not found".to_vec()).with_status_code(StatusCode(404)),
        },
        (Method::Get, "/assets/tray_icon.png") => match fs::read(asset_path("assets/tray_icon.png")) {
            Ok(bytes) => Response::from_data(bytes)
                .with_header(Header::from_bytes("Content-Type", "image/png").unwrap()),
            Err(_) => Response::from_data(b"icon not found".to_vec()).with_status_code(StatusCode(404)),
        },
        (Method::Get, "/favicon.ico") => match fs::read(asset_path("assets/tray_icon.ico")) {
            Ok(bytes) => Response::from_data(bytes)
                .with_header(Header::from_bytes("Content-Type", "image/x-icon").unwrap()),
            Err(_) => Response::from_data(b"favicon not found".to_vec()).with_status_code(StatusCode(404)),
        },
        (Method::Get, "/manifest.webmanifest") => match fs::read(asset_path("web/manifest.webmanifest")) {
            Ok(bytes) => Response::from_data(bytes)
                .with_header(Header::from_bytes("Content-Type", "application/manifest+json; charset=utf-8").unwrap()),
            Err(_) => Response::from_data(b"manifest not found".to_vec()).with_status_code(StatusCode(404)),
        },
        (Method::Get, "/api/health") => {
            let (active, total) = {
                let st = auth.lock().unwrap();
                (st.active_count(ACTIVE_WINDOW), st.total_paired())
            };
            ffi::tray_set_stats(active, total);
            json_resp(
                200,
                &HealthResp {
                    ok: true,
                    name: "Bloody Remote",
                    hostname: ffi::get_hostname(),
                    platform: ffi::get_platform_id(),
                    version: "1.2.5-rust",
                    screen_width: ffi::screen_width(),
                    screen_height: ffi::screen_height(),
                    udp_port: 9522,
                    auth_required: true,
                    paused: ffi::is_paused(),
                    active_connections: active,
                },
            )
        }
        (Method::Post, "/api/pair") => {
            if !is_json_content_type(&req) {
                let _ = req.respond(json_err(415, "application/json required"));
                return;
            }
            let Some(raw) = bounded_body(req.as_reader(), 4096) else {
                let _ = req.respond(json_err(400, "invalid or oversized body"));
                return;
            };
            let Ok(parsed) = serde_json::from_str::<PairReq>(&raw) else {
                let _ = req.respond(json_err(400, "invalid json"));
                return;
            };
            let safe_device = sanitize_log_field(&parsed.device);
            let mut st = auth.lock().unwrap();
            let Some(ip) = req.remote_addr().map(|addr| addr.ip()) else {
                drop(st);
                let _ = req.respond(json_err(400, "missing peer"));
                return;
            };
            let now = std::time::Instant::now();
            if PAIR_FAILURES.lock().unwrap().blocked(ip, now) {
                drop(st);
                let _ = req.respond(json_err(429, "try again later"));
                return;
            }
            match st.pair(&parsed.pin, &safe_device, 0) {
                Some(tok) => {
                    let active = st.active_count(ACTIVE_WINDOW);
                    let total = st.total_paired();
                    drop(st);
                    ffi::register_udp_token(&tok);
                    ffi::tray_set_stats(active, total);
                    ffi::log_line(&format!(
                        "Paired device: {} (active={active}, total={total})",
                        safe_device
                    ));
                    json_resp(
                        200,
                        &PairResp {
                            ok: true,
                            token: tok,
                            udp_port: 9522,
                        },
                    )
                }
                None => {
                    PAIR_FAILURES.lock().unwrap().0.push((ip, now));
                    drop(st);
                    ffi::log_line(&format!("Rejected invalid PIN attempt from device: {}", safe_device));
                    json_err(401, "invalid pin")
                }
            }
        }
        (m, p) => {
            let tok = bearer_token(&req);
            let ok = match tok {
                Some(ref t) => {
                    let mut st = auth.lock().unwrap();
                    let v = st.verify(t);
                    if v {
                        ffi::tray_set_stats(st.active_count(ACTIVE_WINDOW), st.total_paired());
                    }
                    v
                }
                None => false,
            };
            if !ok {
                let _ = req.respond(json_err(401, "unauthorized"));
                return;
            }

            match (m, p) {
                (Method::Get, "/api/remotes") => json_resp(
                    200,
                    &remotes::RemotesResp {
                        ok: true,
                        remotes: remotes::builtin_remotes(),
                    },
                ),
                (Method::Get, "/api/screen/meta") => json_resp(
                    200,
                    &screen::ScreenMetaResp {
                        ok: true,
                        width: ffi::screen_width(),
                        height: ffi::screen_height(),
                        cursor_x: ffi::cursor_x(),
                        cursor_y: ffi::cursor_y(),
                        is_text_cursor: ffi::is_text_cursor(),
                    },
                ),
                (Method::Get, "/api/screen/frame") => {
                    let w = query_param(query, "w")
                        .and_then(|s| s.parse::<i32>().ok())
                        .unwrap_or(960)
                        .clamp(320, 1920);
                    let q = query_param(query, "q")
                        .and_then(|s| s.parse::<i32>().ok())
                        .unwrap_or(65)
                        .clamp(30, 95) as u8;
                    match screen::capture_jpeg(w, q) {
                        Some(jpeg) => Response::from_data(jpeg)
                            .with_header(Header::from_bytes("Content-Type", "image/jpeg").unwrap())
                            .with_header(Header::from_bytes("Cache-Control", "no-store").unwrap()),
                        None => json_err(500, "screen capture failed"),
                    }
                }
                (Method::Get, "/api/clipboard") => json_resp(
                    200,
                    &ClipboardResp {
                        ok: true,
                        text: ffi::get_clipboard_text(),
                    },
                ),
                (Method::Post, other) => {
                    if ffi::is_paused() {
                        let _ = req.respond(json_err(503, "server paused"));
                        return;
                    }
                    let Some(raw) = bounded_body(req.as_reader(), 1024 * 1024) else {
                        let _ = req.respond(json_err(400, "invalid or oversized body"));
                        return;
                    };
                    match other {
                        "/api/clipboard" => match serde_json::from_str::<TextReq>(&raw) {
                            Ok(p) => {
                                let ok = ffi::set_clipboard_text(&p.text);
                                json_resp(200, &OkResp { ok, count: i32::from(ok) })
                            }
                            Err(_) => json_err(400, "invalid json"),
                        },
                        "/api/input/mouse/move" => match serde_json::from_str::<MouseMoveReq>(&raw) {
                            Ok(p) => json_resp(200, &OkResp { ok: true, count: ffi::mouse_move(p.dx, p.dy) }),
                            Err(_) => json_err(400, "invalid json"),
                        },
                        "/api/input/mouse/button" => match serde_json::from_str::<MouseButtonReq>(&raw) {
                            Ok(p) => json_resp(
                                200,
                                &OkResp {
                                    ok: true,
                                    count: ffi::mouse_button(ffi::lookup_button(&p.button), ffi::lookup_action(&p.action)),
                                },
                            ),
                            Err(_) => json_err(400, "invalid json"),
                        },
                        "/api/input/mouse/scroll" => match serde_json::from_str::<MouseScrollReq>(&raw) {
                            Ok(p) => json_resp(200, &OkResp { ok: true, count: ffi::mouse_scroll(p.dx, p.dy) }),
                            Err(_) => json_err(400, "invalid json"),
                        },
                        "/api/input/mouse/abs" => match serde_json::from_str::<MouseAbsReq>(&raw) {
                            Ok(p) => json_resp(200, &OkResp { ok: true, count: ffi::mouse_abs_click(p.x, p.y, p.button) }),
                            Err(_) => json_err(400, "invalid json"),
                        },
                        "/api/input/key" => match serde_json::from_str::<KeyReq>(&raw) {
                            Ok(p) => {
                                let vk = if p.vk != 0 {
                                    Some(p.vk)
                                } else {
                                    remotes::lookup_combo_key(&p.key)
                                };
                                match vk {
                                    Some(code) => json_resp(200, &OkResp { ok: true, count: ffi::key_vk(code, ffi::lookup_action(&p.action)) }),
                                    None => json_err(400, "unknown key"),
                                }
                            }
                            Err(_) => json_err(400, "invalid json"),
                        },
                        "/api/input/text" => match serde_json::from_str::<TextReq>(&raw) {
                            Ok(p) if p.text.len() <= MAX_INPUT_TEXT_BYTES => {
                                json_resp(200, &OkResp { ok: true, count: ffi::type_text(&p.text) })
                            }
                            Ok(_) => json_err(400, "text too long"),
                            Err(_) => json_err(400, "invalid json"),
                        },
                        "/api/power" => match serde_json::from_str::<PowerReq>(&raw) {
                            Ok(p) => {
                                let kind = ffi::lookup_power(&p.action);
                                if kind == 0 {
                                    json_err(400, "unknown power action")
                                } else {
                                    let n = ffi::power_action(kind);
                                    json_resp(200, &OkResp { ok: n != 0, count: n })
                                }
                            }
                            Err(_) => json_err(400, "invalid json"),
                        },
                        "/api/remotes/run" => match serde_json::from_str::<remotes::RunActionReq>(&raw) {
                            Ok(p) => {
                                let n = remotes::dispatch_remote_action(&p.action);
                                json_resp(200, &OkResp { ok: n != 0, count: n })
                            }
                            Err(_) => json_err(400, "invalid json"),
                        },
                        "/api/files/list" => match serde_json::from_str::<ListFilesReq>(&raw) {
                            Ok(p) => json_resp(200, &files::list_directory(&p.path)),
                            Err(_) => json_err(400, "invalid json"),
                        },
                        "/api/files/open" => match serde_json::from_str::<files::OpenFileReq>(&raw) {
                            Ok(p) => {
                                if !files::is_safe_open_path(&p.path) {
                                    json_err(400, "path not allowed")
                                } else {
                                    let n = ffi::shell_open(&p.path);
                                    json_resp(200, &OkResp { ok: n != 0, count: n })
                                }
                            }
                            Err(_) => json_err(400, "invalid json"),
                        },
                        _ => json_err(404, "not found"),
                    }
                }
                _ => json_err(404, "not found"),
            }
        }
    };

    let _ = req.respond(resp);
}

fn main() {
    let (port, no_tray, usb_only) = resolve_args();
    let pin = format_pin(rand::rngs::OsRng.gen_range(0..1_000_000));

    ffi::start_tls(port);
    if !usb_only {
        ffi::start_udp_services(port);
    }
    if !no_tray {
        ffi::tray_start(port, &pin);
    }

    let host = ffi::get_hostname();
    let plat = ffi::get_platform_id();
    let lan_ip = ffi::get_lan_ip();

    ffi::log_line(&format!(
        "=== Bloody Remote Server v1.2.5-rust ({plat}) - {host} ==="
    ));
    let bind_addr = format!("127.0.0.1:{port}");
    if usb_only {
        ffi::log_line(&format!("TLS only:      https://127.0.0.1:9523 (internal HTTP loopback {port}, LAN services disabled)"));
    } else {
        ffi::log_line(&format!(
            "TLS/PWA:       https://{lan_ip}:9523 (internal HTTP loopback {port})"
        ));
        ffi::log_line("LAN Discovery: UDP 9521 | Fast Input: UDP 9522");
    }
    println!("Pairing PIN:   {pin}");

    let auth = Arc::new(Mutex::new(AuthState::new_with_pin(pin)));
    let tick_auth = Arc::clone(&auth);
    thread::spawn(move || loop {
        thread::sleep(Duration::from_secs(5));
        let st = tick_auth.lock().unwrap();
        ffi::tray_set_stats(st.active_count(ACTIVE_WINDOW), st.total_paired());
    });

    let server = Server::http(&bind_addr).expect("failed to bind HTTP port");
    let host_shared = Arc::new(host);
    for req in server.incoming_requests() {
        let Some(slot) = RequestSlot::try_acquire() else {
            let _ = req.respond(json_err(503, "server busy"));
            continue;
        };
        let auth_clone = Arc::clone(&auth);
        let host_clone = Arc::clone(&host_shared);
        thread::spawn(move || {
            let _slot = slot;
            handle(req, &auth_clone, &host_clone);
        });
    }
}
