use serde::{Deserialize, Serialize};
use std::fs;
use std::path::Path;

use crate::ffi;

#[derive(Serialize)]
pub struct FileEntry {
    pub name: String,
    pub path: String,
    pub is_dir: bool,
}

#[derive(Serialize)]
pub struct FilesResp {
    pub ok: bool,
    pub path: String,
    pub parent: String,
    pub entries: Vec<FileEntry>,
}

#[derive(Deserialize)]
pub struct OpenFileReq {
    pub path: String,
}

pub fn list_drives() -> Vec<FileEntry> {
    let plat = ffi::get_platform_id();
    let mut out = Vec::new();
    if plat == "windows" {
        let mask = ffi::logical_drives();
        for i in 0..26u32 {
            if (mask & (1u32 << i)) != 0 {
                let ch = (b'A' + i as u8) as char;
                let drive = format!("{ch}:\\");
                out.push(FileEntry {
                    name: drive.clone(),
                    path: drive,
                    is_dir: true,
                });
            }
        }
        return out;
    }

    let home = ffi::get_home_dir();
    if !home.is_empty() && home != "/" {
        out.push(FileEntry {
            name: format!("Home ({home})"),
            path: home,
            is_dir: true,
        });
    }
    out.push(FileEntry {
        name: "/ (Root)".to_string(),
        path: "/".to_string(),
        is_dir: true,
    });
    if plat == "macos" {
        out.push(FileEntry {
            name: "/Volumes".to_string(),
            path: "/Volumes".to_string(),
            is_dir: true,
        });
    } else {
        out.push(FileEntry {
            name: "/mnt".to_string(),
            path: "/mnt".to_string(),
            is_dir: true,
        });
        out.push(FileEntry {
            name: "/media".to_string(),
            path: "/media".to_string(),
            is_dir: true,
        });
    }
    out
}

pub fn list_directory(dir_path: &str) -> FilesResp {
    if dir_path.is_empty() {
        return FilesResp {
            ok: true,
            path: String::new(),
            parent: String::new(),
            entries: list_drives(),
        };
    }
    let Ok(rd) = fs::read_dir(dir_path) else {
        return FilesResp {
            ok: false,
            path: dir_path.to_string(),
            parent: String::new(),
            entries: Vec::new(),
        };
    };

    let mut entries = Vec::new();
    for item in rd.flatten() {
        let name = item.file_name().to_string_lossy().into_owned();
        let full = item.path().to_string_lossy().into_owned();
        let is_dir = item.file_type().map(|t| t.is_dir()).unwrap_or(false);
        entries.push(FileEntry { name, path: full, is_dir });
    }
    entries.sort_by(|a, b| b.is_dir.cmp(&a.is_dir).then_with(|| a.name.to_lowercase().cmp(&b.name.to_lowercase())));

    let parent = Path::new(dir_path)
        .parent()
        .map(|p| p.to_string_lossy().into_owned())
        .unwrap_or_default();

    FilesResp {
        ok: true,
        path: dir_path.to_string(),
        parent,
        entries,
    }
}
