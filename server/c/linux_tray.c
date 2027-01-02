/*
 * Bloody Remote — Linux & Raspberry Pi Logging + Optional System Tray
 * - Writes timestamped logs to ~/.local/state/pc-remote/server.log (and stderr when attached)
 * - Dynamically loads GTK3 + Ayatana/AppIndicator tray via dlopen when DISPLAY/WAYLAND_DISPLAY is present
 * - Gracefully no-ops tray on headless Raspberry Pi / SSH / systemd sessions
 */
#define _GNU_SOURCE
#include <stdint.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#include <sys/stat.h>
#include <pthread.h>
#include <dlfcn.h>
#include "icon_data.h"

extern int32_t pcr_is_paused(void);
extern void pcr_set_paused_flag(int32_t paused);
extern int32_t pcr_clipboard_set(const uint8_t* utf8, size_t len);
extern int32_t pcr_shell_open(const uint8_t* utf8, size_t len);

static char g_log_path[512] = {0};
static char g_icon_path[512] = {0};
static char g_tray_pin[16] = "000000";
static volatile uint16_t g_tray_port = 9520;
static volatile int32_t g_active_conns = 0;
static volatile int32_t g_total_paired = 0;
static volatile int32_t g_tray_started = 0;

static void ensure_paths(void) {
    if (g_log_path[0]) return;
    const char* home = getenv("HOME");
    if (!home || !*home) home = "/tmp";
    char d1[400], d2[440], d3[480];
    snprintf(d1, sizeof(d1), "%s/.local", home);
    snprintf(d2, sizeof(d2), "%s/.local/state", home);
    snprintf(d3, sizeof(d3), "%s/.local/state/pc-remote", home);
    mkdir(d1, 0755);
    mkdir(d2, 0755);
    mkdir(d3, 0755);
    snprintf(g_log_path, sizeof(g_log_path), "%s/server.log", d3);
    snprintf(g_icon_path, sizeof(g_icon_path), "%s/tray_icon.png", d3);

    /* Materialize embedded angled blood-Wi-Fi PNG for AppIndicator */
    FILE* f = fopen(g_icon_path, "wb");
    if (f) {
        fwrite(pcr_tray_png_48, 1, pcr_tray_png_48_len, f);
        fclose(f);
    }
}

int32_t pcr_log_line(const uint8_t* utf8, size_t len) {
    ensure_paths();
    time_t now = time(NULL);
    struct tm tmv;
    localtime_r(&now, &tmv);
    char ts[32];
    strftime(ts, sizeof(ts), "%Y-%m-%d %H:%M:%S", &tmv);

    FILE* f = fopen(g_log_path, "a");
    if (f) {
        fprintf(f, "[%s] %.*s\n", ts, (int)len, (const char*)utf8);
        fclose(f);
    }
    if (isatty(STDOUT_FILENO)) {
        fprintf(stdout, "[%s] %.*s\n", ts, (int)len, (const char*)utf8);
        fflush(stdout);
    }
    return 1;
}

static void open_url_str(const char* url) {
    pcr_shell_open((const uint8_t*)url, strlen(url));
}

static void on_copy_pin(void* w, void* d) {
    (void)w; (void)d;
    pcr_clipboard_set((const uint8_t*)g_tray_pin, strlen(g_tray_pin));
}

static void on_toggle_pause(void* w, void* d) {
    (void)w; (void)d;
    int32_t next = pcr_is_paused() ? 0 : 1;
    pcr_set_paused_flag(next);
}

static void on_manager(void* w, void* d) {
    (void)w; (void)d;
    char url[128];
    snprintf(url, sizeof(url), "http://localhost:%u/", (unsigned)g_tray_port);
    open_url_str(url);
}

static void on_client(void* w, void* d) {
    (void)w; (void)d;
    char url[128];
    snprintf(url, sizeof(url), "http://localhost:%u/#pad", (unsigned)g_tray_port);
    open_url_str(url);
}

static void on_logs(void* w, void* d) {
    (void)w; (void)d;
    ensure_paths();
    open_url_str(g_log_path);
}

static void on_gofundme(void* w, void* d) {
    (void)w; (void)d;
    open_url_str("https://gofund.me/267a0abd9");
}

static void on_kofi(void* w, void* d) {
    (void)w; (void)d;
    open_url_str("https://ko-fi.com/juke");
}

static void on_exit_app(void* w, void* d) {
    (void)w; (void)d;
    _exit(0);
}

static void* linux_tray_thread(void* arg) {
    (void)arg;
    if (!getenv("DISPLAY") && !getenv("WAYLAND_DISPLAY")) return NULL;

    void* lgtk = dlopen("libgtk-3.so.0", RTLD_LAZY);
    void* lind = dlopen("libayatana-appindicator3.so.1", RTLD_LAZY);
    if (!lind) lind = dlopen("libappindicator3.so.1", RTLD_LAZY);
    void* lgobj = dlopen("libgobject-2.0.so.0", RTLD_LAZY);
    if (!lgtk || !lind || !lgobj) return NULL;

    int (*gtk_init_check)(int*, char***) = dlsym(lgtk, "gtk_init_check");
    void (*gtk_main)(void) = dlsym(lgtk, "gtk_main");
    void* (*gtk_menu_new)(void) = dlsym(lgtk, "gtk_menu_new");
    void* (*gtk_menu_item_new_with_label)(const char*) = dlsym(lgtk, "gtk_menu_item_new_with_label");
    void* (*gtk_separator_menu_item_new)(void) = dlsym(lgtk, "gtk_separator_menu_item_new");
    void (*gtk_menu_shell_append)(void*, void*) = dlsym(lgtk, "gtk_menu_shell_append");
    void (*gtk_widget_set_sensitive)(void*, int) = dlsym(lgtk, "gtk_widget_set_sensitive");
    void (*gtk_widget_show_all)(void*) = dlsym(lgtk, "gtk_widget_show_all");
    unsigned long (*g_signal_connect_data)(void*, const char*, void*, void*, void*, int) = dlsym(lgobj, "g_signal_connect_data");

    void* (*ind_new)(const char*, const char*, int) = dlsym(lind, "app_indicator_new");
    void (*ind_set_status)(void*, int) = dlsym(lind, "app_indicator_set_status");
    void (*ind_set_menu)(void*, void*) = dlsym(lind, "app_indicator_set_menu");
    if (!gtk_init_check || !gtk_main || !ind_new || !ind_set_status || !ind_set_menu || !g_signal_connect_data) return NULL;

    int argc = 0; char** argv = NULL;
    if (!gtk_init_check(&argc, &argv)) return NULL;

    void* ind = ind_new("bloody-remote", g_icon_path, 0 /*APP_INDICATOR_CATEGORY_APPLICATION_STATUS*/);
    if (!ind) return NULL;

    void* menu = gtk_menu_new();
    char header[96];
    extern const char* br_label(void);
    for (int i=0; i<100 && !br_label(); ++i) usleep(10000);
    snprintf(header, sizeof(header), "PIN: %s  TLS: %s", g_tray_pin, br_label() ? br_label() : "offline");
    void* mi_hdr = gtk_menu_item_new_with_label(header);
    gtk_widget_set_sensitive(mi_hdr, 0);
    gtk_menu_shell_append(menu, mi_hdr);
    gtk_menu_shell_append(menu, gtk_separator_menu_item_new());

    void* mi_pin = gtk_menu_item_new_with_label("Copy Pairing PIN");
    g_signal_connect_data(mi_pin, "activate", (void*)on_copy_pin, NULL, NULL, 0);
    gtk_menu_shell_append(menu, mi_pin);

    void* mi_pause = gtk_menu_item_new_with_label("Stop / Start Server");
    g_signal_connect_data(mi_pause, "activate", (void*)on_toggle_pause, NULL, NULL, 0);
    gtk_menu_shell_append(menu, mi_pause);

    void* mi_mgr = gtk_menu_item_new_with_label("Manager...");
    g_signal_connect_data(mi_mgr, "activate", (void*)on_manager, NULL, NULL, 0);
    gtk_menu_shell_append(menu, mi_mgr);

    void* mi_cli = gtk_menu_item_new_with_label("Client...");
    g_signal_connect_data(mi_cli, "activate", (void*)on_client, NULL, NULL, 0);
    gtk_menu_shell_append(menu, mi_cli);

    gtk_menu_shell_append(menu, gtk_separator_menu_item_new());

    void* mi_logs = gtk_menu_item_new_with_label("Logs...");
    g_signal_connect_data(mi_logs, "activate", (void*)on_logs, NULL, NULL, 0);
    gtk_menu_shell_append(menu, mi_logs);

    void* mi_gfm = gtk_menu_item_new_with_label("GoFundMe (Medical Bills)...");
    g_signal_connect_data(mi_gfm, "activate", (void*)on_gofundme, NULL, NULL, 0);
    gtk_menu_shell_append(menu, mi_gfm);

    void* mi_kofi = gtk_menu_item_new_with_label("Support on Ko-fi...");
    g_signal_connect_data(mi_kofi, "activate", (void*)on_kofi, NULL, NULL, 0);
    gtk_menu_shell_append(menu, mi_kofi);

    gtk_menu_shell_append(menu, gtk_separator_menu_item_new());

    void* mi_exit = gtk_menu_item_new_with_label("Exit");
    g_signal_connect_data(mi_exit, "activate", (void*)on_exit_app, NULL, NULL, 0);
    gtk_menu_shell_append(menu, mi_exit);

    gtk_widget_show_all(menu);
    ind_set_menu(ind, menu);
    ind_set_status(ind, 1 /*APP_INDICATOR_STATUS_ACTIVE*/);

    const char* msg = "Linux tray icon registered";
    pcr_log_line((const uint8_t*)msg, strlen(msg));
    gtk_main();
    return NULL;
}

int32_t pcr_tray_start(uint16_t port, const uint8_t* pin_utf8, size_t pin_len) {
    if (g_tray_started) return 1;
    g_tray_port = port;
    size_t n = pin_len < sizeof(g_tray_pin) - 1 ? pin_len : sizeof(g_tray_pin) - 1;
    memcpy(g_tray_pin, pin_utf8, n);
    g_tray_pin[n] = 0;
    ensure_paths();
    g_tray_started = 1;
    pthread_t th;
    pthread_create(&th, NULL, linux_tray_thread, NULL);
    pthread_detach(th);
    return 1;
}

int32_t pcr_tray_set_stats(int32_t active_conns, int32_t total_paired) {
    g_active_conns = active_conns;
    g_total_paired = total_paired;
    return 1;
}
