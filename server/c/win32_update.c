/* Shared by both Windows hosts. No remote input is interpreted as a command. */
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <bcrypt.h>
#include <winhttp.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <wchar.h>
#include "update_version.h"

#define FEED L"https://raw.githubusercontent.com/JukeNews/BloodyRemote/main/updates-v2.txt"
#define RELEASE L"https://github.com/JukeNews/BloodyRemote/releases/download/v%ls/"
#define PREFS L"Software\\JukeNews\\BloodyRemote"
#define LIMIT (32u * 1024 * 1024)
#ifdef BR_RUST
#define EDITION L"rust"
#else
#define EDITION L"blood"
#endif

typedef struct {
    int build;
    WCHAR version[32];
    BYTE digest[32];
} Release;

static volatile LONG checking, staged;

static int unhex(const char *src, BYTE *dst, size_t n) {
    const char *alphabet = "0123456789abcdef";
    if (strlen(src) != n * 2) return 0;
    for (size_t i = 0; i < n; ++i) {
        const char *hi = strchr(alphabet, *src++), *lo = strchr(alphabet, *src++);
        if (!hi || !lo) return 0;
        dst[i] = (BYTE)((hi - alphabet) * 16 + (lo - alphabet));
    }
    return 1;
}

static int sha256(BYTE *data, DWORD len, BYTE hash[32]) {
    BCRYPT_ALG_HANDLE alg = NULL;
    if (BCryptOpenAlgorithmProvider(&alg, BCRYPT_SHA256_ALGORITHM, NULL, 0) < 0) return 0;
    NTSTATUS rc = BCryptHash(alg, NULL, 0, data, len, hash, 32);
    BCryptCloseAlgorithmProvider(alg, 0);
    return rc >= 0;
}

static int authentic(BYTE *data, DWORD len, BYTE sig[384]) {
    BYTE hash[32];
    BCRYPT_RSAKEY_BLOB header = { BCRYPT_RSAPUBLIC_MAGIC, 3072, 3, 384, 0, 0 };
    BYTE blob[sizeof(header) + 3 + 384] = {0};
    memcpy(blob, &header, sizeof(header));
    blob[sizeof(header)] = blob[sizeof(header) + 2] = 1;
    if (!unhex(BR_MODULUS, blob + sizeof(header) + 3, 384) || !sha256(data, len, hash)) return 0;
    BCRYPT_ALG_HANDLE alg = NULL;
    BCRYPT_KEY_HANDLE key = NULL;
    BCRYPT_PKCS1_PADDING_INFO pad = { BCRYPT_SHA256_ALGORITHM };
    if (BCryptOpenAlgorithmProvider(&alg, BCRYPT_RSA_ALGORITHM, NULL, 0) < 0) return 0;
    int valid = BCryptImportKeyPair(alg, NULL, BCRYPT_RSAPUBLIC_BLOB, &key, blob, sizeof(blob), 0) >= 0
             && BCryptVerifySignature(key, &pad, hash, sizeof(hash), sig, 384, BCRYPT_PAD_PKCS1) >= 0;
    if (key) BCryptDestroyKey(key);
    BCryptCloseAlgorithmProvider(alg, 0);
    return valid;
}

/* The signature covers the exact ASCII first line, without its newline. */
static int parse_feed(BYTE *data, DWORD len, Release *out) {
    BYTE sig[384], hashes[3][32];
    if (len < 770 || len > 2048 || data[len - 1] != '\n' || memchr(data, 0, len)) return 0;
    char *line = (char *)data, *end = memchr(data, '\n', len);
    if (!end || end - line != len - 770) return 0;
    data[len - 1] = 0;
    if (!unhex(end + 1, sig, 384) || !authentic(data, (DWORD)(end - line), sig)) return 0;
    *end = 0;
    char *part[6] = {line};
    for (int i = 1; i < 6; ++i) {
        char *space = strchr(part[i - 1], ' ');
        if (!space) return 0;
        *space = 0;
        part[i] = space + 1;
    }
    if (strcmp(part[0], "BloodyRemote/1") || !*part[1] || *part[1] == '0' ||
        strlen(part[1]) > 9 || strspn(part[1], "0123456789") != strlen(part[1])) return 0;
    out->build = atoi(part[1]);
    const char *p = part[2];
    for (int i = 0; i < 3; ++i) {
        size_t n = strspn(p, "0123456789");
        if (!n || n > 9) return 0;
        p += n;
        if (*p != (i < 2 ? '.' : 0)) return 0;
        ++p;
        if (!unhex(part[3+i], hashes[i], 32)) return 0;
    }
    if (!MultiByteToWideChar(CP_UTF8, 0, part[2], -1, out->version, 32)) return 0;
#ifdef BR_RUST
    memcpy(out->digest, hashes[1], 32);
#else
    memcpy(out->digest, hashes[0], 32);
#endif
    return 1;
}

static int trusted_url(const WCHAR *url) {
    if (!wcscmp(url, FEED)) return 1;
    static const WCHAR *hosts[] = { L"https://github.com/", L"https://release-assets.githubusercontent.com/",
                                    L"https://objects.githubusercontent.com/" };
    for (size_t i = 0; i < sizeof(hosts)/sizeof(*hosts); ++i)
        if (!wcsncmp(url, hosts[i], wcslen(hosts[i]))) return 1;
    return 0;
}

/* Follow only HTTPS redirects to GitHub release storage. Caller provides limit+1 bytes. */
static DWORD fetch(const WCHAR *url, BYTE *buffer, DWORD limit) {
    WCHAR location[8192], host[128], fresh_feed[256], fresh_release[512];
    DWORD result = 0;
    HINTERNET session = WinHttpOpen(L"BloodyRemote-Updater", WINHTTP_ACCESS_TYPE_AUTOMATIC_PROXY, NULL, NULL, 0);
    if (!session) return 0;
    WinHttpSetTimeouts(session, 8000, 8000, 10000, 15000);
    ULONGLONG start = GetTickCount64();
    for (int hop = 0; hop < 5 && trusted_url(url); ++hop) {
        if (!wcscmp(url, FEED)) {
            swprintf(fresh_feed, 256, L"%ls?cb=%llu", FEED, GetTickCount64());
            url = fresh_feed;
        } else if (!wcsncmp(url, L"https://github.com/JukeNews/BloodyRemote/releases/download/",
                            wcslen(L"https://github.com/JukeNews/BloodyRemote/releases/download/")) &&
                   wcslen(url) < _countof(fresh_release) - 32) {
            swprintf(fresh_release, 512, L"%ls?cb=%llu", url, GetTickCount64());
            url = fresh_release;
        }
        URL_COMPONENTS u = {0};
        u.dwStructSize = sizeof(u);
        u.lpszHostName = host;
        u.dwHostNameLength = 128;
        u.dwUrlPathLength = (DWORD)-1;
        if (!WinHttpCrackUrl(url, 0, 0, &u) || u.nPort != INTERNET_DEFAULT_HTTPS_PORT) break;
        HINTERNET conn = WinHttpConnect(session, host, u.nPort, 0);
        if (!conn) break;
        HINTERNET req = WinHttpOpenRequest(conn, L"GET", u.lpszUrlPath, NULL, NULL, NULL,
                                           WINHTTP_FLAG_SECURE | WINHTTP_FLAG_REFRESH);
        DWORD status = 0, size = sizeof(status), disable = WINHTTP_DISABLE_REDIRECTS | WINHTTP_DISABLE_COOKIES;
        int follow = 0;
        if (req && WinHttpSetOption(req, WINHTTP_OPTION_DISABLE_FEATURE, &disable, sizeof(disable)) &&
            WinHttpSendRequest(req, NULL, 0, NULL, 0, 0, 0) && WinHttpReceiveResponse(req, NULL) &&
            WinHttpQueryHeaders(req, WINHTTP_QUERY_STATUS_CODE | WINHTTP_QUERY_FLAG_NUMBER, NULL, &status, &size, NULL)) {
            if (status == 200) {
                DWORD used = 0, got;
                while (used <= limit && GetTickCount64() - start < 90000 &&
                       WinHttpReadData(req, buffer + used, limit + 1 - used, &got)) {
                    if (!got) { result = used; break; }
                    used += got;
                }
            } else if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                size = sizeof(location);
                follow = WinHttpQueryHeaders(req, WINHTTP_QUERY_LOCATION, NULL, location, &size, NULL);
                url = location;
            }
        }
        if (req) WinHttpCloseHandle(req);
        WinHttpCloseHandle(conn);
        if (!follow) break;
    }
    WinHttpCloseHandle(session);
    return result;
}

static int install_host(const WCHAR *exe, BYTE *bytes, DWORD len, const BYTE expected[32]) {
    WCHAR temp[MAX_PATH], backup[MAX_PATH];
    BYTE hash[32];
    if (wcslen(exe) > MAX_PATH - 32 || len < 1024 || bytes[0] != 'M' || bytes[1] != 'Z' ||
        !sha256(bytes, len, hash) || memcmp(hash, expected, sizeof(hash))) return 0;
    swprintf(temp, MAX_PATH, L"%ls.%lu.next", exe, GetCurrentProcessId());
    swprintf(backup, MAX_PATH, L"%ls.previous-%d", exe, BR_BUILD);
    HANDLE f = CreateFileW(temp, GENERIC_WRITE, 0, NULL, CREATE_NEW, FILE_ATTRIBUTE_NORMAL, NULL);
    if (f == INVALID_HANDLE_VALUE) return 0;
    DWORD written;
    int ok = WriteFile(f, bytes, len, &written, NULL) && written == len && FlushFileBuffers(f);
    CloseHandle(f);
    /* Never overwrite a prior backup. Windows permits renaming a running image. */
    if (ok && MoveFileW(exe, backup)) {
        if (MoveFileW(temp, exe)) return 1;
        MoveFileW(backup, exe);
    }
    DeleteFileW(temp);
    return 0;
}

static int download_host(const Release *r) {
    WCHAR path[MAX_PATH], url[256];
    DWORD n = GetModuleFileNameW(NULL, path, MAX_PATH);
    if (!n || n >= MAX_PATH) return 0;
    swprintf(url, 256, RELEASE L"bloody-remote-server-" EDITION L"-windows-x64.exe", r->version);
    BYTE *bytes = malloc(LIMIT + 1);
    if (!bytes) return 0;
    DWORD size = fetch(url, bytes, LIMIT);
    int ok = install_host(path, bytes, size, r->digest);
    free(bytes);
    return ok;
}

static DWORD pref(const WCHAR *key, DWORD fallback) {
    DWORD value, size = sizeof(value);
    return RegGetValueW(HKEY_CURRENT_USER, PREFS, key, RRF_RT_REG_DWORD, NULL, &value, &size) == ERROR_SUCCESS
        ? value : fallback;
}

static void save_pref(const WCHAR *key, DWORD value) {
    RegSetKeyValueW(HKEY_CURRENT_USER, PREFS, key, REG_DWORD, &value, sizeof(value));
}

int br_auto_enabled(void) { return pref(L"Automatic", 1) != 0; }
void br_set_auto(int enabled) { save_pref(L"Automatic", enabled != 0); }

static DWORD now_minutes(void) {
    FILETIME ft;
    GetSystemTimeAsFileTime(&ft);
    return (DWORD)((((ULONGLONG)ft.dwHighDateTime << 32) | ft.dwLowDateTime) / 600000000);
}

#define NOTICE(msg) MessageBoxW(NULL, msg, L"Bloody Remote", MB_OK | MB_ICONINFORMATION)
static DWORD WINAPI worker(void *arg) {
    BYTE buf[2049];
    Release r;
    WCHAR prompt[384];
    int manual = arg != NULL;
    DWORD n = fetch(FEED, buf, 2048);
    if (!parse_feed(buf, n, &r)) {
        if (manual) NOTICE(L"Could not verify the update list. Check your connection and try again.");
    } else if (manual || br_auto_enabled()) {
        save_pref(L"LastCheck-" EDITION, now_minutes());
        if (r.build <= BR_BUILD) {
            if (manual) NOTICE(L"Bloody Remote is up to date.");
        } else {
            swprintf(prompt, 384, L"Bloody Remote %ls (build %d) is available.\n\nDownload and update the "
                EDITION L" host now? Your session will continue until you exit and reopen the host.", r.version, r.build);
            if (MessageBoxW(NULL, prompt, L"Bloody Remote", MB_YESNO | MB_ICONQUESTION | MB_DEFBUTTON2) == IDYES) {
                if (download_host(&r)) {
                    InterlockedExchange(&staged, 1);
                    NOTICE(L"Update installed. Exit and reopen Bloody Remote when ready.");
                } else {
                    NOTICE(L"Could not verify or save the update. Download the Windows ZIP from GitHub instead.");
                }
            }
        }
    }
    InterlockedExchange(&checking, 0);
    return 0;
}

void br_check_updates(int manual) {
    if (!manual && (!br_auto_enabled() || now_minutes() - pref(L"LastCheck-" EDITION, 0) < 1440)) return;
    if (staged) {
        if (manual) NOTICE(L"Exit and reopen Bloody Remote to finish updating.");
        return;
    }
    if (InterlockedCompareExchange(&checking, 1, 0)) {
        if (manual) NOTICE(L"An update check is already running.");
        return;
    }
    HANDLE thread = CreateThread(NULL, 0, worker, manual ? (void *)&checking : NULL, 0, NULL);
    if (thread) CloseHandle(thread);
    else InterlockedExchange(&checking, 0);
}

static VOID CALLBACK daily(HWND hwnd, UINT msg, UINT_PTR timer, DWORD tick) {
    (void)hwnd; (void)msg; (void)timer; (void)tick;
    br_check_updates(0);
}

void br_start_updates(void) {
    SetTimer(NULL, 0, 3600000, daily);
    br_check_updates(0);
}
