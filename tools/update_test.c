/* Compile as a disposable console program. Never starts a remote host. */
#include "../server/c/win32_update.c"
#include <assert.h>

int main(int argc, char **argv) {
    BYTE original[2049], copy[2049], digest[32];
    BYTE *bytes = malloc(LIMIT + 1);
    Release r;
    int live = argc > 1 && !strcmp(argv[1], "--live");
    assert(bytes && !trusted_url(L"http://github.com/") && !trusted_url(L"https://github.com.invalid/"));
    DWORD len;
    if (live) len = fetch(FEED, original, 2048);
    else {
        FILE *f = fopen("updates-v2.txt", "rb");
        assert(f);
        len = (DWORD)fread(original, 1, sizeof(original), f);
        fclose(f);
    }
    assert(len > 770 && len <= 2048);
    memcpy(copy, original, len);
    copy[15] ^= 1;
    assert(!parse_feed(copy, len, &r));
    memcpy(copy, original, len);
    copy[len - 5] = copy[len - 5] == '0' ? '1' : '0';
    assert(!parse_feed(copy, len, &r));
    assert(!parse_feed(original, len-1, &r));
    assert(parse_feed(original, len, &r) && r.build == BR_BUILD);
    WCHAR name[256];
    DWORD size;
    if (live) {
        swprintf(name, 256, RELEASE L"bloody-remote-server-" EDITION L"-windows-x64.exe", r.version);
        size = fetch(name, bytes, LIMIT);
    } else {
        FILE *f = _wfopen(L"bloody-remote-server-" EDITION L"-windows-x64.exe", L"rb");
        assert(f);
        size = (DWORD)fread(bytes, 1, LIMIT+1, f);
        fclose(f);
    }
    assert(size > 1024 && size <= LIMIT && sha256(bytes, size, digest) && !memcmp(digest, r.digest, 32));
    /* Only replace this temporary test image, never the release asset. */
    WCHAR self[MAX_PATH];
    assert(GetModuleFileNameW(NULL, self, MAX_PATH) && wcsstr(self, L"-swap-test.exe"));
    bytes[123] ^= 1;
    assert(!install_host(self, bytes, size, r.digest));
    bytes[123] ^= 1;
    assert(install_host(self, bytes, size, r.digest));
    assert(!install_host(self, bytes, size, r.digest));
    FILE *verified = _wfopen(self, L"rb");
    assert(verified && fread(bytes, 1, LIMIT+1, verified) == size);
    fclose(verified);
    assert(sha256(bytes, size, digest) && !memcmp(digest, r.digest, 32));
    free(bytes);
    wprintf(L"%ls build %d OK. Signature, tamper rejection, running image swap and backup verified.\n", EDITION, r.build);
    return 0;
}
