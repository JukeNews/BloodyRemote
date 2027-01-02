/*
 * Bloody Remote — macOS Menu Bar Tray (NSStatusBar) + File Logging
 * Logs to ~/Library/Logs/BloodyRemote/server.log
 */
#import <Cocoa/Cocoa.h>
#include <stdint.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#include <sys/stat.h>
#include "icon_data.h"

extern int32_t pcr_is_paused(void);
extern void pcr_set_paused_flag(int32_t paused);
extern int32_t pcr_clipboard_set(const uint8_t* utf8, size_t len);

static char g_log_path[512] = {0};
static char g_tray_pin[16] = "000000";
static volatile uint16_t g_tray_port = 9520;
static volatile int32_t g_active_conns = 0;
static volatile int32_t g_total_paired = 0;

static void ensure_log_path(void) {
    if (g_log_path[0]) return;
    const char* home = getenv("HOME");
    if (!home || !*home) home = "/tmp";
    char dir[440];
    snprintf(dir, sizeof(dir), "%s/Library/Logs/BloodyRemote", home);
    mkdir(dir, 0755);
    snprintf(g_log_path, sizeof(g_log_path), "%s/server.log", dir);
}

int32_t pcr_log_line(const uint8_t* utf8, size_t len) {
    ensure_log_path();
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
    return 1;
}

@interface PCRTrayDelegate : NSObject <NSMenuDelegate>
@property (strong) NSStatusItem* statusItem;
@property (strong) NSMenuItem* statusHeader;
@property (strong) NSMenuItem* pauseItem;
@end

@implementation PCRTrayDelegate
- (void)menuWillOpen:(NSMenu*)menu {
    (void)menu;
    extern const char* br_label(void);
    NSString* pin = [NSString stringWithFormat:@"%s  TLS: %s", g_tray_pin, br_label() ? br_label() : "offline"];
    if (pcr_is_paused()) {
        self.statusHeader.title = [NSString stringWithFormat:@"Paused · PIN: %@", pin];
        self.pauseItem.title = @"Start Server";
    } else {
        self.statusHeader.title = [NSString stringWithFormat:@"%d connection(s) · PIN: %@", g_active_conns, pin];
        self.pauseItem.title = @"Stop Server";
    }
}
- (void)copyPin:(id)sender { (void)sender; pcr_clipboard_set((const uint8_t*)g_tray_pin, strlen(g_tray_pin)); }
- (void)togglePause:(id)sender { (void)sender; pcr_set_paused_flag(pcr_is_paused() ? 0 : 1); }
- (void)openManager:(id)sender { (void)sender; [[NSWorkspace sharedWorkspace] openURL:[NSURL URLWithString:[NSString stringWithFormat:@"http://localhost:%u/", (unsigned)g_tray_port]]]; }
- (void)openClient:(id)sender { (void)sender; [[NSWorkspace sharedWorkspace] openURL:[NSURL URLWithString:[NSString stringWithFormat:@"http://localhost:%u/#pad", (unsigned)g_tray_port]]]; }
- (void)openLogs:(id)sender { (void)sender; ensure_log_path(); [[NSWorkspace sharedWorkspace] openURL:[NSURL fileURLWithPath:[NSString stringWithUTF8String:g_log_path]]]; }
- (void)openGoFundMe:(id)sender { (void)sender; [[NSWorkspace sharedWorkspace] openURL:[NSURL URLWithString:@"https://gofund.me/267a0abd9"]]; }
- (void)openKofi:(id)sender { (void)sender; [[NSWorkspace sharedWorkspace] openURL:[NSURL URLWithString:@"https://ko-fi.com/juke"]]; }
- (void)quitApp:(id)sender { (void)sender; _exit(0); }
@end

static PCRTrayDelegate* g_delegate = nil;

int32_t pcr_tray_start(uint16_t port, const uint8_t* pin_utf8, size_t pin_len) {
    g_tray_port = port;
    size_t n = pin_len < sizeof(g_tray_pin) - 1 ? pin_len : sizeof(g_tray_pin) - 1;
    memcpy(g_tray_pin, pin_utf8, n);
    g_tray_pin[n] = 0;
    ensure_log_path();

    dispatch_async(dispatch_get_main_queue(), ^{
        [NSApplication sharedApplication];
        [NSApp setActivationPolicy:NSApplicationActivationPolicyAccessory];
        g_delegate = [[PCRTrayDelegate alloc] init];
        g_delegate.statusItem = [[NSStatusBar systemStatusBar] statusItemWithLength:NSVariableStatusItemLength];

        NSData* png = [NSData dataWithBytes:pcr_tray_png_32 length:pcr_tray_png_32_len];
        NSImage* img = [[NSImage alloc] initWithData:png];
        [img setSize:NSMakeSize(18, 18)];
        g_delegate.statusItem.button.image = img;

        NSMenu* menu = [[NSMenu alloc] init];
        menu.delegate = g_delegate;
        g_delegate.statusHeader = [[NSMenuItem alloc] initWithTitle:@"Bloody Remote" action:nil keyEquivalent:@""];
        g_delegate.statusHeader.enabled = NO;
        [menu addItem:g_delegate.statusHeader];
        [menu addItem:[NSMenuItem separatorItem]];

        NSMenuItem* copy = [[NSMenuItem alloc] initWithTitle:@"Copy Pairing PIN" action:@selector(copyPin:) keyEquivalent:@""];
        copy.target = g_delegate; [menu addItem:copy];

        g_delegate.pauseItem = [[NSMenuItem alloc] initWithTitle:@"Stop Server" action:@selector(togglePause:) keyEquivalent:@""];
        g_delegate.pauseItem.target = g_delegate; [menu addItem:g_delegate.pauseItem];

        NSMenuItem* mgr = [[NSMenuItem alloc] initWithTitle:@"Manager..." action:@selector(openManager:) keyEquivalent:@""];
        mgr.target = g_delegate; [menu addItem:mgr];

        NSMenuItem* cli = [[NSMenuItem alloc] initWithTitle:@"Client..." action:@selector(openClient:) keyEquivalent:@""];
        cli.target = g_delegate; [menu addItem:cli];

        [menu addItem:[NSMenuItem separatorItem]];
        NSMenuItem* logs = [[NSMenuItem alloc] initWithTitle:@"Logs..." action:@selector(openLogs:) keyEquivalent:@""];
        logs.target = g_delegate; [menu addItem:logs];

        NSMenuItem* gfm = [[NSMenuItem alloc] initWithTitle:@"GoFundMe (Medical Bills)..." action:@selector(openGoFundMe:) keyEquivalent:@""];
        gfm.target = g_delegate; [menu addItem:gfm];

        NSMenuItem* kofi = [[NSMenuItem alloc] initWithTitle:@"Support on Ko-fi..." action:@selector(openKofi:) keyEquivalent:@""];
        kofi.target = g_delegate; [menu addItem:kofi];

        [menu addItem:[NSMenuItem separatorItem]];
        NSMenuItem* quit = [[NSMenuItem alloc] initWithTitle:@"Exit" action:@selector(quitApp:) keyEquivalent:@"q"];
        quit.target = g_delegate; [menu addItem:quit];

        g_delegate.statusItem.menu = menu;
    });
    return 1;
}

int32_t pcr_tray_set_stats(int32_t active_conns, int32_t total_paired) {
    g_active_conns = active_conns;
    g_total_paired = total_paired;
    return 1;
}
