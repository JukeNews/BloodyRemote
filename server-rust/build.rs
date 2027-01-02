use std::env;

fn main() {
    let target_os = env::var("CARGO_CFG_TARGET_OS").unwrap_or_default();
    let target_env = env::var("CARGO_CFG_TARGET_ENV").unwrap_or_default();
    let profile = env::var("PROFILE").unwrap_or_default();

    println!("cargo:rerun-if-changed=../server/c");

    let mut build = cc::Build::new();
    build.include("../server/c");

    if target_os == "windows" {
        if target_env == "msvc" {
            build.flag("/std:c11");
        } else {
            build.flag("-std=c11");
        }
        build
            .file("../server/c/win32_input.c")
            .file("../server/c/win32_tray.c")
            .define("BR_RUST", "1")
            .file("../server/c/win32_update.c")
            .compile("pcr_platform");

        for lib in [
            "user32", "powrprof", "gdi32", "shell32", "kernel32", "ws2_32", "winhttp", "bcrypt",
            "advapi32",
        ] {
            println!("cargo:rustc-link-lib={lib}");
        }
        if profile == "release" && target_env == "msvc" {
            println!("cargo:rustc-link-arg=/SUBSYSTEM:WINDOWS");
            println!("cargo:rustc-link-arg=/ENTRY:mainCRTStartup");
        }
    } else if target_os == "macos" {
        build
            .flag("-fobjc-arc")
            .file("../server/c/macos_input.m")
            .file("../server/c/macos_tray.m")
            .compile("pcr_platform");

        for fw in [
            "CoreGraphics",
            "ApplicationServices",
            "AppKit",
            "Foundation",
        ] {
            println!("cargo:rustc-link-lib=framework={fw}");
        }
        println!("cargo:rustc-link-arg=-pthread");
    } else {
        build
            .flag("-std=c11")
            .file("../server/c/linux_input.c")
            .file("../server/c/linux_tray.c")
            .compile("pcr_platform");

        println!("cargo:rustc-link-lib=dl");
        println!("cargo:rustc-link-lib=pthread");
    }
}
