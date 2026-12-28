//! Pure-Rust archive extraction for Android (ZIP via `zip`, 7z via `sevenz-rust2`).
//! Rejects RAR archives with a clear error when no Android 7-Zip binary is bundled.

use std::fs::{self, File};
use std::io;
use std::path::{Component, Path, PathBuf};

pub fn extract(file: &Path, output: &Path, on_progress: &dyn Fn(f64)) -> Result<bool, String> {
    let lower = file
        .file_name()
        .map(|n| n.to_string_lossy().to_ascii_lowercase())
        .unwrap_or_default();

    fs::create_dir_all(output).map_err(|e| format!("create output dir: {e}"))?;

    if lower.ends_with(".zip") {
        extract_zip(file, output, on_progress)
    } else if lower.ends_with(".7z") {
        extract_7z(file, output, on_progress)
    } else if lower.ends_with(".rar") || lower.contains(".part") {
        Err("RAR extraction is not supported on Android yet — extract with ZArchiver".into())
    } else {
        Err(format!("unsupported archive format: {lower}"))
    }
}

fn sanitize_rel_path(name: &str) -> Option<PathBuf> {
    let mut out = PathBuf::new();
    for c in Path::new(name).components() {
        match c {
            Component::Normal(p) => out.push(p),
            Component::CurDir => {}
            Component::ParentDir | Component::RootDir | Component::Prefix(_) => return None,
        }
    }
    if out.as_os_str().is_empty() {
        None
    } else {
        Some(out)
    }
}

fn refuse_symlink(dest: &Path) -> Result<(), String> {
    if let Ok(meta) = fs::symlink_metadata(dest) {
        if meta.file_type().is_symlink() {
            return Err(format!("refusing to overwrite symlink: {}", dest.display()));
        }
    }
    Ok(())
}

fn extract_zip(file: &Path, output: &Path, on_progress: &dyn Fn(f64)) -> Result<bool, String> {
    let reader = File::open(file).map_err(|e| format!("open zip: {e}"))?;
    let mut archive = zip::ZipArchive::new(reader).map_err(|e| format!("read zip: {e}"))?;
    let mut total_bytes: u64 = 0;
    for i in 0..archive.len() {
        if let Ok(e) = archive.by_index_raw(i) {
            if !e.is_dir() && !e.is_symlink() {
                total_bytes = total_bytes.saturating_add(e.size());
            }
        }
    }
    let mut done_bytes: u64 = 0;
    let total_entries = archive.len().max(1);
    for i in 0..archive.len() {
        let mut entry = archive
            .by_index(i)
            .map_err(|e| format!("zip entry {i}: {e}"))?;
        let entry_name = entry
            .name()
            .map(|s| s.into_owned())
            .unwrap_or_else(|e| format!("<invalid:{e}>"));
        if entry.is_symlink() {
            log::warn!("skipping zip symlink entry: {entry_name}");
            continue;
        }
        let Some(rel) = entry.enclosed_name().map(PathBuf::from) else {
            return Err(format!("zip path traversal blocked: {entry_name}"));
        };
        let dest = output.join(rel);
        if entry.is_dir() {
            fs::create_dir_all(&dest).map_err(|e| format!("mkdir: {e}"))?;
        } else {
            if let Some(parent) = dest.parent() {
                fs::create_dir_all(parent).map_err(|e| format!("mkdir parent: {e}"))?;
            }
            refuse_symlink(&dest)?;
            let mut out_file = File::create(&dest).map_err(|e| format!("create file: {e}"))?;
            let copied =
                io::copy(&mut entry, &mut out_file).map_err(|e| format!("extract entry: {e}"))?;
            done_bytes = done_bytes.saturating_add(copied);
        }
        let p = if total_bytes > 0 {
            done_bytes as f64 / total_bytes as f64
        } else {
            (i + 1) as f64 / total_entries as f64
        };
        on_progress(p.clamp(0.0, 1.0));
    }
    on_progress(1.0);
    Ok(true)
}

fn extract_7z(file: &Path, output: &Path, on_progress: &dyn Fn(f64)) -> Result<bool, String> {
    let mut reader = sevenz_rust2::ArchiveReader::open(file, sevenz_rust2::Password::empty())
        .map_err(|e| format!("7z open: {e}"))?;
    let total_bytes: u64 = reader
        .archive()
        .files
        .iter()
        .filter(|e| !e.is_directory())
        .fold(0u64, |acc, e| acc.saturating_add(e.size()));
    let mut done_bytes: u64 = 0;
    on_progress(0.01);
    reader
        .for_each_entries(|entry, data| {
            let Some(rel) = sanitize_rel_path(entry.name()) else {
                log::warn!("skipping unsafe 7z entry: {}", entry.name());
                return Ok(true);
            };
            let dest = output.join(rel);
            if entry.is_directory() {
                fs::create_dir_all(&dest)?;
            } else {
                if let Some(parent) = dest.parent() {
                    fs::create_dir_all(parent)?;
                }
                if fs::symlink_metadata(&dest).is_ok_and(|m| m.file_type().is_symlink()) {
                    return Ok(true);
                }
                let mut out_file = File::create(&dest)?;
                let copied = io::copy(data, &mut out_file)?;
                done_bytes = done_bytes.saturating_add(copied);
                if total_bytes > 0 {
                    on_progress((done_bytes as f64 / total_bytes as f64).clamp(0.0, 0.99));
                }
            }
            Ok(true)
        })
        .map_err(|e| format!("7z extract: {e}"))?;
    on_progress(1.0);
    Ok(true)
}
