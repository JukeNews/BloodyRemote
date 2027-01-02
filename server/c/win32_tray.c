#include <stdint.h>
#include <stddef.h>
#include "icon_data.h"

typedef uint32_t DWORD;
typedef uint16_t WORD;
typedef int32_t LONG;
typedef int32_t BOOL;
typedef uint32_t UINT;
typedef uint16_t WCHAR;
typedef uintptr_t WPARAM;
typedef intptr_t LPARAM;
typedef intptr_t LRESULT;
typedef uintptr_t ATOM;
typedef void* HWND;
typedef void* HICON;
typedef void* HCURSOR;
typedef void* HBRUSH;
typedef void* HMENU;
typedef void* HINSTANCE;
typedef void* HANDLE;
typedef void* HGLOBAL;
typedef uintptr_t SOCKET;

typedef LRESULT (__stdcall *WNDPROC)(HWND, UINT, WPARAM, LPARAM);
typedef DWORD (__stdcall *LPTHREAD_START_ROUTINE)(void* lpParameter);

#define INVALID_HANDLE_VALUE ((HANDLE)(intptr_t)-1)
#define INVALID_SOCKET       ((SOCKET)(~(uintptr_t)0))
#define CP_UTF8              65001u
#define SW_SHOWNORMAL        1
#define CF_UNICODETEXT       13u
#define GMEM_MOVEABLE        0x0002u

#define GENERIC_WRITE        0x40000000u
#define FILE_SHARE_READ      0x00000001u
#define FILE_SHARE_WRITE     0x00000002u
#define OPEN_ALWAYS          4u
#define FILE_ATTRIBUTE_NORMAL 0x80u
#define FILE_END             2u

#define WM_DESTROY           0x0002u
#define WM_CLOSE             0x0010u
#define WM_COMMAND           0x0111u
#define WM_APP               0x8000u
#define WM_TRAYICON          (WM_APP + 1u)
#define WM_LBUTTONDBLCLK     0x0203u
#define WM_RBUTTONUP         0x0205u

#define NIM_ADD              0x00000000u
#define NIM_MODIFY           0x00000001u
#define NIM_DELETE           0x00000002u
#define NIF_MESSAGE          0x00000001u
#define NIF_ICON             0x00000002u
#define NIF_TIP              0x00000004u

#define MF_STRING            0x00000000u
#define MF_SEPARATOR         0x00000800u
#define MF_GRAYED            0x00000001u
#define MF_DISABLED          0x00000002u
#define TPM_RIGHTBUTTON      0x0002u
#define TPM_BOTTOMALIGN      0x0020u
#define TPM_LEFTALIGN        0x0000u
#define TPM_NONOTIFY         0x0080u
#define TPM_RETURNCMD        0x0100u

extern void br_check_updates(int manual);
extern void br_start_updates(void);
extern int br_auto_enabled(void);
extern void br_set_auto(int enabled);
#define IDM_UPDATE           109u
#define IDM_AUTO             110u
#define IDM_COPY_PIN         101u
#define IDM_TOGGLE_PAUSE     102u
#define IDM_MANAGER          103u
#define IDM_CLIENT           104u
#define IDM_LOGS             105u
#define IDM_KOFI             106u
#define IDM_EXIT             107u
#define IDM_GOFUNDME         108u

#define AF_INET              2
#define SOCK_DGRAM           2
#define IPPROTO_UDP          17

typedef struct {
    LONG x;
    LONG y;
} TRAY_POINT;

typedef struct {
    UINT cbSize;
    UINT style;
    WNDPROC lpfnWndProc;
    int cbClsExtra;
    int cbWndExtra;
    HINSTANCE hInstance;
    HICON hIcon;
    HCURSOR hCursor;
    HBRUSH hbrBackground;
    const WCHAR* lpszMenuName;
    const WCHAR* lpszClassName;
    HICON hIconSm;
} TRAY_WNDCLASSEXW;

typedef struct {
    HWND hwnd;
    UINT message;
    WPARAM wParam;
    LPARAM lParam;
    DWORD time;
    TRAY_POINT pt;
} TRAY_MSG;

typedef struct {
    DWORD cbSize;
    HWND hWnd;
    UINT uID;
    UINT uFlags;
    UINT uCallbackMessage;
    HICON hIcon;
    WCHAR szTip[128];
    DWORD dwState;
    DWORD dwStateMask;
    WCHAR szInfo[256];
    UINT uVersion;
    WCHAR szInfoTitle[64];
    DWORD dwInfoFlags;
    uint8_t guidItem[16];
    HICON hBalloonIcon;
} TRAY_NOTIFYICONDATAW;

_Static_assert(sizeof(TRAY_NOTIFYICONDATAW) == 976, "x64 NOTIFYICONDATAW must be 976 bytes");

typedef struct {
    WORD wYear;
    WORD wMonth;
    WORD wDayOfWeek;
    WORD wDay;
    WORD wHour;
    WORD wMinute;
    WORD wSecond;
    WORD wMilliseconds;
} TRAY_SYSTEMTIME;

typedef struct {
    uint16_t sin_family;
    uint16_t sin_port;
    uint32_t sin_addr;
    uint8_t  sin_zero[8];
} TRAY_SOCKADDR_IN;

typedef struct {
    uint8_t raw[408];
} TRAY_WSADATA;

typedef struct {
    int32_t lock;
} TRAY_DUMMY;

extern int32_t pcr_is_paused(void);
extern void pcr_set_paused_flag(int32_t paused);

__declspec(dllimport) HINSTANCE __stdcall GetModuleHandleW(const WCHAR* lpModuleName);
__declspec(dllimport) ATOM __stdcall RegisterClassExW(const TRAY_WNDCLASSEXW* lpwcx);
__declspec(dllimport) HWND __stdcall CreateWindowExW(DWORD dwExStyle, const WCHAR* lpClassName, const WCHAR* lpWindowName, DWORD dwStyle, int X, int Y, int nWidth, int nHeight, HWND hWndParent, HMENU hMenu, HINSTANCE hInstance, void* lpParam);
__declspec(dllimport) LRESULT __stdcall DefWindowProcW(HWND hWnd, UINT Msg, WPARAM wParam, LPARAM lParam);
__declspec(dllimport) BOOL __stdcall GetMessageW(TRAY_MSG* lpMsg, HWND hWnd, UINT wMsgFilterMin, UINT wMsgFilterMax);
__declspec(dllimport) BOOL __stdcall TranslateMessage(const TRAY_MSG* lpMsg);
__declspec(dllimport) LRESULT __stdcall DispatchMessageW(const TRAY_MSG* lpMsg);
__declspec(dllimport) void __stdcall PostQuitMessage(int nExitCode);
__declspec(dllimport) BOOL __stdcall Shell_NotifyIconW(DWORD dwMessage, TRAY_NOTIFYICONDATAW* lpData);
__declspec(dllimport) HMENU __stdcall CreatePopupMenu(void);
__declspec(dllimport) BOOL __stdcall DestroyMenu(HMENU hMenu);
__declspec(dllimport) BOOL __stdcall AppendMenuW(HMENU hMenu, UINT uFlags, uintptr_t uIDNewItem, const WCHAR* lpNewItem);
__declspec(dllimport) BOOL __stdcall TrackPopupMenu(HMENU hMenu, UINT uFlags, int x, int y, int nReserved, HWND hWnd, const void* prcRect);
__declspec(dllimport) BOOL __stdcall SetForegroundWindow(HWND hWnd);
__declspec(dllimport) BOOL __stdcall GetCursorPos(TRAY_POINT* lpPoint);
__declspec(dllimport) HICON __stdcall CreateIconFromResourceEx(uint8_t* presbits, DWORD dwResSize, BOOL fIcon, DWORD dwVer, int cxDesired, int cyDesired, UINT Flags);
__declspec(dllimport) int __stdcall GetSystemMetrics(int nIndex);
__declspec(dllimport) HINSTANCE __stdcall ShellExecuteW(HWND hwnd, const WCHAR* lpOperation, const WCHAR* lpFile, const WCHAR* lpParameters, const WCHAR* lpDirectory, int nShowCmd);
__declspec(dllimport) BOOL __stdcall OpenClipboard(HWND hWndNewOwner);
__declspec(dllimport) BOOL __stdcall CloseClipboard(void);
__declspec(dllimport) BOOL __stdcall EmptyClipboard(void);
__declspec(dllimport) HANDLE __stdcall SetClipboardData(UINT uFormat, HANDLE hMem);
__declspec(dllimport) HGLOBAL __stdcall GlobalAlloc(UINT uFlags, size_t dwBytes);
__declspec(dllimport) void* __stdcall GlobalLock(HGLOBAL hMem);
__declspec(dllimport) BOOL __stdcall GlobalUnlock(HGLOBAL hMem);
__declspec(dllimport) int __stdcall MultiByteToWideChar(UINT CodePage, DWORD dwFlags, const char* lpMultiByteStr, int cbMultiByte, WCHAR* lpWideCharStr, int cchWideChar);
__declspec(dllimport) DWORD __stdcall GetEnvironmentVariableW(const WCHAR* lpName, WCHAR* lpBuffer, DWORD nSize);
__declspec(dllimport) BOOL __stdcall CreateDirectoryW(const WCHAR* lpPathName, void* lpSecurityAttributes);
__declspec(dllimport) HANDLE __stdcall CreateFileW(const WCHAR* lpFileName, DWORD dwDesiredAccess, DWORD dwShareMode, void* lpSecurityAttributes, DWORD dwCreationDisposition, DWORD dwFlagsAndAttributes, HANDLE hTemplateFile);
__declspec(dllimport) DWORD __stdcall SetFilePointer(HANDLE hFile, LONG lDistanceToMove, LONG* lpDistanceToMoveHigh, DWORD dwMoveMethod);
__declspec(dllimport) BOOL __stdcall WriteFile(HANDLE hFile, const void* lpBuffer, DWORD nNumberOfBytesToWrite, DWORD* lpNumberOfBytesWritten, void* lpOverlapped);
__declspec(dllimport) BOOL __stdcall CloseHandle(HANDLE hObject);
__declspec(dllimport) void __stdcall GetLocalTime(TRAY_SYSTEMTIME* lpSystemTime);
__declspec(dllimport) HANDLE __stdcall CreateThread(void* lpSec, size_t dwStack, LPTHREAD_START_ROUTINE lpStart, void* lpParam, DWORD dwFlags, DWORD* lpTid);
__declspec(dllimport) void __stdcall ExitProcess(UINT uExitCode);
__declspec(dllimport) int __stdcall WSAStartup(WORD wVersionRequested, TRAY_WSADATA* lpWSAData);
__declspec(dllimport) SOCKET __stdcall socket(int af, int type, int protocol);
__declspec(dllimport) int __stdcall connect(SOCKET s, const void* name, int namelen);
__declspec(dllimport) int __stdcall getsockname(SOCKET s, void* name, int* namelen);
__declspec(dllimport) int __stdcall closesocket(SOCKET s);

static void t_zero(void* p, size_t n) {
    uint8_t* b = (uint8_t*)p;
    for (size_t i = 0; i < n; i++) b[i] = 0;
}

static size_t t_slen(const char* s) {
    size_t n = 0;
    while (s && s[n]) n++;
    return n;
}

static size_t t_wlen(const WCHAR* s) {
    size_t n = 0;
    while (s && s[n]) n++;
    return n;
}

static void t_wappend(WCHAR* dst, size_t* pos, size_t cap, const char* ascii) {
    while (ascii && *ascii && *pos + 1 < cap) {
        dst[(*pos)++] = (WCHAR)(uint8_t)*ascii++;
    }
    dst[*pos] = 0;
}

static void t_wappend_u32(WCHAR* dst, size_t* pos, size_t cap, uint32_t v) {
    char tmp[16];
    int n = 0;
    if (v == 0) tmp[n++] = '0';
    else {
        while (v > 0 && n < 15) { tmp[n++] = (char)('0' + (v % 10)); v /= 10; }
    }
    while (n > 0 && *pos + 1 < cap) dst[(*pos)++] = (WCHAR)(uint8_t)tmp[--n];
    dst[*pos] = 0;
}

static void t_cappend(char* dst, size_t* pos, size_t cap, const char* src) {
    while (src && *src && *pos + 1 < cap) dst[(*pos)++] = *src++;
    dst[*pos] = 0;
}

static void t_cappend_u32(char* dst, size_t* pos, size_t cap, uint32_t v) {
    char tmp[16];
    int n = 0;
    if (v == 0) tmp[n++] = '0';
    else {
        while (v > 0 && n < 15) { tmp[n++] = (char)('0' + (v % 10)); v /= 10; }
    }
    while (n > 0 && *pos + 1 < cap) dst[(*pos)++] = tmp[--n];
    dst[*pos] = 0;
}

static void t_cappend_2d(char* dst, size_t* pos, size_t cap, uint32_t v) {
    if (*pos + 2 < cap) {
        dst[(*pos)++] = (char)('0' + ((v / 10) % 10));
        dst[(*pos)++] = (char)('0' + (v % 10));
        dst[*pos] = 0;
    }
}

static volatile uint16_t g_tray_port = 9520;
static char g_tray_pin[16] = "000000";
static volatile int32_t g_active_conns = 0;
static volatile int32_t g_total_paired = 0;
static volatile int32_t g_tray_started = 0;
static HWND g_tray_hwnd = (HWND)0;
static TRAY_NOTIFYICONDATAW g_nid;
static WCHAR g_log_dir[512];
static WCHAR g_log_path[560];
static int g_log_init = 0;

static void ensure_log_path(void) {
    if (g_log_init) return;
    static const WCHAR env_local[] = L"LOCALAPPDATA";
    static const WCHAR sub_dir[] = L"\\PC Remote";
    static const WCHAR file_name[] = L"\\server.log";
    DWORD n = GetEnvironmentVariableW(env_local, g_log_dir, 460);
    if (n == 0 || n >= 460) {
        g_log_dir[0] = L'.'; g_log_dir[1] = 0;
    }
    size_t p = t_wlen(g_log_dir);
    for (size_t i = 0; sub_dir[i] && p + 1 < 512; i++) g_log_dir[p++] = sub_dir[i];
    g_log_dir[p] = 0;
    CreateDirectoryW(g_log_dir, (void*)0);

    size_t lp = 0;
    for (size_t i = 0; g_log_dir[i] && lp + 1 < 560; i++) g_log_path[lp++] = g_log_dir[i];
    for (size_t i = 0; file_name[i] && lp + 1 < 560; i++) g_log_path[lp++] = file_name[i];
    g_log_path[lp] = 0;
    g_log_init = 1;
}

static void write_log_cstr(const char* msg) {
    ensure_log_path();
    HANDLE h = CreateFileW(g_log_path, GENERIC_WRITE, FILE_SHARE_READ | FILE_SHARE_WRITE,
                           (void*)0, OPEN_ALWAYS, FILE_ATTRIBUTE_NORMAL, (HANDLE)0);
    if (h == INVALID_HANDLE_VALUE) return;
    SetFilePointer(h, 0, (LONG*)0, FILE_END);

    TRAY_SYSTEMTIME st;
    GetLocalTime(&st);
    char prefix[32];
    size_t p = 0;
    prefix[p++] = '[';
    t_cappend_u32(prefix, &p, sizeof(prefix), st.wYear);
    prefix[p++] = '-';
    t_cappend_2d(prefix, &p, sizeof(prefix), st.wMonth);
    prefix[p++] = '-';
    t_cappend_2d(prefix, &p, sizeof(prefix), st.wDay);
    prefix[p++] = ' ';
    t_cappend_2d(prefix, &p, sizeof(prefix), st.wHour);
    prefix[p++] = ':';
    t_cappend_2d(prefix, &p, sizeof(prefix), st.wMinute);
    prefix[p++] = ':';
    t_cappend_2d(prefix, &p, sizeof(prefix), st.wSecond);
    t_cappend(prefix, &p, sizeof(prefix), "] ");

    DWORD written = 0;
    WriteFile(h, prefix, (DWORD)p, &written, (void*)0);
    size_t mlen = t_slen(msg);
    if (mlen > 0) WriteFile(h, msg, (DWORD)mlen, &written, (void*)0);
    if (mlen == 0 || msg[mlen - 1] != '\n') {
        static const char crlf[2] = { '\r', '\n' };
        WriteFile(h, crlf, 2, &written, (void*)0);
    }
    CloseHandle(h);
}

int32_t pcr_log_line(const uint8_t* utf8, size_t len) {
    char buf[1024];
    size_t copy = len < sizeof(buf) - 1 ? len : sizeof(buf) - 1;
    for (size_t i = 0; i < copy; i++) buf[i] = (char)utf8[i];
    buf[copy] = 0;
    write_log_cstr(buf);
    return 1;
}

int32_t pcr_lan_ip(uint8_t* out_utf8, int32_t max_len) {
    if (!out_utf8 || max_len < 16) return 0;
    TRAY_WSADATA wsa;
    WSAStartup(0x0202, &wsa);
    SOCKET s = socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP);
    if (s == INVALID_SOCKET) return 0;
    TRAY_SOCKADDR_IN dst;
    t_zero(&dst, sizeof(dst));
    dst.sin_family = AF_INET;
    dst.sin_port = (uint16_t)((53u >> 8) | (53u << 8));
    dst.sin_addr = (8u) | (8u << 8) | (8u << 16) | (8u << 24);
    int ok = connect(s, &dst, sizeof(dst));
    TRAY_SOCKADDR_IN local;
    t_zero(&local, sizeof(local));
    int llen = sizeof(local);
    if (ok == 0 && getsockname(s, &local, &llen) == 0 && local.sin_addr != 0) {
        uint8_t* b = (uint8_t*)&local.sin_addr;
        char tmp[32];
        size_t p = 0;
        t_cappend_u32(tmp, &p, sizeof(tmp), b[0]);
        tmp[p++] = '.';
        t_cappend_u32(tmp, &p, sizeof(tmp), b[1]);
        tmp[p++] = '.';
        t_cappend_u32(tmp, &p, sizeof(tmp), b[2]);
        tmp[p++] = '.';
        t_cappend_u32(tmp, &p, sizeof(tmp), b[3]);
        closesocket(s);
        if ((int32_t)p < max_len) {
            for (size_t i = 0; i < p; i++) out_utf8[i] = (uint8_t)tmp[i];
            return (int32_t)p;
        }
        return 0;
    }
    closesocket(s);
    return 0;
}

static void open_url_ascii(const char* url) {
    WCHAR wbuf[256];
    size_t p = 0;
    t_wappend(wbuf, &p, 256, url);
    ShellExecuteW((HWND)0, L"open", wbuf, (const WCHAR*)0, (const WCHAR*)0, SW_SHOWNORMAL);
}

static void open_manager_url(const char* hash) {
    char url[128];
    size_t p = 0;
    t_cappend(url, &p, sizeof(url), "http://localhost:");
    t_cappend_u32(url, &p, sizeof(url), (uint32_t)g_tray_port);
    t_cappend(url, &p, sizeof(url), hash);
    open_url_ascii(url);
}

static void copy_pin_to_clipboard(void) {
    size_t n = t_slen(g_tray_pin);
    HGLOBAL hmem = GlobalAlloc(GMEM_MOVEABLE, (n + 1) * sizeof(WCHAR));
    if (!hmem) return;
    WCHAR* dst = (WCHAR*)GlobalLock(hmem);
    if (!dst) return;
    for (size_t i = 0; i < n; i++) dst[i] = (WCHAR)(uint8_t)g_tray_pin[i];
    dst[n] = 0;
    GlobalUnlock(hmem);
    if (!OpenClipboard(g_tray_hwnd)) return;
    EmptyClipboard();
    SetClipboardData(CF_UNICODETEXT, (HANDLE)hmem);
    CloseClipboard();
}

static void update_tray_tooltip(void) {
    if (!g_tray_hwnd) return;
    size_t p = 0;
    t_wappend(g_nid.szTip, &p, 128, "Bloody Remote");
    if (pcr_is_paused()) {
        t_wappend(g_nid.szTip, &p, 128, " (Paused)");
    } else {
        t_wappend(g_nid.szTip, &p, 128, " - ");
        t_wappend_u32(g_nid.szTip, &p, 128, (uint32_t)g_active_conns);
        t_wappend(g_nid.szTip, &p, 128, " active");
    }
    t_wappend(g_nid.szTip, &p, 128, " | PIN: ");
    t_wappend(g_nid.szTip, &p, 128, g_tray_pin);
    g_nid.uFlags = NIF_TIP;
    Shell_NotifyIconW(NIM_MODIFY, &g_nid);
}

static void show_context_menu(HWND hwnd) {
    HMENU menu = CreatePopupMenu();
    if (!menu) return;

    WCHAR status[128];
    size_t p = 0;
    if (pcr_is_paused()) {
        t_wappend(status, &p, 128, "Paused ");
        if (p + 2 < 128) { status[p++] = 0x00B7; status[p++] = L' '; status[p] = 0; }
    } else {
        t_wappend_u32(status, &p, 128, (uint32_t)g_active_conns);
        t_wappend(status, &p, 128, " connection(s) ");
        if (p + 2 < 128) { status[p++] = 0x00B7; status[p++] = L' '; status[p] = 0; }
    }
    t_wappend(status, &p, 128, "PIN: ");
    t_wappend(status, &p, 128, g_tray_pin);

    AppendMenuW(menu, MF_STRING | MF_GRAYED | MF_DISABLED, 0, status);
    AppendMenuW(menu, MF_SEPARATOR, 0, (const WCHAR*)0);
    extern const char* br_label(void);
    const char* fingerprint = br_label();
    if (fingerprint) {
        p = 0;
        t_wappend(status, &p, 128, "TLS: ");
        t_wappend(status, &p, 128, fingerprint);
        AppendMenuW(menu, MF_STRING | MF_GRAYED | MF_DISABLED, 0, status);
    }
    AppendMenuW(menu, MF_STRING, IDM_COPY_PIN, L"Copy Pairing PIN");
    AppendMenuW(menu, MF_STRING, IDM_TOGGLE_PAUSE, pcr_is_paused() ? L"Start Server" : L"Stop Server");
    AppendMenuW(menu, MF_STRING, IDM_MANAGER, L"Manager...");
    AppendMenuW(menu, MF_STRING, IDM_CLIENT, L"Client...");
    AppendMenuW(menu, MF_SEPARATOR, 0, (const WCHAR*)0);
    AppendMenuW(menu, MF_STRING, IDM_LOGS, L"Logs...");
    AppendMenuW(menu, MF_STRING, IDM_UPDATE, L"Check for updates...");
    AppendMenuW(menu, MF_STRING | (br_auto_enabled() ? 8u : 0u), IDM_AUTO, L"Automatically check for updates");
    AppendMenuW(menu, MF_SEPARATOR, 0, (const WCHAR*)0);
    AppendMenuW(menu, MF_STRING, IDM_GOFUNDME, L"GoFundMe (Medical Bills)...");
    AppendMenuW(menu, MF_STRING, IDM_KOFI, L"Support on Ko-fi...");
    AppendMenuW(menu, MF_SEPARATOR, 0, (const WCHAR*)0);
    AppendMenuW(menu, MF_STRING, IDM_EXIT, L"Exit");

    TRAY_POINT pt;
    GetCursorPos(&pt);
    SetForegroundWindow(hwnd);
    UINT cmd = (UINT)TrackPopupMenu(menu, TPM_RIGHTBUTTON | TPM_BOTTOMALIGN | TPM_LEFTALIGN | TPM_RETURNCMD | TPM_NONOTIFY, pt.x, pt.y, 0, hwnd, (const void*)0);
    DestroyMenu(menu);

    if (cmd == IDM_COPY_PIN) {
        copy_pin_to_clipboard();
        write_log_cstr("Tray: copied pairing PIN to clipboard");
    } else if (cmd == IDM_TOGGLE_PAUSE) {
        int32_t next = pcr_is_paused() ? 0 : 1;
        pcr_set_paused_flag(next);
        write_log_cstr(next ? "Tray: server paused" : "Tray: server resumed");
        update_tray_tooltip();
    } else if (cmd == IDM_MANAGER) {
        open_manager_url("/");
    } else if (cmd == IDM_CLIENT) {
        open_manager_url("/#pad");
    } else if (cmd == IDM_LOGS) {
        ensure_log_path();
        write_log_cstr("Tray: opening server.log");
        ShellExecuteW((HWND)0, L"open", g_log_path, (const WCHAR*)0, (const WCHAR*)0, SW_SHOWNORMAL);
    } else if (cmd == IDM_UPDATE) {
        br_check_updates(1);
    } else if (cmd == IDM_AUTO) {
        br_set_auto(!br_auto_enabled());
    } else if (cmd == IDM_GOFUNDME) {
        open_url_ascii("https://gofund.me/267a0abd9");
    } else if (cmd == IDM_KOFI) {
        open_url_ascii("https://ko-fi.com/juke");
    } else if (cmd == IDM_EXIT) {
        write_log_cstr("Tray: exiting Bloody Remote Server");
        Shell_NotifyIconW(NIM_DELETE, &g_nid);
        ExitProcess(0);
    }
}

static LRESULT __stdcall tray_wndproc(HWND hwnd, UINT msg, WPARAM wParam, LPARAM lParam) {
    if (msg == WM_TRAYICON) {
        UINT ev = (UINT)(lParam & 0xFFFFu);
        if (ev == WM_RBUTTONUP) {
            show_context_menu(hwnd);
            return 0;
        }
        if (ev == WM_LBUTTONDBLCLK) {
            open_manager_url("/");
            return 0;
        }
    } else if (msg == WM_DESTROY) {
        Shell_NotifyIconW(NIM_DELETE, &g_nid);
        PostQuitMessage(0);
        return 0;
    }
    return DefWindowProcW(hwnd, msg, wParam, lParam);
}

static HICON load_embedded_tray_icon(void) {
    int sm_cx = GetSystemMetrics(49); // SM_CXSMICON
    if (sm_cx <= 0) sm_cx = 16;
    const unsigned char* data = pcr_tray_png_32;
    unsigned int len = pcr_tray_png_32_len;
    if (sm_cx <= 16) {
        data = pcr_tray_png_16;
        len = pcr_tray_png_16_len;
    } else if (sm_cx > 32) {
        data = pcr_tray_png_48;
        len = pcr_tray_png_48_len;
    }
    return CreateIconFromResourceEx((uint8_t*)data, (DWORD)len, 1, 0x00030000u, sm_cx, sm_cx, 0);
}

static DWORD __stdcall tray_thread(void* param) {
    (void)param;
    HINSTANCE hInst = GetModuleHandleW((const WCHAR*)0);
    static const WCHAR cls_name[] = L"BloodyRemoteTrayHost";

    HICON hAppIcon = CreateIconFromResourceEx((uint8_t*)pcr_app_png_32, (DWORD)pcr_app_png_32_len, 1, 0x00030000u, 32, 32, 0);
    HICON hTrayIcon = load_embedded_tray_icon();

    TRAY_WNDCLASSEXW wc;
    t_zero(&wc, sizeof(wc));
    wc.cbSize = sizeof(wc);
    wc.lpfnWndProc = tray_wndproc;
    wc.hInstance = hInst;
    wc.hIcon = hAppIcon;
    wc.hIconSm = hTrayIcon;
    wc.lpszClassName = cls_name;
    RegisterClassExW(&wc);

    HWND hwnd = CreateWindowExW(0, cls_name, L"Bloody Remote Server", 0, 0, 0, 0, 0, (HWND)0, (HMENU)0, hInst, (void*)0);
    if (!hwnd) return 0;
    g_tray_hwnd = hwnd;

    t_zero(&g_nid, sizeof(g_nid));
    g_nid.cbSize = sizeof(g_nid);
    g_nid.hWnd = hwnd;
    g_nid.uID = 1;
    g_nid.uFlags = NIF_MESSAGE | NIF_ICON | NIF_TIP;
    g_nid.uCallbackMessage = WM_TRAYICON;
    g_nid.hIcon = hTrayIcon ? hTrayIcon : hAppIcon;

    size_t p = 0;
    t_wappend(g_nid.szTip, &p, 128, "Bloody Remote | PIN: ");
    t_wappend(g_nid.szTip, &p, 128, g_tray_pin);
    Shell_NotifyIconW(NIM_ADD, &g_nid);
    write_log_cstr("Tray icon registered");
    br_start_updates();

    TRAY_MSG msg;
    while (GetMessageW(&msg, (HWND)0, 0, 0) > 0) {
        TranslateMessage(&msg);
        DispatchMessageW(&msg);
    }
    return 0;
}

int32_t pcr_tray_start(uint16_t port, const uint8_t* pin_utf8, size_t pin_len) {
    if (g_tray_started) return 1;
    g_tray_port = port;
    size_t n = pin_len < sizeof(g_tray_pin) - 1 ? pin_len : sizeof(g_tray_pin) - 1;
    for (size_t i = 0; i < n; i++) g_tray_pin[i] = (char)pin_utf8[i];
    g_tray_pin[n] = 0;
    ensure_log_path();
    g_tray_started = 1;
    CreateThread((void*)0, 0, tray_thread, (void*)0, 0, (DWORD*)0);
    return 1;
}

int32_t pcr_tray_set_stats(int32_t active_conns, int32_t total_paired) {
    int32_t changed = (active_conns != g_active_conns || total_paired != g_total_paired);
    g_active_conns = active_conns;
    g_total_paired = total_paired;
    if (changed && g_tray_hwnd) update_tray_tooltip();
    return 1;
}
