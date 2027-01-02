/*
 * Bloody Remote — macOS (Apple Silicon / Intel) Platform Backend
 * - Input: CoreGraphics CGEvent (mouse move/click/scroll, VK->CGKeyCode, Unicode typing)
 * - Screen capture: CGDisplayCreateImage -> CGBitmapContext RGBA downscale
 * - I-beam detection: [NSCursor currentSystemCursor] == [NSCursor IBeamCursor]
 * - Clipboard: NSPasteboard, Open: NSWorkspace, Power: pmset / CGSession
 * - Discovery (UDP 9521) & Sub-1ms Fast-Path (UDP 9522): POSIX sockets + pthreads
 */
#import <Cocoa/Cocoa.h>
#import <CoreGraphics/CoreGraphics.h>
#import <ApplicationServices/ApplicationServices.h>
#include <stdint.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <pthread.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/inet.h>

static volatile int32_t g_pcr_paused = 0;

int32_t pcr_is_paused(void) { return g_pcr_paused; }
void pcr_set_paused_flag(int32_t paused) { g_pcr_paused = paused ? 1 : 0; }

int32_t pcr_platform_id(uint8_t* out, int32_t max_len) {
    const char* s = "macos";
    int32_t n = 5;
    if (!out || max_len <= n) return 0;
    memcpy(out, s, (size_t)n);
    return n;
}

int32_t pcr_home_dir(uint8_t* out, int32_t max_len) {
    const char* h = getenv("HOME");
    if (!h || !*h) h = "/";
    size_t n = strlen(h);
    if (!out || (int32_t)n >= max_len) return 0;
    memcpy(out, h, n);
    return (int32_t)n;
}

uint32_t pcr_logical_drives(void) { return 0u; }

static CGPoint current_mouse_pos(void) {
    CGEventRef ev = CGEventCreate(NULL);
    CGPoint pt = ev ? CGEventGetLocation(ev) : CGPointMake(0, 0);
    if (ev) CFRelease(ev);
    return pt;
}

int32_t pcr_screen_width(void) {
    return (int32_t)CGDisplayPixelsWide(CGMainDisplayID());
}

int32_t pcr_screen_height(void) {
    return (int32_t)CGDisplayPixelsHigh(CGMainDisplayID());
}

int32_t pcr_cursor_x(void) { return (int32_t)current_mouse_pos().x; }
int32_t pcr_cursor_y(void) { return (int32_t)current_mouse_pos().y; }

int32_t pcr_is_text_cursor(void) {
    @autoreleasepool {
        NSCursor* cur = [NSCursor currentSystemCursor];
        NSCursor* ibeam = [NSCursor IBeamCursor];
        if (!cur || !ibeam) return 0;
        return [[cur image] isEqual:[ibeam image]] ? 1 : 0;
    }
}

int32_t pcr_mouse_move(int32_t dx, int32_t dy) {
    if (g_pcr_paused) return 0;
    CGPoint pt = current_mouse_pos();
    CGFloat w = (CGFloat)pcr_screen_width();
    CGFloat h = (CGFloat)pcr_screen_height();
    pt.x += dx; pt.y += dy;
    if (pt.x < 0) pt.x = 0;
    if (pt.y < 0) pt.y = 0;
    if (pt.x >= w) pt.x = w - 1;
    if (pt.y >= h) pt.y = h - 1;
    CGEventRef ev = CGEventCreateMouseEvent(NULL, kCGEventMouseMoved, pt, kCGMouseButtonLeft);
    if (!ev) return 0;
    CGEventPost(kCGHIDEventTap, ev);
    CFRelease(ev);
    return 1;
}

int32_t pcr_mouse_button(int32_t button, int32_t action) {
    if (g_pcr_paused) return 0;
    CGPoint pt = current_mouse_pos();
    CGMouseButton mb = (button == 1) ? kCGMouseButtonRight : (button == 2 ? kCGMouseButtonCenter : kCGMouseButtonLeft);
    CGEventType downT = (button == 1) ? kCGEventRightMouseDown : (button == 2 ? kCGEventOtherMouseDown : kCGEventLeftMouseDown);
    CGEventType upT   = (button == 1) ? kCGEventRightMouseUp   : (button == 2 ? kCGEventOtherMouseUp   : kCGEventLeftMouseUp);

    int clicks = (action == 3) ? 2 : 1;
    for (int c = 1; c <= clicks; c++) {
        if (action != 2) {
            CGEventRef d = CGEventCreateMouseEvent(NULL, downT, pt, mb);
            if (d) { CGEventSetIntegerValueField(d, kCGMouseEventClickState, c); CGEventPost(kCGHIDEventTap, d); CFRelease(d); }
        }
        if (action != 1) {
            CGEventRef u = CGEventCreateMouseEvent(NULL, upT, pt, mb);
            if (u) { CGEventSetIntegerValueField(u, kCGMouseEventClickState, c); CGEventPost(kCGHIDEventTap, u); CFRelease(u); }
        }
    }
    return 1;
}

int32_t pcr_mouse_abs_click(int32_t x, int32_t y, int32_t button) {
    if (g_pcr_paused) return 0;
    CGWarpMouseCursorPosition(CGPointMake((CGFloat)x, (CGFloat)y));
    return pcr_mouse_button(button, 0);
}

int32_t pcr_mouse_scroll(int32_t dx, int32_t dy) {
    if (g_pcr_paused) return 0;
    CGEventRef ev = CGEventCreateScrollWheelEvent(NULL, kCGScrollEventUnitLine, 2, dy, dx);
    if (!ev) return 0;
    CGEventPost(kCGHIDEventTap, ev);
    CFRelease(ev);
    return 1;
}

static int vk_to_macos_keycode(uint16_t vk) {
    switch (vk) {
        case 'A': return 0;  case 'S': return 1;  case 'D': return 2;  case 'F': return 3;
        case 'H': return 4;  case 'G': return 5;  case 'Z': return 6;  case 'X': return 7;
        case 'C': return 8;  case 'V': return 9;  case 'B': return 11; case 'Q': return 12;
        case 'W': return 13; case 'E': return 14; case 'R': return 15; case 'Y': return 16;
        case 'T': return 17; case '1': return 18; case '2': return 19; case '3': return 20;
        case '4': return 21; case '6': return 22; case '5': return 23; case 0xBB: return 24;
        case '9': return 25; case '7': return 26; case 0xBD: return 27; case '8': return 28;
        case '0': return 29; case 'O': return 31; case 'U': return 32; case 'I': return 34;
        case 'P': return 35; case 0x0D: return 36; case 'L': return 37; case 'J': return 38;
        case 'K': return 40; case 'N': return 45; case 'M': return 46;
        case 0x09: return 48; case 0x20: return 49; case 0x08: return 51; case 0x1B: return 53;
        case 0x5B: return 55; /* Cmd */ case 0x10: return 56; case 0x12: return 58; case 0x11: return 59;
        case 0x2E: return 117; case 0x24: return 115; case 0x23: return 119;
        case 0x21: return 116; case 0x22: return 121;
        case 0x25: return 123; case 0x27: return 124; case 0x28: return 125; case 0x26: return 126;
        case 0x70: return 122; case 0x71: return 120; case 0x72: return 99;  case 0x73: return 118;
        case 0x74: return 96;  case 0x75: return 97;  case 0x76: return 98;  case 0x77: return 100;
        case 0x78: return 101; case 0x79: return 109; case 0x7A: return 103; case 0x7B: return 111;
        default: return -1;
    }
}

int32_t pcr_key_vk(uint16_t vk, int32_t action) {
    if (g_pcr_paused) return 0;
    int kc = vk_to_macos_keycode(vk);
    if (kc < 0) return 0;
    if (action != 2) {
        CGEventRef d = CGEventCreateKeyboardEvent(NULL, (CGKeyCode)kc, true);
        if (d) { CGEventPost(kCGHIDEventTap, d); CFRelease(d); }
    }
    if (action != 1) {
        CGEventRef u = CGEventCreateKeyboardEvent(NULL, (CGKeyCode)kc, false);
        if (u) { CGEventPost(kCGHIDEventTap, u); CFRelease(u); }
    }
    return 1;
}

int32_t pcr_key_unicode(uint16_t code_unit) {
    if (g_pcr_paused) return 0;
    UniChar uc = (UniChar)code_unit;
    CGEventRef d = CGEventCreateKeyboardEvent(NULL, 0, true);
    CGEventRef u = CGEventCreateKeyboardEvent(NULL, 0, false);
    if (d) { CGEventKeyboardSetUnicodeString(d, 1, &uc); CGEventPost(kCGHIDEventTap, d); CFRelease(d); }
    if (u) { CGEventKeyboardSetUnicodeString(u, 1, &uc); CGEventPost(kCGHIDEventTap, u); CFRelease(u); }
    return 1;
}

int32_t pcr_power_action(int32_t kind) {
    if (g_pcr_paused) return 0;
    if (kind == 1) return system("pmset displaysleepnow >/dev/null 2>&1") == 0 ? 1 : 0;
    if (kind == 2) return system("pmset sleepnow >/dev/null 2>&1") == 0 ? 1 : 0;
    if (kind == 3) return system("pmset sleepnow >/dev/null 2>&1") == 0 ? 1 : 0;
    if (kind == 4) return system("pmset displaysleepnow >/dev/null 2>&1") == 0 ? 1 : 0;
    if (kind == 5) return system("osascript -e 'tell application \"System Events\" to log out' >/dev/null 2>&1") == 0 ? 1 : 0;
    if (kind == 6) return system("osascript -e 'tell application \"System Events\" to shut down' >/dev/null 2>&1") == 0 ? 1 : 0;
    return 0;
}

int32_t pcr_shell_open(const uint8_t* utf8, size_t len) {
    if (!utf8 || len == 0 || len > 1000) return 0;
    @autoreleasepool {
        NSString* s = [[NSString alloc] initWithBytes:utf8 length:len encoding:NSUTF8StringEncoding];
        if (!s) return 0;
        if ([s hasPrefix:@"http://"]) return 0;
        if ([s hasPrefix:@"https://"]) {
            return [[NSWorkspace sharedWorkspace] openURL:[NSURL URLWithString:s]] ? 1 : 0;
        }
        return [[NSWorkspace sharedWorkspace] openURL:[NSURL fileURLWithPath:s]] ? 1 : 0;
    }
}

int32_t pcr_capture_screen_rgba(uint8_t* out_rgba, int32_t dst_w, int32_t dst_h) {
    if (!out_rgba || dst_w <= 0 || dst_h <= 0) return 0;
    CGImageRef shot = CGDisplayCreateImage(CGMainDisplayID());
    if (!shot) return 0;
    CGColorSpaceRef cs = CGColorSpaceCreateDeviceRGB();
    CGContextRef ctx = CGBitmapContextCreate(
        out_rgba, (size_t)dst_w, (size_t)dst_h, 8, (size_t)dst_w * 4u, cs,
        kCGImageAlphaPremultipliedLast | kCGBitmapByteOrder32Big
    );
    CGColorSpaceRelease(cs);
    if (!ctx) { CGImageRelease(shot); return 0; }
    CGContextSetInterpolationQuality(ctx, kCGInterpolationMedium);
    CGContextDrawImage(ctx, CGRectMake(0, 0, (CGFloat)dst_w, (CGFloat)dst_h), shot);
    CGContextRelease(ctx);
    CGImageRelease(shot);
    return 1;
}

int32_t pcr_clipboard_get(uint8_t* out_utf8, int32_t max_len) {
    if (!out_utf8 || max_len <= 0) return -1;
    @autoreleasepool {
        NSString* s = [[NSPasteboard generalPasteboard] stringForType:NSPasteboardTypeString];
        if (!s) return 0;
        NSData* d = [s dataUsingEncoding:NSUTF8StringEncoding];
        size_t n = d.length < (size_t)max_len ? d.length : (size_t)max_len;
        memcpy(out_utf8, d.bytes, n);
        return (int32_t)n;
    }
}

int32_t pcr_clipboard_set(const uint8_t* utf8, size_t len) {
    if (!utf8) return 0;
    @autoreleasepool {
        NSString* s = [[NSString alloc] initWithBytes:utf8 length:len encoding:NSUTF8StringEncoding];
        if (!s) return 0;
        NSPasteboard* pb = [NSPasteboard generalPasteboard];
        [pb clearContents];
        return [pb setString:s forType:NSPasteboardTypeString] ? 1 : 0;
    }
}

int32_t pcr_hostname(uint8_t* out_utf8, int32_t max_len) {
    if (!out_utf8 || max_len <= 1) return 0;
    if (gethostname((char*)out_utf8, (size_t)(max_len - 1)) != 0) return 0;
    out_utf8[max_len - 1] = 0;
    return (int32_t)strlen((const char*)out_utf8);
}

int32_t pcr_lan_ip(uint8_t* out_utf8, int32_t max_len) {
    if (!out_utf8 || max_len < 16) return 0;
    int s = socket(AF_INET, SOCK_DGRAM, 0);
    if (s < 0) return 0;
    struct sockaddr_in dst;
    memset(&dst, 0, sizeof(dst));
    dst.sin_family = AF_INET;
    dst.sin_port = htons(53);
    inet_pton(AF_INET, "8.8.8.8", &dst.sin_addr);
    int ok = connect(s, (struct sockaddr*)&dst, sizeof(dst));
    struct sockaddr_in local;
    socklen_t llen = sizeof(local);
    char ipbuf[64] = {0};
    if (ok == 0 && getsockname(s, (struct sockaddr*)&local, &llen) == 0) {
        inet_ntop(AF_INET, &local.sin_addr, ipbuf, sizeof(ipbuf));
    }
    close(s);
    size_t n = strlen(ipbuf);
    if (n == 0 || (int32_t)n >= max_len) return 0;
    memcpy(out_utf8, ipbuf, n);
    return (int32_t)n;
}

/* ---- UDP Discovery (9521) + Sub-1ms Authenticated UDP Input Fast-Path (9522) ---- */
#define MAX_UDP_TOKENS 32
static char g_udp_tokens[MAX_UDP_TOKENS][65];
static volatile int32_t g_udp_token_count = 0;
static volatile uint16_t g_http_port = 9524;
static volatile int32_t g_udp_started = 0;

extern void br_start(uint16_t);
extern void br_register(const uint8_t*, size_t);
extern int32_t br_input(const char*, int32_t*);
int32_t pcr_udp_register_token(const uint8_t* tok, size_t len) {
    if (!tok || len != 64) return 0;
    int32_t idx = g_udp_token_count;
    if (idx >= MAX_UDP_TOKENS) idx = MAX_UDP_TOKENS - 1;
    memcpy(g_udp_tokens[idx], tok, 64);
    g_udp_tokens[idx][64] = 0;
    br_register(tok, (size_t)idx);
    if (g_udp_token_count < MAX_UDP_TOKENS) g_udp_token_count = idx + 1;
    return 1;
}

static int udp_token_valid(const char* tok) {
    int32_t n = g_udp_token_count;
    for (int32_t i = 0; i < n; i++) {
        if (memcmp(g_udp_tokens[i], tok, 64) == 0) return 1;
    }
    return 0;
}

static void* discovery_thread(void* arg) {
    (void)arg;
    int s = socket(AF_INET, SOCK_DGRAM, 0);
    if (s < 0) return NULL;
    int one = 1;
    setsockopt(s, SOL_SOCKET, SO_REUSEADDR, &one, sizeof(one));
    struct sockaddr_in addr;
    memset(&addr, 0, sizeof(addr));
    addr.sin_family = AF_INET;
    addr.sin_port = htons(9521);
    addr.sin_addr.s_addr = INADDR_ANY;
    if (bind(s, (struct sockaddr*)&addr, sizeof(addr)) < 0) { close(s); return NULL; }

    char host[128] = "Mac";
    (void)gethostname(host, sizeof(host) - 1);
    host[sizeof(host) - 1] = 0;

    char buf[256];
    struct sockaddr_in from;
    for (;;) {
        socklen_t flen = sizeof(from);
        ssize_t r = recvfrom(s, buf, sizeof(buf) - 1, 0, (struct sockaddr*)&from, &flen);
        if (r <= 0) continue;
        buf[r] = 0;
        if (r >= 16 && strncmp(buf, "PCREMOTE_DISCOVER", 17) == 0) {
            char reply[320];
            int n = snprintf(reply, sizeof(reply),
                "{\"service\":\"pc-remote\",\"name\":\"%s\",\"port\":%u,\"udp_port\":9522,\"version\":\"1.2.5\",\"platform\":\"macos\"}",
                host, 9523u);
            if (n > 0) sendto(s, reply, (size_t)n, 0, (struct sockaddr*)&from, flen);
        }
    }
    return NULL;
}

static void* fast_input_thread(void* arg) {
    (void)arg;
    int s = socket(AF_INET, SOCK_DGRAM, 0);
    if (s < 0) return NULL;
    int one = 1;
    setsockopt(s, SOL_SOCKET, SO_REUSEADDR, &one, sizeof(one));
    struct sockaddr_in addr;
    memset(&addr, 0, sizeof(addr));
    addr.sin_family = AF_INET;
    addr.sin_port = htons(9522);
    addr.sin_addr.s_addr = INADDR_ANY;
    if (bind(s, (struct sockaddr*)&addr, sizeof(addr)) < 0) { close(s); return NULL; }

    char buf[256];
    struct sockaddr_in from;
    for (;;) {
        socklen_t flen = sizeof(from);
        ssize_t r = recvfrom(s, buf, sizeof(buf) - 1, 0, (struct sockaddr*)&from, &flen);
        if (r == 37) {
            int32_t fields[3];
            if (br_input(buf, fields)) {
                if (fields[0] == 'M') pcr_mouse_move(fields[1], fields[2]);
                else if (fields[0] == 'S') pcr_mouse_scroll(fields[1], fields[2]);
                else if (fields[0] == 'B') pcr_mouse_button(fields[1], fields[2]);
            }
            continue;
        }
        if (r < 69) continue;
        buf[r] = 0;
        if (buf[1] != ':' || buf[66] != ':') continue;
        if (!udp_token_valid(buf + 2)) continue;
        int32_t a = 0, b = 0;
        if (sscanf(buf + 67, "%d:%d", &a, &b) != 2) continue;
        if (buf[0] == 'M') pcr_mouse_move(a, b);
        else if (buf[0] == 'S') pcr_mouse_scroll(a, b);
        else if (buf[0] == 'B') pcr_mouse_button(a, b);
    }
    return NULL;
}

int32_t pcr_start_udp_services(uint16_t http_port) {
    if (g_udp_started) return 1;
    g_http_port = http_port;
    br_start(http_port);
    pthread_t t1, t2;
    pthread_create(&t1, NULL, discovery_thread, NULL);
    pthread_detach(t1);
    pthread_create(&t2, NULL, fast_input_thread, NULL);
    pthread_detach(t2);
    g_udp_started = 1;
    return 1;
}

int32_t pcr_start_tls(uint16_t http_port) {
    br_start(http_port);
    return 1;
}
