#include <stdint.h>
#include <stddef.h>

typedef uint32_t DWORD;
typedef uint16_t WORD;
typedef int32_t LONG;
typedef int32_t BOOL;
typedef uint32_t UINT;
typedef uintptr_t ULONG_PTR;
typedef uintptr_t WPARAM;
typedef intptr_t LPARAM;
typedef intptr_t LRESULT;
typedef void* HWND;
typedef void* HDC;
typedef void* HBITMAP;
typedef void* HGDIOBJ;
typedef void* HINSTANCE;
typedef void* HANDLE;
typedef void* HGLOBAL;
typedef uint16_t WCHAR;
typedef uintptr_t SOCKET;

#define INVALID_SOCKET ((SOCKET)(~(uintptr_t)0))
#define SOCKET_ERROR   (-1)
#define AF_INET        2
#define SOCK_DGRAM     2
#define IPPROTO_UDP    17
#define SOL_SOCKET     0xFFFF
#define SO_REUSEADDR   0x0004
#define SO_BROADCAST   0x0020

#define INPUT_MOUSE    0u
#define INPUT_KEYBOARD 1u

#define MOUSEEVENTF_MOVE       0x0001u
#define MOUSEEVENTF_LEFTDOWN   0x0002u
#define MOUSEEVENTF_LEFTUP     0x0004u
#define MOUSEEVENTF_RIGHTDOWN  0x0008u
#define MOUSEEVENTF_RIGHTUP    0x0010u
#define MOUSEEVENTF_MIDDLEDOWN 0x0020u
#define MOUSEEVENTF_MIDDLEUP   0x0040u
#define MOUSEEVENTF_WHEEL      0x0800u
#define MOUSEEVENTF_HWHEEL     0x1000u
#define WHEEL_DELTA            120

#define KEYEVENTF_KEYUP        0x0002u
#define KEYEVENTF_UNICODE      0x0004u

#define WM_SYSCOMMAND          0x0112u
#define SC_MONITORPOWER        0xF170u
#define HWND_BROADCAST         ((HWND)(uintptr_t)0xFFFFu)
#define EWX_LOGOFF             0x00000000u
#define EWX_SHUTDOWN           0x00000001u
#define EWX_POWEROFF           0x00000008u

#define SM_CXSCREEN            0
#define SM_CYSCREEN            1
#define CURSOR_SHOWING         0x00000001u
#define IDC_IBEAM              ((const WCHAR*)(uintptr_t)32513u)

#define SRCCOPY        0x00CC0020u
#define HALFTONE       4
#define DIB_RGB_COLORS 0u
#define BI_RGB         0u
#define CP_UTF8        65001u
#define SW_SHOWNORMAL  1
#define CF_UNICODETEXT 13u
#define GMEM_MOVEABLE  0x0002u

typedef struct {
    LONG dx;
    LONG dy;
    DWORD mouseData;
    DWORD dwFlags;
    DWORD time;
    ULONG_PTR dwExtraInfo;
} WIN_MOUSEINPUT;

typedef struct {
    WORD wVk;
    WORD wScan;
    DWORD dwFlags;
    DWORD time;
    ULONG_PTR dwExtraInfo;
} WIN_KEYBDINPUT;

typedef struct {
    DWORD uMsg;
    WORD wParamL;
    WORD wParamH;
} WIN_HARDWAREINPUT;

typedef struct {
    DWORD type;
    union {
        WIN_MOUSEINPUT mi;
        WIN_KEYBDINPUT ki;
        WIN_HARDWAREINPUT hi;
    } u;
} WIN_INPUT;

_Static_assert(sizeof(WIN_INPUT) == 40, "x64 Win32 INPUT struct must be 40 bytes");

typedef void* HCURSOR;

typedef struct {
    LONG x;
    LONG y;
} WIN_POINT;

typedef struct {
    DWORD cbSize;
    DWORD flags;
    HCURSOR hCursor;
    WIN_POINT ptScreenPos;
} WIN_CURSORINFO;

typedef struct {
    DWORD biSize;
    LONG  biWidth;
    LONG  biHeight;
    WORD  biPlanes;
    WORD  biBitCount;
    DWORD biCompression;
    DWORD biSizeImage;
    LONG  biXPelsPerMeter;
    LONG  biYPelsPerMeter;
    DWORD biClrUsed;
    DWORD biClrImportant;
} WIN_BITMAPINFOHEADER;

typedef struct {
    WIN_BITMAPINFOHEADER bmiHeader;
    DWORD bmiColors[1];
} WIN_BITMAPINFO;

typedef struct {
    uint16_t sin_family;
    uint16_t sin_port;
    uint32_t sin_addr;
    uint8_t  sin_zero[8];
} WIN_SOCKADDR_IN;

typedef struct {
    uint8_t raw[408];
} WIN_WSADATA;

typedef DWORD (__stdcall *LPTHREAD_START_ROUTINE)(void* lpParameter);

__declspec(dllimport) UINT __stdcall SendInput(UINT cInputs, WIN_INPUT* pInputs, int cbSize);
__declspec(dllimport) BOOL __stdcall LockWorkStation(void);
__declspec(dllimport) BOOL __stdcall SetSuspendState(BOOL bHibernate, BOOL bForce, BOOL bWakeupEventsDisabled);
__declspec(dllimport) LRESULT __stdcall SendMessageW(HWND hWnd, UINT Msg, WPARAM wParam, LPARAM lParam);
__declspec(dllimport) BOOL __stdcall ExitWindowsEx(UINT uFlags, DWORD dwReason);
__declspec(dllimport) int __stdcall GetSystemMetrics(int nIndex);
__declspec(dllimport) BOOL __stdcall GetCursorPos(WIN_POINT* lpPoint);
__declspec(dllimport) BOOL __stdcall GetCursorInfo(WIN_CURSORINFO* pci);
__declspec(dllimport) HCURSOR __stdcall LoadCursorW(HINSTANCE hInstance, const WCHAR* lpCursorName);
__declspec(dllimport) BOOL __stdcall SetCursorPos(int X, int Y);
__declspec(dllimport) DWORD __stdcall GetLogicalDrives(void);
__declspec(dllimport) int __stdcall MultiByteToWideChar(UINT CodePage, DWORD dwFlags, const char* lpMultiByteStr, int cbMultiByte, WCHAR* lpWideCharStr, int cchWideChar);
__declspec(dllimport) int __stdcall WideCharToMultiByte(UINT CodePage, DWORD dwFlags, const WCHAR* lpWideCharStr, int cchWideChar, char* lpMultiByteStr, int cbMultiByte, const char* lpDefaultChar, BOOL* lpUsedDefaultChar);
__declspec(dllimport) HINSTANCE __stdcall ShellExecuteW(HWND hwnd, const WCHAR* lpOperation, const WCHAR* lpFile, const WCHAR* lpParameters, const WCHAR* lpDirectory, int nShowCmd);
__declspec(dllimport) HDC __stdcall GetDC(HWND hWnd);
__declspec(dllimport) int __stdcall ReleaseDC(HWND hWnd, HDC hDC);
__declspec(dllimport) HDC __stdcall CreateCompatibleDC(HDC hdc);
__declspec(dllimport) BOOL __stdcall DeleteDC(HDC hdc);
__declspec(dllimport) HBITMAP __stdcall CreateCompatibleBitmap(HDC hdc, int cx, int cy);
__declspec(dllimport) HGDIOBJ __stdcall SelectObject(HDC hdc, HGDIOBJ h);
__declspec(dllimport) BOOL __stdcall DeleteObject(HGDIOBJ ho);
__declspec(dllimport) int __stdcall SetStretchBltMode(HDC hdc, int mode);
__declspec(dllimport) BOOL __stdcall StretchBlt(HDC hdcDest, int xDest, int yDest, int wDest, int hDest, HDC hdcSrc, int xSrc, int ySrc, int wSrc, int hSrc, DWORD rop);
__declspec(dllimport) int __stdcall GetDIBits(HDC hdc, HBITMAP hbm, UINT start, UINT cLines, void* lpvBits, WIN_BITMAPINFO* lpbmi, UINT usage);
__declspec(dllimport) BOOL __stdcall OpenClipboard(HWND hWndNewOwner);
__declspec(dllimport) BOOL __stdcall CloseClipboard(void);
__declspec(dllimport) BOOL __stdcall EmptyClipboard(void);
__declspec(dllimport) HANDLE __stdcall GetClipboardData(UINT uFormat);
__declspec(dllimport) HANDLE __stdcall SetClipboardData(UINT uFormat, HANDLE hMem);
__declspec(dllimport) HGLOBAL __stdcall GlobalAlloc(UINT uFlags, size_t dwBytes);
__declspec(dllimport) void* __stdcall GlobalLock(HGLOBAL hMem);
__declspec(dllimport) BOOL __stdcall GlobalUnlock(HGLOBAL hMem);
__declspec(dllimport) BOOL __stdcall GetComputerNameA(char* lpBuffer, DWORD* nSize);
__declspec(dllimport) DWORD __stdcall GetEnvironmentVariableA(const char* lpName, char* lpBuffer, DWORD nSize);
__declspec(dllimport) HANDLE __stdcall CreateThread(void* lpSec, size_t dwStack, LPTHREAD_START_ROUTINE lpStart, void* lpParam, DWORD dwFlags, DWORD* lpTid);
__declspec(dllimport) int __stdcall WSAStartup(WORD wVersionRequested, WIN_WSADATA* lpWSAData);
__declspec(dllimport) SOCKET __stdcall socket(int af, int type, int protocol);
__declspec(dllimport) int __stdcall setsockopt(SOCKET s, int level, int optname, const char* optval, int optlen);
__declspec(dllimport) int __stdcall bind(SOCKET s, const void* name, int namelen);
__declspec(dllimport) int __stdcall recvfrom(SOCKET s, char* buf, int len, int flags, void* from, int* fromlen);
__declspec(dllimport) int __stdcall sendto(SOCKET s, const char* buf, int len, int flags, const void* to, int tolen);
__declspec(dllimport) int __stdcall closesocket(SOCKET s);

static void zero_mem(void* p, size_t n) {
    uint8_t* b = (uint8_t*)p;
    for (size_t i = 0; i < n; i++) b[i] = 0;
}

static uint16_t pcr_htons(uint16_t v) {
    return (uint16_t)((v >> 8) | (v << 8));
}

static size_t cstr_len(const char* s) {
    size_t n = 0;
    while (s && s[n]) n++;
    return n;
}

static int cstr_eq_n(const char* a, const char* b, size_t n) {
    for (size_t i = 0; i < n; i++) {
        if (a[i] != b[i]) return 0;
    }
    return 1;
}

static volatile int32_t g_pcr_paused = 0;

int32_t pcr_is_paused(void) { return g_pcr_paused; }
void pcr_set_paused_flag(int32_t paused) { g_pcr_paused = paused ? 1 : 0; }

int32_t pcr_is_text_cursor(void) {
    WIN_CURSORINFO ci;
    zero_mem(&ci, sizeof(ci));
    ci.cbSize = (DWORD)sizeof(WIN_CURSORINFO);
    if (!GetCursorInfo(&ci) || !(ci.flags & CURSOR_SHOWING)) return 0;
    static HCURSOR s_ibeam = (HCURSOR)0;
    if (!s_ibeam) s_ibeam = LoadCursorW((HINSTANCE)0, IDC_IBEAM);
    return (s_ibeam && ci.hCursor == s_ibeam) ? 1 : 0;
}

int32_t pcr_mouse_move(int32_t dx, int32_t dy) {
    if (g_pcr_paused) return 0;
    WIN_INPUT in;
    zero_mem(&in, sizeof(in));
    in.type = INPUT_MOUSE;
    in.u.mi.dx = dx;
    in.u.mi.dy = dy;
    in.u.mi.dwFlags = MOUSEEVENTF_MOVE;
    return (int32_t)SendInput(1, &in, (int)sizeof(WIN_INPUT));
}

int32_t pcr_mouse_button(int32_t button, int32_t action) {
    if (g_pcr_paused) return 0;
    DWORD down_flag = MOUSEEVENTF_LEFTDOWN;
    DWORD up_flag = MOUSEEVENTF_LEFTUP;
    if (button == 1) {
        down_flag = MOUSEEVENTF_RIGHTDOWN;
        up_flag = MOUSEEVENTF_RIGHTUP;
    } else if (button == 2) {
        down_flag = MOUSEEVENTF_MIDDLEDOWN;
        up_flag = MOUSEEVENTF_MIDDLEUP;
    }

    WIN_INPUT ins[4];
    zero_mem(ins, sizeof(ins));
    UINT count = 0;

    if (action == 1) {
        ins[0].type = INPUT_MOUSE; ins[0].u.mi.dwFlags = down_flag; count = 1;
    } else if (action == 2) {
        ins[0].type = INPUT_MOUSE; ins[0].u.mi.dwFlags = up_flag; count = 1;
    } else if (action == 3) {
        ins[0].type = INPUT_MOUSE; ins[0].u.mi.dwFlags = down_flag;
        ins[1].type = INPUT_MOUSE; ins[1].u.mi.dwFlags = up_flag;
        ins[2].type = INPUT_MOUSE; ins[2].u.mi.dwFlags = down_flag;
        ins[3].type = INPUT_MOUSE; ins[3].u.mi.dwFlags = up_flag;
        count = 4;
    } else {
        ins[0].type = INPUT_MOUSE; ins[0].u.mi.dwFlags = down_flag;
        ins[1].type = INPUT_MOUSE; ins[1].u.mi.dwFlags = up_flag;
        count = 2;
    }
    return (int32_t)SendInput(count, ins, (int)sizeof(WIN_INPUT));
}

int32_t pcr_mouse_scroll(int32_t dx, int32_t dy) {
    if (g_pcr_paused) return 0;
    WIN_INPUT ins[2];
    zero_mem(ins, sizeof(ins));
    UINT count = 0;
    if (dy != 0) {
        ins[count].type = INPUT_MOUSE;
        ins[count].u.mi.dwFlags = MOUSEEVENTF_WHEEL;
        ins[count].u.mi.mouseData = (DWORD)(dy * WHEEL_DELTA);
        count++;
    }
    if (dx != 0) {
        ins[count].type = INPUT_MOUSE;
        ins[count].u.mi.dwFlags = MOUSEEVENTF_HWHEEL;
        ins[count].u.mi.mouseData = (DWORD)(dx * WHEEL_DELTA);
        count++;
    }
    if (count == 0) return 0;
    return (int32_t)SendInput(count, ins, (int)sizeof(WIN_INPUT));
}

int32_t pcr_key_vk(uint16_t vk, int32_t action) {
    if (g_pcr_paused) return 0;
    WIN_INPUT ins[2];
    zero_mem(ins, sizeof(ins));
    UINT count = 0;
    if (action == 1) {
        ins[0].type = INPUT_KEYBOARD; ins[0].u.ki.wVk = vk; count = 1;
    } else if (action == 2) {
        ins[0].type = INPUT_KEYBOARD; ins[0].u.ki.wVk = vk; ins[0].u.ki.dwFlags = KEYEVENTF_KEYUP; count = 1;
    } else {
        ins[0].type = INPUT_KEYBOARD; ins[0].u.ki.wVk = vk;
        ins[1].type = INPUT_KEYBOARD; ins[1].u.ki.wVk = vk; ins[1].u.ki.dwFlags = KEYEVENTF_KEYUP;
        count = 2;
    }
    return (int32_t)SendInput(count, ins, (int)sizeof(WIN_INPUT));
}

int32_t pcr_key_unicode(uint16_t code_unit) {
    if (g_pcr_paused) return 0;
    WIN_INPUT ins[2];
    zero_mem(ins, sizeof(ins));
    ins[0].type = INPUT_KEYBOARD;
    ins[0].u.ki.wScan = code_unit;
    ins[0].u.ki.dwFlags = KEYEVENTF_UNICODE;
    ins[1].type = INPUT_KEYBOARD;
    ins[1].u.ki.wScan = code_unit;
    ins[1].u.ki.dwFlags = KEYEVENTF_UNICODE | KEYEVENTF_KEYUP;
    return (int32_t)SendInput(2, ins, (int)sizeof(WIN_INPUT));
}

int32_t pcr_power_action(int32_t kind) {
    if (g_pcr_paused) return 0;
    if (kind == 1) return LockWorkStation() ? 1 : 0;
    if (kind == 2) return SetSuspendState(0, 0, 0) ? 1 : 0;
    if (kind == 3) return SetSuspendState(1, 0, 0) ? 1 : 0;
    if (kind == 4) {
        SendMessageW(HWND_BROADCAST, WM_SYSCOMMAND, SC_MONITORPOWER, (LPARAM)2);
        return 1;
    }
    if (kind == 5) return ExitWindowsEx(EWX_LOGOFF, 0) ? 1 : 0;
    if (kind == 6) return ExitWindowsEx(EWX_POWEROFF | EWX_SHUTDOWN, 0) ? 1 : 0;
    return 0;
}

int32_t pcr_screen_width(void) { return GetSystemMetrics(SM_CXSCREEN); }
int32_t pcr_screen_height(void) { return GetSystemMetrics(SM_CYSCREEN); }

int32_t pcr_cursor_x(void) {
    WIN_POINT pt;
    return GetCursorPos(&pt) ? (int32_t)pt.x : 0;
}

int32_t pcr_cursor_y(void) {
    WIN_POINT pt;
    return GetCursorPos(&pt) ? (int32_t)pt.y : 0;
}

uint32_t pcr_logical_drives(void) { return (uint32_t)GetLogicalDrives(); }

int32_t pcr_mouse_abs_click(int32_t x, int32_t y, int32_t button) {
    if (g_pcr_paused) return 0;
    SetCursorPos((int)x, (int)y);
    return pcr_mouse_button(button, 0);
}

int32_t pcr_shell_open(const uint8_t* utf8, size_t len) {
    if (!utf8 || len == 0 || len > 1020) return 0;
    WCHAR wbuf[1024];
    int wlen = MultiByteToWideChar(CP_UTF8, 0, (const char*)utf8, (int)len, wbuf, 1023);
    if (wlen <= 0) return 0;
    wbuf[wlen] = 0;
    static const WCHAR op_open[5] = { 'o', 'p', 'e', 'n', 0 };
    HINSTANCE res = ShellExecuteW((HWND)0, op_open, wbuf, (const WCHAR*)0, (const WCHAR*)0, SW_SHOWNORMAL);
    return ((uintptr_t)res > 32u) ? 1 : 0;
}

int32_t pcr_capture_screen_rgba(uint8_t* out_rgba, int32_t dst_w, int32_t dst_h) {
    if (!out_rgba || dst_w <= 0 || dst_h <= 0) return 0;
    int src_w = GetSystemMetrics(SM_CXSCREEN);
    int src_h = GetSystemMetrics(SM_CYSCREEN);
    if (src_w <= 0 || src_h <= 0) return 0;

    HDC screen_dc = GetDC((HWND)0);
    if (!screen_dc) return 0;
    HDC mem_dc = CreateCompatibleDC(screen_dc);
    if (!mem_dc) { ReleaseDC((HWND)0, screen_dc); return 0; }
    HBITMAP bmp = CreateCompatibleBitmap(screen_dc, (int)dst_w, (int)dst_h);
    if (!bmp) { DeleteDC(mem_dc); ReleaseDC((HWND)0, screen_dc); return 0; }

    HGDIOBJ old_obj = SelectObject(mem_dc, (HGDIOBJ)bmp);
    SetStretchBltMode(mem_dc, HALFTONE);
    BOOL ok = StretchBlt(mem_dc, 0, 0, (int)dst_w, (int)dst_h, screen_dc, 0, 0, src_w, src_h, SRCCOPY);

    WIN_BITMAPINFO bmi;
    zero_mem(&bmi, sizeof(bmi));
    bmi.bmiHeader.biSize = (DWORD)sizeof(WIN_BITMAPINFOHEADER);
    bmi.bmiHeader.biWidth = (LONG)dst_w;
    bmi.bmiHeader.biHeight = -(LONG)dst_h;
    bmi.bmiHeader.biPlanes = 1;
    bmi.bmiHeader.biBitCount = 32;
    bmi.bmiHeader.biCompression = BI_RGB;

    int lines = ok ? GetDIBits(mem_dc, bmp, 0, (UINT)dst_h, (void*)out_rgba, &bmi, DIB_RGB_COLORS) : 0;
    SelectObject(mem_dc, old_obj);
    DeleteObject((HGDIOBJ)bmp);
    DeleteDC(mem_dc);
    ReleaseDC((HWND)0, screen_dc);
    if (lines <= 0) return 0;

    size_t px_count = (size_t)dst_w * (size_t)dst_h;
    for (size_t i = 0; i < px_count; i++) {
        size_t off = i * 4u;
        uint8_t b = out_rgba[off];
        out_rgba[off] = out_rgba[off + 2u];
        out_rgba[off + 2u] = b;
        out_rgba[off + 3u] = 255u;
    }
    return 1;
}

// Clipboard get/set (UTF-8)
int32_t pcr_clipboard_get(uint8_t* out_utf8, int32_t max_len) {
    if (!out_utf8 || max_len <= 0) return -1;
    if (!OpenClipboard((HWND)0)) return -1;
    HANDLE h = GetClipboardData(CF_UNICODETEXT);
    if (!h) { CloseClipboard(); return 0; }
    const WCHAR* ws = (const WCHAR*)GlobalLock(h);
    int written = 0;
    if (ws) {
        written = WideCharToMultiByte(CP_UTF8, 0, ws, -1, (char*)out_utf8, (int)max_len, (const char*)0, (BOOL*)0);
        if (written > 0) written -= 1; // exclude trailing NUL
        GlobalUnlock(h);
    }
    CloseClipboard();
    return (int32_t)written;
}

int32_t pcr_clipboard_set(const uint8_t* utf8, size_t len) {
    if (!utf8) return 0;
    int wlen = MultiByteToWideChar(CP_UTF8, 0, (const char*)utf8, (int)len, (WCHAR*)0, 0);
    if (wlen < 0) return 0;
    HGLOBAL hmem = GlobalAlloc(GMEM_MOVEABLE, (size_t)(wlen + 1) * sizeof(WCHAR));
    if (!hmem) return 0;
    WCHAR* dst = (WCHAR*)GlobalLock(hmem);
    if (!dst) return 0;
    if (wlen > 0) {
        MultiByteToWideChar(CP_UTF8, 0, (const char*)utf8, (int)len, dst, wlen);
    }
    dst[wlen] = 0;
    GlobalUnlock(hmem);
    if (!OpenClipboard((HWND)0)) return 0;
    EmptyClipboard();
    SetClipboardData(CF_UNICODETEXT, (HANDLE)hmem);
    CloseClipboard();
    return 1;
}

int32_t pcr_hostname(uint8_t* out_utf8, int32_t max_len) {
    if (!out_utf8 || max_len <= 1) return 0;
    DWORD sz = (DWORD)(max_len - 1);
    if (!GetComputerNameA((char*)out_utf8, &sz)) return 0;
    return (int32_t)sz;
}

int32_t pcr_platform_id(uint8_t* out_utf8, int32_t max_len) {
    const char* s = "windows";
    int32_t n = 7;
    if (!out_utf8 || max_len <= n) return 0;
    for (int32_t i = 0; i < n; i++) out_utf8[i] = (uint8_t)s[i];
    return n;
}

int32_t pcr_home_dir(uint8_t* out_utf8, int32_t max_len) {
    if (!out_utf8 || max_len <= 1) return 0;
    DWORD n = GetEnvironmentVariableA("USERPROFILE", (char*)out_utf8, (DWORD)(max_len - 1));
    if (n == 0 || n >= (DWORD)(max_len - 1)) return 0;
    return (int32_t)n;
}

// UDP Discovery (port 9521) + Sub-1ms Authenticated UDP Input Fast-Path (port 9522)
extern void br_start(uint16_t);
extern void br_register(const uint8_t*, size_t);
extern int32_t br_input(const char*, int32_t*);
#define MAX_UDP_TOKENS 32
static char g_udp_tokens[MAX_UDP_TOKENS][65];
static volatile int32_t g_udp_token_count = 0;
static volatile uint16_t g_http_port = 9524;
static volatile int32_t g_udp_started = 0;

int32_t pcr_udp_register_token(const uint8_t* tok, size_t len) {
    if (!tok || len != 64) return 0;
    int32_t idx = g_udp_token_count;
    if (idx >= MAX_UDP_TOKENS) idx = MAX_UDP_TOKENS - 1;
    for (size_t i = 0; i < 64; i++) g_udp_tokens[idx][i] = (char)tok[i];
    g_udp_tokens[idx][64] = 0;
    br_register(tok, (size_t)idx);
    if (g_udp_token_count < MAX_UDP_TOKENS) g_udp_token_count = idx + 1;
    return 1;
}

static int udp_token_valid(const char* tok) {
    int32_t n = g_udp_token_count;
    for (int32_t i = 0; i < n; i++) {
        if (cstr_eq_n(g_udp_tokens[i], tok, 64)) return 1;
    }
    return 0;
}

static int32_t parse_i32(const char* s, const char** next) {
    int32_t sign = 1;
    if (*s == '-') { sign = -1; s++; }
    else if (*s == '+') { s++; }
    int32_t v = 0;
    while (*s >= '0' && *s <= '9') {
        v = v * 10 + (*s - '0');
        s++;
    }
    if (next) *next = s;
    return v * sign;
}

static void append_str(char* dst, size_t* pos, size_t cap, const char* src) {
    while (src && *src && *pos + 1 < cap) {
        dst[(*pos)++] = *src++;
    }
    dst[*pos] = 0;
}

static void append_u32(char* dst, size_t* pos, size_t cap, uint32_t v) {
    char tmp[16];
    int n = 0;
    if (v == 0) tmp[n++] = '0';
    else {
        while (v > 0 && n < 15) { tmp[n++] = (char)('0' + (v % 10)); v /= 10; }
    }
    while (n > 0 && *pos + 1 < cap) dst[(*pos)++] = tmp[--n];
    dst[*pos] = 0;
}

static DWORD __stdcall discovery_thread(void* param) {
    (void)param;
    SOCKET s = socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP);
    if (s == INVALID_SOCKET) return 0;
    int one = 1;
    setsockopt(s, SOL_SOCKET, SO_REUSEADDR, (const char*)&one, sizeof(one));
    WIN_SOCKADDR_IN addr;
    zero_mem(&addr, sizeof(addr));
    addr.sin_family = AF_INET;
    addr.sin_port = pcr_htons(9521);
    addr.sin_addr = 0;
    if (bind(s, &addr, sizeof(addr)) == SOCKET_ERROR) {
        closesocket(s);
        return 0;
    }

    char host[128];
    DWORD hsz = sizeof(host) - 1;
    if (!GetComputerNameA(host, &hsz)) {
        host[0] = 'P'; host[1] = 'C'; host[2] = 0;
    } else {
        host[hsz] = 0;
    }

    char buf[256];
    WIN_SOCKADDR_IN from;
    for (;;) {
        int fromlen = sizeof(from);
        int r = recvfrom(s, buf, sizeof(buf) - 1, 0, &from, &fromlen);
        if (r <= 0) continue;
        buf[r] = 0;
        if (r >= 16 && cstr_eq_n(buf, "PCREMOTE_DISCOVER", 17)) {
            char reply[256];
            size_t p = 0;
            append_str(reply, &p, sizeof(reply), "{\"service\":\"pc-remote\",\"name\":\"");
            append_str(reply, &p, sizeof(reply), host);
            append_str(reply, &p, sizeof(reply), "\",\"port\":");
    append_u32(reply, &p, sizeof(reply), 9523u);
            append_str(reply, &p, sizeof(reply), ",\"udp_port\":9522,\"version\":\"1.2.5\",\"platform\":\"windows\"}");
            sendto(s, reply, (int)cstr_len(reply), 0, &from, fromlen);
        }
    }
    return 0;
}

// Fast-path authenticated UDP input packet format:
//   M:<64-char-token>:<dx>:<dy>    -> relative mouse move
//   S:<64-char-token>:<dx>:<dy>    -> mouse scroll
//   B:<64-char-token>:<btn>:<act>  -> mouse button
static DWORD __stdcall fast_input_thread(void* param) {
    (void)param;
    SOCKET s = socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP);
    if (s == INVALID_SOCKET) return 0;
    int one = 1;
    setsockopt(s, SOL_SOCKET, SO_REUSEADDR, (const char*)&one, sizeof(one));
    WIN_SOCKADDR_IN addr;
    zero_mem(&addr, sizeof(addr));
    addr.sin_family = AF_INET;
    addr.sin_port = pcr_htons(9522);
    addr.sin_addr = 0;
    if (bind(s, &addr, sizeof(addr)) == SOCKET_ERROR) {
        closesocket(s);
        return 0;
    }

    char buf[256];
    WIN_SOCKADDR_IN from;
    for (;;) {
        int fromlen = sizeof(from);
        int r = recvfrom(s, buf, sizeof(buf) - 1, 0, &from, &fromlen);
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
        const char* p = buf + 67;
        int32_t a = parse_i32(p, &p);
        if (*p != ':') continue;
        p++;
        int32_t b = parse_i32(p, &p);
        if (buf[0] == 'M') pcr_mouse_move(a, b);
        else if (buf[0] == 'S') pcr_mouse_scroll(a, b);
        else if (buf[0] == 'B') pcr_mouse_button(a, b);
    }
    return 0;
}

int32_t pcr_start_udp_services(uint16_t http_port) {
    if (g_udp_started) return 1;
    g_http_port = http_port;
    br_start(http_port);
    WIN_WSADATA wsa;
    WSAStartup(0x0202, &wsa);
    CreateThread((void*)0, 0, discovery_thread, (void*)0, 0, (DWORD*)0);
    CreateThread((void*)0, 0, fast_input_thread, (void*)0, 0, (DWORD*)0);
    g_udp_started = 1;
    return 1;
}

int32_t pcr_start_tls(uint16_t http_port) {
    br_start(http_port);
    return 1;
}
