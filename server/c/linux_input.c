/*
 * Bloody Remote — Linux & Raspberry Pi (x86_64 / ARM64 / ARMv7) Platform Backend
 * Zero compile-time X11/GTK header dependencies:
 *   - Input: /dev/uinput (works on X11, Wayland, and Pi OS Bookworm labwc) with dlopen X11/XTest fallback
 *   - Screen capture: X11 XGetImage (dlopen) or Wayland `grim` (native on Pi OS Bookworm/wlroots)
 *   - Clipboard: wl-copy/wl-paste (Wayland) or xclip/xsel (X11)
 *   - Discovery (UDP 9521) & Sub-1ms Input Fast-Path (UDP 9522): POSIX sockets + pthreads
 */
#define _GNU_SOURCE
#include <stdint.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <fcntl.h>
#include <errno.h>
#include <pthread.h>
#include <dlfcn.h>
#include <sys/types.h>
#include <sys/socket.h>
#include <sys/ioctl.h>
#include <sys/time.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <linux/uinput.h>

static volatile int32_t g_pcr_paused = 0;

int32_t pcr_is_paused(void) { return g_pcr_paused; }
void pcr_set_paused_flag(int32_t paused) { g_pcr_paused = paused ? 1 : 0; }

int32_t pcr_platform_id(uint8_t* out, int32_t max_len) {
    const char* s = "linux";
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

/* ---- Optional dynamic X11 / XTest / XFixes bindings (zero link dependency) ---- */
typedef void* XDisplay;
typedef unsigned long XWindow;
typedef unsigned long XID;
typedef struct {
    int width, height;
    int xoffset, format;
    char* data;
    int byte_order, bitmap_unit, bitmap_bit_order, bitmap_pad;
    int depth, bytes_per_line, bits_per_pixel;
    unsigned long red_mask, green_mask, blue_mask;
} PCR_XImage;

typedef struct {
    short x, y;
    unsigned short width, height, xhot, yhot;
    unsigned long cursor_serial;
    unsigned long* pixels;
    unsigned long atom;
    const char* name;
} PCR_XFixesCursorImage;

static XDisplay g_xdpy = NULL;
static int g_x11_tried = 0;
static XDisplay (*fn_XOpenDisplay)(const char*) = NULL;
static int (*fn_XDefaultScreen)(XDisplay) = NULL;
static XWindow (*fn_XDefaultRootWindow)(XDisplay) = NULL;
static int (*fn_XDisplayWidth)(XDisplay, int) = NULL;
static int (*fn_XDisplayHeight)(XDisplay, int) = NULL;
static int (*fn_XFlush)(XDisplay) = NULL;
static int (*fn_XQueryPointer)(XDisplay, XWindow, XWindow*, XWindow*, int*, int*, int*, int*, unsigned int*) = NULL;
static PCR_XImage* (*fn_XGetImage)(XDisplay, XWindow, int, int, unsigned int, unsigned int, unsigned long, int) = NULL;
static int (*fn_XDestroyImage)(PCR_XImage*) = NULL;
static int (*fn_XFree)(void*) = NULL;
static unsigned int (*fn_XKeysymToKeycode)(XDisplay, unsigned long) = NULL;
static int (*fn_XTestFakeRelativeMotionEvent)(XDisplay, int, int, unsigned long) = NULL;
static int (*fn_XTestFakeMotionEvent)(XDisplay, int, int, int, unsigned long) = NULL;
static int (*fn_XTestFakeButtonEvent)(XDisplay, unsigned int, int, unsigned long) = NULL;
static int (*fn_XTestFakeKeyEvent)(XDisplay, unsigned int, int, unsigned long) = NULL;
static PCR_XFixesCursorImage* (*fn_XFixesGetCursorImage)(XDisplay) = NULL;
static pthread_mutex_t g_x11_mu = PTHREAD_MUTEX_INITIALIZER;

static int ensure_x11(void) {
    if (g_x11_tried) return g_xdpy != NULL;
    g_x11_tried = 1;
    if (!getenv("DISPLAY")) return 0;
    void* lx11 = dlopen("libX11.so.6", RTLD_LAZY);
    if (!lx11) return 0;
    fn_XOpenDisplay = dlsym(lx11, "XOpenDisplay");
    fn_XDefaultScreen = dlsym(lx11, "XDefaultScreen");
    fn_XDefaultRootWindow = dlsym(lx11, "XDefaultRootWindow");
    fn_XDisplayWidth = dlsym(lx11, "XDisplayWidth");
    fn_XDisplayHeight = dlsym(lx11, "XDisplayHeight");
    fn_XFlush = dlsym(lx11, "XFlush");
    fn_XQueryPointer = dlsym(lx11, "XQueryPointer");
    fn_XGetImage = dlsym(lx11, "XGetImage");
    fn_XDestroyImage = dlsym(lx11, "XDestroyImage");
    fn_XFree = dlsym(lx11, "XFree");
    fn_XKeysymToKeycode = dlsym(lx11, "XKeysymToKeycode");
    void* lxtst = dlopen("libXtst.so.6", RTLD_LAZY);
    if (lxtst) {
        fn_XTestFakeRelativeMotionEvent = dlsym(lxtst, "XTestFakeRelativeMotionEvent");
        fn_XTestFakeMotionEvent = dlsym(lxtst, "XTestFakeMotionEvent");
        fn_XTestFakeButtonEvent = dlsym(lxtst, "XTestFakeButtonEvent");
        fn_XTestFakeKeyEvent = dlsym(lxtst, "XTestFakeKeyEvent");
    }
    void* lxfix = dlopen("libXfixes.so.3", RTLD_LAZY);
    if (lxfix) {
        fn_XFixesGetCursorImage = dlsym(lxfix, "XFixesGetCursorImage");
    }
    if (fn_XOpenDisplay) g_xdpy = fn_XOpenDisplay(NULL);
    return g_xdpy != NULL;
}

/* ---- /dev/uinput virtual mouse + keyboard (works on Wayland, X11, and Pi labwc) ---- */
static int g_uinput_fd = -1;
static int g_uinput_tried = 0;
static pthread_mutex_t g_uinput_mu = PTHREAD_MUTEX_INITIALIZER;

static int ensure_uinput(void) {
    if (g_uinput_tried) return g_uinput_fd >= 0;
    g_uinput_tried = 1;
    int fd = open("/dev/uinput", O_WRONLY | O_NONBLOCK);
    if (fd < 0) fd = open("/dev/input/uinput", O_WRONLY | O_NONBLOCK);
    if (fd < 0) return 0;

    ioctl(fd, UI_SET_EVBIT, EV_KEY);
    ioctl(fd, UI_SET_EVBIT, EV_REL);
    ioctl(fd, UI_SET_EVBIT, EV_SYN);
    ioctl(fd, UI_SET_RELBIT, REL_X);
    ioctl(fd, UI_SET_RELBIT, REL_Y);
    ioctl(fd, UI_SET_RELBIT, REL_WHEEL);
    ioctl(fd, UI_SET_RELBIT, REL_HWHEEL);
    ioctl(fd, UI_SET_KEYBIT, BTN_LEFT);
    ioctl(fd, UI_SET_KEYBIT, BTN_RIGHT);
    ioctl(fd, UI_SET_KEYBIT, BTN_MIDDLE);
    for (int k = 1; k <= 248; k++) ioctl(fd, UI_SET_KEYBIT, k);

    struct uinput_setup us;
    memset(&us, 0, sizeof(us));
    us.id.bustype = BUS_USB;
    us.id.vendor = 0x1234;
    us.id.product = 0x5678;
    snprintf(us.name, UINPUT_MAX_NAME_SIZE, "Bloody Remote Virtual Input");
    if (ioctl(fd, UI_DEV_SETUP, &us) < 0 || ioctl(fd, UI_DEV_CREATE) < 0) {
        close(fd);
        return 0;
    }
    g_uinput_fd = fd;
    return 1;
}

static void uinput_emit(uint16_t type, uint16_t code, int32_t val) {
    struct input_event ev;
    memset(&ev, 0, sizeof(ev));
    ev.type = type;
    ev.code = code;
    ev.value = val;
    (void)write(g_uinput_fd, &ev, sizeof(ev));
}

static void uinput_sync(void) { uinput_emit(EV_SYN, SYN_REPORT, 0); }

/* Map Windows VK codes used by Blood server to Linux KEY_* evdev codes */
static uint16_t vk_to_linux_key(uint16_t vk) {
    if (vk >= 'A' && vk <= 'Z') {
        static const uint16_t az[26] = {
            KEY_A, KEY_B, KEY_C, KEY_D, KEY_E, KEY_F, KEY_G, KEY_H, KEY_I, KEY_J,
            KEY_K, KEY_L, KEY_M, KEY_N, KEY_O, KEY_P, KEY_Q, KEY_R, KEY_S, KEY_T,
            KEY_U, KEY_V, KEY_W, KEY_X, KEY_Y, KEY_Z
        };
        return az[vk - 'A'];
    }
    if (vk >= '0' && vk <= '9') {
        static const uint16_t d09[10] = {
            KEY_0, KEY_1, KEY_2, KEY_3, KEY_4, KEY_5, KEY_6, KEY_7, KEY_8, KEY_9
        };
        return d09[vk - '0'];
    }
    switch (vk) {
        case 0x08: return KEY_BACKSPACE;
        case 0x09: return KEY_TAB;
        case 0x0D: return KEY_ENTER;
        case 0x10: return KEY_LEFTSHIFT;
        case 0x11: return KEY_LEFTCTRL;
        case 0x12: return KEY_LEFTALT;
        case 0x1B: return KEY_ESC;
        case 0x20: return KEY_SPACE;
        case 0x21: return KEY_PAGEUP;
        case 0x22: return KEY_PAGEDOWN;
        case 0x23: return KEY_END;
        case 0x24: return KEY_HOME;
        case 0x25: return KEY_LEFT;
        case 0x26: return KEY_UP;
        case 0x27: return KEY_RIGHT;
        case 0x28: return KEY_DOWN;
        case 0x2E: return KEY_DELETE;
        case 0x5B: return KEY_LEFTMETA;
        case 0x70: return KEY_F1;
        case 0x71: return KEY_F2;
        case 0x72: return KEY_F3;
        case 0x73: return KEY_F4;
        case 0x74: return KEY_F5;
        case 0x75: return KEY_F6;
        case 0x76: return KEY_F7;
        case 0x77: return KEY_F8;
        case 0x78: return KEY_F9;
        case 0x79: return KEY_F10;
        case 0x7A: return KEY_F11;
        case 0x7B: return KEY_F12;
        case 0xAD: return KEY_MUTE;
        case 0xAE: return KEY_VOLUMEDOWN;
        case 0xAF: return KEY_VOLUMEUP;
        case 0xB0: return KEY_NEXTSONG;
        case 0xB1: return KEY_PREVIOUSSONG;
        case 0xB2: return KEY_STOPCD;
        case 0xB3: return KEY_PLAYPAUSE;
        case 0xBB: return KEY_EQUAL;
        case 0xBD: return KEY_MINUS;
        default: return 0;
    }
}

int32_t pcr_mouse_move(int32_t dx, int32_t dy) {
    if (g_pcr_paused) return 0;
    pthread_mutex_lock(&g_uinput_mu);
    if (ensure_uinput()) {
        if (dx) uinput_emit(EV_REL, REL_X, dx);
        if (dy) uinput_emit(EV_REL, REL_Y, dy);
        uinput_sync();
        pthread_mutex_unlock(&g_uinput_mu);
        return 1;
    }
    pthread_mutex_unlock(&g_uinput_mu);
    pthread_mutex_lock(&g_x11_mu);
    int ok = 0;
    if (ensure_x11() && fn_XTestFakeRelativeMotionEvent) {
        fn_XTestFakeRelativeMotionEvent(g_xdpy, dx, dy, 0);
        if (fn_XFlush) fn_XFlush(g_xdpy);
        ok = 1;
    }
    pthread_mutex_unlock(&g_x11_mu);
    return ok;
}

int32_t pcr_mouse_button(int32_t button, int32_t action) {
    if (g_pcr_paused) return 0;
    uint16_t evbtn = (button == 1) ? BTN_RIGHT : (button == 2 ? BTN_MIDDLE : BTN_LEFT);
    pthread_mutex_lock(&g_uinput_mu);
    if (ensure_uinput()) {
        if (action == 1) { uinput_emit(EV_KEY, evbtn, 1); uinput_sync(); }
        else if (action == 2) { uinput_emit(EV_KEY, evbtn, 0); uinput_sync(); }
        else if (action == 3) {
            for (int i = 0; i < 2; i++) {
                uinput_emit(EV_KEY, evbtn, 1); uinput_sync();
                uinput_emit(EV_KEY, evbtn, 0); uinput_sync();
            }
        } else {
            uinput_emit(EV_KEY, evbtn, 1); uinput_sync();
            uinput_emit(EV_KEY, evbtn, 0); uinput_sync();
        }
        pthread_mutex_unlock(&g_uinput_mu);
        return 1;
    }
    pthread_mutex_unlock(&g_uinput_mu);

    unsigned int xbtn = (button == 1) ? 3u : (button == 2 ? 2u : 1u);
    pthread_mutex_lock(&g_x11_mu);
    int ok = 0;
    if (ensure_x11() && fn_XTestFakeButtonEvent) {
        if (action == 1) fn_XTestFakeButtonEvent(g_xdpy, xbtn, 1, 0);
        else if (action == 2) fn_XTestFakeButtonEvent(g_xdpy, xbtn, 0, 0);
        else if (action == 3) {
            fn_XTestFakeButtonEvent(g_xdpy, xbtn, 1, 0);
            fn_XTestFakeButtonEvent(g_xdpy, xbtn, 0, 0);
            fn_XTestFakeButtonEvent(g_xdpy, xbtn, 1, 0);
            fn_XTestFakeButtonEvent(g_xdpy, xbtn, 0, 0);
        } else {
            fn_XTestFakeButtonEvent(g_xdpy, xbtn, 1, 0);
            fn_XTestFakeButtonEvent(g_xdpy, xbtn, 0, 0);
        }
        if (fn_XFlush) fn_XFlush(g_xdpy);
        ok = 1;
    }
    pthread_mutex_unlock(&g_x11_mu);
    return ok;
}

int32_t pcr_mouse_scroll(int32_t dx, int32_t dy) {
    if (g_pcr_paused) return 0;
    if (dx > 100) dx = 100; else if (dx < -100) dx = -100;
    if (dy > 100) dy = 100; else if (dy < -100) dy = -100;
    pthread_mutex_lock(&g_uinput_mu);
    if (ensure_uinput()) {
        if (dy) uinput_emit(EV_REL, REL_WHEEL, dy);
        if (dx) uinput_emit(EV_REL, REL_HWHEEL, dx);
        uinput_sync();
        pthread_mutex_unlock(&g_uinput_mu);
        return 1;
    }
    pthread_mutex_unlock(&g_uinput_mu);

    pthread_mutex_lock(&g_x11_mu);
    int ok = 0;
    if (ensure_x11() && fn_XTestFakeButtonEvent) {
        unsigned int b = dy > 0 ? 4u : 5u;
        int steps = dy < 0 ? -dy : dy;
        for (int i = 0; i < steps; i++) {
            fn_XTestFakeButtonEvent(g_xdpy, b, 1, 0);
            fn_XTestFakeButtonEvent(g_xdpy, b, 0, 0);
        }
        if (fn_XFlush) fn_XFlush(g_xdpy);
        ok = 1;
    }
    pthread_mutex_unlock(&g_x11_mu);
    return ok;
}

int32_t pcr_key_vk(uint16_t vk, int32_t action) {
    if (g_pcr_paused) return 0;
    uint16_t code = vk_to_linux_key(vk);
    if (!code) return 0;
    pthread_mutex_lock(&g_uinput_mu);
    if (ensure_uinput()) {
        if (action == 1) { uinput_emit(EV_KEY, code, 1); uinput_sync(); }
        else if (action == 2) { uinput_emit(EV_KEY, code, 0); uinput_sync(); }
        else {
            uinput_emit(EV_KEY, code, 1); uinput_sync();
            uinput_emit(EV_KEY, code, 0); uinput_sync();
        }
        pthread_mutex_unlock(&g_uinput_mu);
        return 1;
    }
    pthread_mutex_unlock(&g_uinput_mu);

    pthread_mutex_lock(&g_x11_mu);
    int ok = 0;
    if (ensure_x11() && fn_XTestFakeKeyEvent) {
        unsigned int xkc = (unsigned int)(code + 8u);
        if (action == 1) fn_XTestFakeKeyEvent(g_xdpy, xkc, 1, 0);
        else if (action == 2) fn_XTestFakeKeyEvent(g_xdpy, xkc, 0, 0);
        else {
            fn_XTestFakeKeyEvent(g_xdpy, xkc, 1, 0);
            fn_XTestFakeKeyEvent(g_xdpy, xkc, 0, 0);
        }
        if (fn_XFlush) fn_XFlush(g_xdpy);
        ok = 1;
    }
    pthread_mutex_unlock(&g_x11_mu);
    return ok;
}

int32_t pcr_key_unicode(uint16_t ch) {
    if (g_pcr_paused) return 0;
    if (ch >= 'a' && ch <= 'z') return pcr_key_vk((uint16_t)(ch - 32), 0);
    if (ch >= 'A' && ch <= 'Z') {
        pcr_key_vk(0x10, 1);
        int32_t r = pcr_key_vk(ch, 0);
        pcr_key_vk(0x10, 2);
        return r;
    }
    if (ch >= '0' && ch <= '9') return pcr_key_vk(ch, 0);
    if (ch == ' ') return pcr_key_vk(0x20, 0);
    if (ch == '\n' || ch == '\r') return pcr_key_vk(0x0D, 0);
    if (ch == '\t') return pcr_key_vk(0x09, 0);
    if (ch == '-') return pcr_key_vk(0xBD, 0);
    if (ch == '=') return pcr_key_vk(0xBB, 0);
    /* Fallback via wtype (Wayland) or xdotool (X11) for punctuation/UTF-8 */
    char utf8[4];
    int n = 0;
    if (ch < 0x80) { utf8[n++] = (char)ch; }
    else if (ch < 0x800) { utf8[n++] = (char)(0xC0 | (ch >> 6)); utf8[n++] = (char)(0x80 | (ch & 0x3F)); }
    else { utf8[n++] = (char)(0xE0 | (ch >> 12)); utf8[n++] = (char)(0x80 | ((ch >> 6) & 0x3F)); utf8[n++] = (char)(0x80 | (ch & 0x3F)); }
    utf8[n] = 0;
    const char* tool = getenv("WAYLAND_DISPLAY") ? "wtype -s 0 -- -" : "xdotool type --clearmodifiers --file -";
    FILE* p = popen(tool, "w");
    if (!p) return 0;
    size_t written = fwrite(utf8, 1, (size_t)n, p);
    int status = pclose(p);
    return written == (size_t)n && status == 0;
}

int32_t pcr_power_action(int32_t kind) {
    if (g_pcr_paused) return 0;
    if (kind == 1) return system("loginctl lock-session >/dev/null 2>&1 || xdg-screensaver lock >/dev/null 2>&1") == 0 ? 1 : 0;
    if (kind == 2) return system("systemctl suspend >/dev/null 2>&1") == 0 ? 1 : 0;
    if (kind == 3) return system("systemctl hibernate >/dev/null 2>&1") == 0 ? 1 : 0;
    if (kind == 4) return system("xset dpms force off >/dev/null 2>&1 || wlr-randr --output HDMI-A-1 --off >/dev/null 2>&1 || vcgencmd display_power 0 >/dev/null 2>&1") == 0 ? 1 : 0;
    if (kind == 5) return system("loginctl terminate-user \"$USER\" >/dev/null 2>&1") == 0 ? 1 : 0;
    if (kind == 6) return system("systemctl poweroff >/dev/null 2>&1") == 0 ? 1 : 0;
    return 0;
}

static int g_cached_w = 1920, g_cached_h = 1080;

int32_t pcr_screen_width(void) {
    pthread_mutex_lock(&g_x11_mu);
    if (ensure_x11() && fn_XDefaultScreen && fn_XDisplayWidth) {
        g_cached_w = fn_XDisplayWidth(g_xdpy, fn_XDefaultScreen(g_xdpy));
    }
    pthread_mutex_unlock(&g_x11_mu);
    return g_cached_w;
}

int32_t pcr_screen_height(void) {
    pthread_mutex_lock(&g_x11_mu);
    if (ensure_x11() && fn_XDefaultScreen && fn_XDisplayHeight) {
        g_cached_h = fn_XDisplayHeight(g_xdpy, fn_XDefaultScreen(g_xdpy));
    }
    pthread_mutex_unlock(&g_x11_mu);
    return g_cached_h;
}

int32_t pcr_cursor_x(void) {
    int rx = 0, ry = 0, wx = 0, wy = 0; unsigned int mask = 0;
    XWindow rr = 0, cr = 0;
    pthread_mutex_lock(&g_x11_mu);
    if (ensure_x11() && fn_XDefaultRootWindow && fn_XQueryPointer) {
        fn_XQueryPointer(g_xdpy, fn_XDefaultRootWindow(g_xdpy), &rr, &cr, &rx, &ry, &wx, &wy, &mask);
    }
    pthread_mutex_unlock(&g_x11_mu);
    return rx;
}

int32_t pcr_cursor_y(void) {
    int rx = 0, ry = 0, wx = 0, wy = 0; unsigned int mask = 0;
    XWindow rr = 0, cr = 0;
    pthread_mutex_lock(&g_x11_mu);
    if (ensure_x11() && fn_XDefaultRootWindow && fn_XQueryPointer) {
        fn_XQueryPointer(g_xdpy, fn_XDefaultRootWindow(g_xdpy), &rr, &cr, &rx, &ry, &wx, &wy, &mask);
    }
    pthread_mutex_unlock(&g_x11_mu);
    return ry;
}

int32_t pcr_is_text_cursor(void) {
    int is_ibeam = 0;
    pthread_mutex_lock(&g_x11_mu);
    if (ensure_x11() && fn_XFixesGetCursorImage && fn_XFree) {
        PCR_XFixesCursorImage* ci = fn_XFixesGetCursorImage(g_xdpy);
        if (ci) {
            if (ci->name && (strstr(ci->name, "xterm") || strstr(ci->name, "text") || strstr(ci->name, "ibeam"))) {
                is_ibeam = 1;
            }
            fn_XFree(ci);
        }
    }
    pthread_mutex_unlock(&g_x11_mu);
    return is_ibeam;
}

int32_t pcr_mouse_abs_click(int32_t x, int32_t y, int32_t button) {
    if (g_pcr_paused) return 0;
    pthread_mutex_lock(&g_x11_mu);
    int moved = 0;
    if (ensure_x11() && fn_XTestFakeMotionEvent) {
        fn_XTestFakeMotionEvent(g_xdpy, -1, x, y, 0);
        if (fn_XFlush) fn_XFlush(g_xdpy);
        moved = 1;
    }
    pthread_mutex_unlock(&g_x11_mu);
    if (!moved) {
        /* Wayland fallback: move via relative delta from top-left reset */
        pcr_mouse_move(-4096, -4096);
        pcr_mouse_move(x, y);
    }
    return pcr_mouse_button(button, 0);
}

int32_t pcr_shell_open(const uint8_t* utf8, size_t len) {
    if (!utf8 || len == 0 || len > 1000) return 0;
    char target[1024];
    memcpy(target, utf8, len);
    target[len] = 0;
    pid_t pid = fork();
    if (pid == 0) {
        int devnull = open("/dev/null", O_RDWR);
        if (devnull >= 0) { dup2(devnull, 0); dup2(devnull, 1); dup2(devnull, 2); close(devnull); }
        execlp("xdg-open", "xdg-open", target, (char*)NULL);
        _exit(127);
    }
    return pid > 0 ? 1 : 0;
}

/* Capture screen via X11 XGetImage or Wayland `grim -t ppm -` (native on Pi Bookworm) */
int32_t pcr_capture_screen_rgba(uint8_t* out_rgba, int32_t dst_w, int32_t dst_h) {
    if (!out_rgba || dst_w <= 0 || dst_h <= 0) return 0;

    pthread_mutex_lock(&g_x11_mu);
    if (ensure_x11() && fn_XGetImage && fn_XDestroyImage && fn_XDefaultRootWindow && fn_XDefaultScreen && fn_XDisplayWidth && fn_XDisplayHeight) {
        int scr = fn_XDefaultScreen(g_xdpy);
        int sw = fn_XDisplayWidth(g_xdpy, scr);
        int sh = fn_XDisplayHeight(g_xdpy, scr);
        g_cached_w = sw; g_cached_h = sh;
        PCR_XImage* img = fn_XGetImage(g_xdpy, fn_XDefaultRootWindow(g_xdpy), 0, 0, (unsigned int)sw, (unsigned int)sh, ~0UL, 2 /*ZPixmap*/);
        if (img && img->data && img->bits_per_pixel >= 24) {
            int bpp = img->bits_per_pixel / 8;
            for (int y = 0; y < dst_h; y++) {
                int sy = (int)((int64_t)y * sh / dst_h);
                const uint8_t* row = (const uint8_t*)img->data + (size_t)sy * (size_t)img->bytes_per_line;
                for (int x = 0; x < dst_w; x++) {
                    int sx = (int)((int64_t)x * sw / dst_w);
                    const uint8_t* px = row + (size_t)sx * (size_t)bpp;
                    size_t off = ((size_t)y * (size_t)dst_w + (size_t)x) * 4u;
                    out_rgba[off + 0] = px[2];
                    out_rgba[off + 1] = px[1];
                    out_rgba[off + 2] = px[0];
                    out_rgba[off + 3] = 255u;
                }
            }
            fn_XDestroyImage(img);
            pthread_mutex_unlock(&g_x11_mu);
            return 1;
        }
        if (img) fn_XDestroyImage(img);
    }
    pthread_mutex_unlock(&g_x11_mu);

    /* Wayland / Raspberry Pi Bookworm (`grim -t ppm -`) fallback */
    FILE* p = popen("grim -t ppm - 2>/dev/null", "r");
    if (!p) return 0;
    char magic[4] = {0};
    int sw = 0, sh = 0, maxv = 0;
    if (fscanf(p, "%2s %d %d %d", magic, &sw, &sh, &maxv) != 4 || strcmp(magic, "P6") != 0 || sw <= 0 || sh <= 0) {
        pclose(p);
        return 0;
    }
    (void)fgetc(p); /* single whitespace byte before RGB raster */
    g_cached_w = sw; g_cached_h = sh;
    size_t rgb_len = (size_t)sw * (size_t)sh * 3u;
    uint8_t* rgb = (uint8_t*)malloc(rgb_len);
    if (!rgb) { pclose(p); return 0; }
    size_t got = fread(rgb, 1, rgb_len, p);
    pclose(p);
    if (got < rgb_len) { free(rgb); return 0; }
    for (int y = 0; y < dst_h; y++) {
        int sy = (int)((int64_t)y * sh / dst_h);
        for (int x = 0; x < dst_w; x++) {
            int sx = (int)((int64_t)x * sw / dst_w);
            size_t soff = ((size_t)sy * (size_t)sw + (size_t)sx) * 3u;
            size_t doff = ((size_t)y * (size_t)dst_w + (size_t)x) * 4u;
            out_rgba[doff + 0] = rgb[soff + 0];
            out_rgba[doff + 1] = rgb[soff + 1];
            out_rgba[doff + 2] = rgb[soff + 2];
            out_rgba[doff + 3] = 255u;
        }
    }
    free(rgb);
    return 1;
}

int32_t pcr_clipboard_get(uint8_t* out_utf8, int32_t max_len) {
    if (!out_utf8 || max_len <= 0) return -1;
    const char* cmd = getenv("WAYLAND_DISPLAY") ? "wl-paste -n 2>/dev/null" : "xclip -o -selection clipboard 2>/dev/null || xsel -ob 2>/dev/null";
    FILE* p = popen(cmd, "r");
    if (!p) return 0;
    size_t n = fread(out_utf8, 1, (size_t)max_len, p);
    pclose(p);
    return (int32_t)n;
}

int32_t pcr_clipboard_set(const uint8_t* utf8, size_t len) {
    if (!utf8) return 0;
    const char* cmd = getenv("WAYLAND_DISPLAY") ? "wl-copy 2>/dev/null" : "xclip -i -selection clipboard 2>/dev/null || xsel -ib 2>/dev/null";
    FILE* p = popen(cmd, "w");
    if (!p) return 0;
    size_t written = fwrite(utf8, 1, len, p);
    int status = pclose(p);
    return written == len && status == 0;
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

    char host[128] = "Linux";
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
                "{\"service\":\"pc-remote\",\"name\":\"%s\",\"port\":%u,\"udp_port\":9522,\"version\":\"1.2.5\",\"platform\":\"linux\"}",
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
