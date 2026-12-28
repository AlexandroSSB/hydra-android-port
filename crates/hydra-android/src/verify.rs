//! Repack installer classification, missing-part detection, and streaming MD5 verification.

use std::collections::{BTreeMap, BTreeSet};
use std::fs::{self, File};
use std::io::{self, Read};
use std::path::{Path, PathBuf};

use serde_json::{Value, json};

pub struct InstallerClassification {
    pub label: String,
    pub kind: &'static str,
    pub default_mode: &'static str,
    pub has_md5: bool,
    pub missing_parts: Vec<String>,
}

pub fn classify_installer(
    folder: &Path,
    installer: Option<&Path>,
    title: &str,
) -> InstallerClassification {
    let lower_title = title.to_lowercase();
    let lower_folder = folder.to_string_lossy().to_lowercase();
    let mut is_fitgirl = lower_folder.contains("fitgirl") || lower_title.contains("fitgirl");
    let mut is_dodi = lower_folder.contains("dodi") || lower_title.contains("dodi");
    let mut is_gog = lower_folder.contains("gog")
        || lower_title.contains("gog")
        || installer
            .and_then(|p| p.file_name())
            .is_some_and(|n| {
                let l = n.to_string_lossy().to_lowercase();
                l.starts_with("setup_") && l.contains("gog")
            });
    let mut has_repack_marker = false;
    let mut has_md5 = false;

    if let Ok(entries) = fs::read_dir(folder) {
        for e in entries.flatten() {
            let name = e.file_name().to_string_lossy().to_lowercase();
            if name.starts_with("fg-") && name.ends_with(".bin") {
                is_fitgirl = true;
                has_repack_marker = true;
            }
            if name.ends_with(".doi") {
                is_dodi = true;
                has_repack_marker = true;
            }
            if name.starts_with("cls-") && name.ends_with(".dll")
                || name.contains("oo2reck")
                || name == "unarc.dll"
            {
                has_repack_marker = true;
            }
            if name.starts_with("goggame-") || (name.starts_with("setup_") && name.ends_with(".bin"))
            {
                is_gog = true;
            }
            if name.ends_with(".md5") {
                has_md5 = true;
            }
            if name == "md5" && e.file_type().is_ok_and(|t| t.is_dir()) {
                if !find_md5_files(&e.path()).is_empty() {
                    has_md5 = true;
                }
            }
        }
    }

    let missing_parts = find_missing_parts(folder);

    if let Some(exe) = installer {
        let ext = exe
            .extension()
            .and_then(|s| s.to_str())
            .unwrap_or_default()
            .to_ascii_lowercase();
        if ext == "msi" {
            return InstallerClassification {
                label: "MSI Installer".into(),
                kind: "msi",
                default_mode: "silent",
                has_md5,
                missing_parts,
            };
        }
    }

    if is_fitgirl {
        return InstallerClassification {
            label: "FitGirl Repack".into(),
            kind: "repack_inno",
            default_mode: "guided",
            has_md5,
            missing_parts,
        };
    }
    if is_dodi {
        return InstallerClassification {
            label: "DODI Repack".into(),
            kind: "repack_inno",
            default_mode: "guided",
            has_md5,
            missing_parts,
        };
    }

    let (has_inno, has_nsis) = installer.map(sniff_exe_signature).unwrap_or((false, false));

    if has_repack_marker && has_inno {
        return InstallerClassification {
            label: "Repack Installer".into(),
            kind: "repack_inno",
            default_mode: "guided",
            has_md5,
            missing_parts,
        };
    }
    if is_gog && (has_inno || installer.is_some()) {
        return InstallerClassification {
            label: "GOG Installer".into(),
            kind: "gog_inno",
            default_mode: "silent",
            has_md5,
            missing_parts,
        };
    }
    if has_inno {
        return InstallerClassification {
            label: "Inno Setup".into(),
            kind: "clean_inno",
            default_mode: "silent",
            has_md5,
            missing_parts,
        };
    }
    if has_nsis {
        return InstallerClassification {
            label: "NSIS Installer".into(),
            kind: "nsis",
            default_mode: "silent",
            has_md5,
            missing_parts,
        };
    }

    InstallerClassification {
        label: "Windows Installer".into(),
        kind: "unknown",
        default_mode: "guided",
        has_md5,
        missing_parts,
    }
}

fn sniff_exe_signature(exe: &Path) -> (bool, bool) {
    let Ok(mut f) = File::open(exe) else {
        return (false, false);
    };
    let mut buf = vec![0u8; 512 * 1024];
    let n = f.read(&mut buf).unwrap_or(0);
    let slice = &buf[..n];
    let inno = slice.windows(10).any(|w| w == b"Inno Setup");
    let nsis = slice.windows(8).any(|w| w == b"Nullsoft");
    (inno, nsis)
}

pub fn find_missing_parts(folder: &Path) -> Vec<String> {
    let Ok(entries) = fs::read_dir(folder) else {
        return Vec::new();
    };
    // Group numbered parts like fg-01.bin, data1.doi, setup-1.bin by (prefix, ext, width).
    let mut groups: BTreeMap<(String, String, usize), BTreeSet<u32>> = BTreeMap::new();
    for entry in entries.flatten() {
        let name = entry.file_name().to_string_lossy().to_string();
        let lower = name.to_ascii_lowercase();
        let Some((stem, ext)) = lower.rsplit_once('.') else {
            continue;
        };
        if ext != "bin" && ext != "doi" {
            continue;
        }
        let digit_count = stem.chars().rev().take_while(|c| c.is_ascii_digit()).count();
        if digit_count == 0 || digit_count == stem.len() {
            continue;
        }
        let split_at = stem.len() - digit_count;
        let prefix = stem[..split_at].to_string();
        let Ok(num) = stem[split_at..].parse::<u32>() else {
            continue;
        };
        if num == 0 {
            continue;
        }
        groups
            .entry((prefix, ext.to_string(), digit_count))
            .or_default()
            .insert(num);
    }

    let mut missing = Vec::new();
    for ((prefix, ext, width), nums) in groups {
        let Some(&max_n) = nums.last() else {
            continue;
        };
        for expected in 1..=max_n {
            if !nums.contains(&expected) {
                missing.push(format!("{prefix}{expected:0width$}.{ext}"));
            }
        }
    }
    missing
}

fn find_md5_files(dir: &Path) -> Vec<PathBuf> {
    let Ok(entries) = fs::read_dir(dir) else {
        return Vec::new();
    };
    let mut out = Vec::new();
    for e in entries.flatten() {
        let p = e.path();
        if p.is_file()
            && p.extension()
                .and_then(|s| s.to_str())
                .is_some_and(|ext| ext.eq_ignore_ascii_case("md5"))
        {
            out.push(p);
        }
    }
    out.sort();
    out
}

pub fn verify_repack_folder(folder: &Path, verify_md5: bool) -> Value {
    let missing_parts = find_missing_parts(folder);
    let mut md5_files = find_md5_files(folder);
    let md5_dir = folder.join("MD5");
    if md5_dir.is_dir() {
        md5_files.extend(find_md5_files(&md5_dir));
    }

    if !verify_md5 || md5_files.is_empty() {
        return json!({
            "ok": true,
            "md5Available": !md5_files.is_empty(),
            "missingParts": missing_parts,
            "totalFiles": 0,
            "checkedFiles": 0,
            "mismatchedFiles": [],
            "skippedOptional": [],
            "passed": missing_parts.is_empty(),
        });
    }

    let mut total_files = 0usize;
    let mut checked_files = 0usize;
    let mut mismatched = Vec::<String>::new();
    let mut skipped_optional = Vec::<String>::new();

    for md5_path in &md5_files {
        let base_dir = md5_path.parent().unwrap_or(folder);
        let Ok(content) = fs::read_to_string(md5_path) else {
            continue;
        };
        for raw_line in content.lines() {
            let line = raw_line.trim();
            if line.is_empty() || line.starts_with(';') || line.starts_with('#') {
                continue;
            }
            if line.len() < 34 {
                continue;
            }
            let expected_hex = line[..32].to_ascii_lowercase();
            if !expected_hex.bytes().all(|b| b.is_ascii_hexdigit()) {
                continue;
            }
            let rel_raw = line[32..]
                .trim_start()
                .trim_start_matches('*')
                .replace('\\', "/");
            if rel_raw.is_empty() {
                continue;
            }
            total_files += 1;
            let candidate_a = base_dir.join(&rel_raw);
            let candidate_b = folder.join(&rel_raw);
            let target = if candidate_a.is_file() {
                Some(candidate_a)
            } else if candidate_b.is_file() {
                Some(candidate_b)
            } else {
                None
            };
            let Some(file_path) = target else {
                let lower = rel_raw.to_ascii_lowercase();
                if lower.contains("optional") || lower.contains("selective") {
                    skipped_optional.push(rel_raw);
                } else {
                    mismatched.push(format!("{rel_raw} (missing)"));
                }
                continue;
            };
            match md5_file_hex(&file_path) {
                Ok(actual) => {
                    checked_files += 1;
                    if actual != expected_hex {
                        mismatched.push(rel_raw);
                    }
                }
                Err(_) => {
                    mismatched.push(format!("{rel_raw} (read error)"));
                }
            }
        }
    }

    let passed = missing_parts.is_empty() && mismatched.is_empty();
    json!({
        "ok": true,
        "md5Available": true,
        "missingParts": missing_parts,
        "totalFiles": total_files,
        "checkedFiles": checked_files,
        "mismatchedFiles": mismatched,
        "skippedOptional": skipped_optional,
        "passed": passed,
    })
}

fn md5_file_hex(path: &Path) -> io::Result<String> {
    let mut f = File::open(path)?;
    let mut hasher = Md5::new();
    let mut buf = vec![0u8; 256 * 1024];
    loop {
        let n = f.read(&mut buf)?;
        if n == 0 {
            break;
        }
        hasher.update(&buf[..n]);
    }
    Ok(hasher.finalize_hex())
}

// Pure-Rust RFC 1321 MD5 so integrity checks add no external crate dependency.
struct Md5 {
    state: [u32; 4],
    count: u64,
    buffer: [u8; 64],
}

impl Md5 {
    const S: [u32; 64] = [
        7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 5, 9, 14, 20, 5, 9, 14, 20,
        5, 9, 14, 20, 5, 9, 14, 20, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
        6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
    ];
    const K: [u32; 64] = [
        0xd76aa478, 0xe8c7b756, 0x242070db, 0xc1bdceee, 0xf57c0faf, 0x4787c62a, 0xa8304613,
        0xfd469501, 0x698098d8, 0x8b44f7af, 0xffff5bb1, 0x895cd7be, 0x6b901122, 0xfd987193,
        0xa679438e, 0x49b40821, 0xf61e2562, 0xc040b340, 0x265e5a51, 0xe9b6c7aa, 0xd62f105d,
        0x02441453, 0xd8a1e681, 0xe7d3fbc8, 0x21e1cde6, 0xc33707d6, 0xf4d50d87, 0x455a14ed,
        0xa9e3e905, 0xfcefa3f8, 0x676f02d9, 0x8d2a4c8a, 0xfffa3942, 0x8771f681, 0x6d9d6122,
        0xfde5380c, 0xa4beea44, 0x4bdecfa9, 0xf6bb4b60, 0xbebfbc70, 0x289b7ec6, 0xeaa127fa,
        0xd4ef3085, 0x04881d05, 0xd9d4d039, 0xe6db99e5, 0x1fa27cf8, 0xc4ac5665, 0xf4292244,
        0x432aff97, 0xab9423a7, 0xfc93a039, 0x655b59c3, 0x8f0ccc92, 0xffeff47d, 0x85845dd1,
        0x6fa87e4f, 0xfe2ce6e0, 0xa3014314, 0x4e0811a1, 0xf7537e82, 0xbd3af235, 0x2ad7d2bb,
        0xeb86d391,
    ];

    fn new() -> Self {
        Self {
            state: [0x67452301, 0xefcdab89, 0x98badcfe, 0x10325476],
            count: 0,
            buffer: [0u8; 64],
        }
    }

    fn update(&mut self, data: &[u8]) {
        let mut idx = (self.count & 63) as usize;
        self.count = self.count.wrapping_add(data.len() as u64);
        let mut offset = 0;
        if idx > 0 {
            let take = (64 - idx).min(data.len());
            self.buffer[idx..idx + take].copy_from_slice(&data[..take]);
            offset += take;
            idx += take;
            if idx == 64 {
                let block = self.buffer;
                self.compress(&block);
            }
        }
        while offset + 64 <= data.len() {
            let block: [u8; 64] = data[offset..offset + 64].try_into().unwrap();
            self.compress(&block);
            offset += 64;
        }
        if offset < data.len() {
            let rem = data.len() - offset;
            self.buffer[..rem].copy_from_slice(&data[offset..]);
        }
    }

    fn finalize_hex(mut self) -> String {
        let bit_len = self.count.wrapping_mul(8);
        let idx = (self.count & 63) as usize;
        let pad_len = if idx < 56 { 56 - idx } else { 120 - idx };
        let mut pad = vec![0u8; pad_len + 8];
        pad[0] = 0x80;
        pad[pad_len..].copy_from_slice(&bit_len.to_le_bytes());
        self.update(&pad);
        let mut out = String::with_capacity(32);
        for word in self.state {
            for b in word.to_le_bytes() {
                out.push_str(&format!("{b:02x}"));
            }
        }
        out
    }

    fn compress(&mut self, block: &[u8; 64]) {
        let mut m = [0u32; 16];
        for (i, slot) in m.iter_mut().enumerate() {
            let o = i * 4;
            *slot = u32::from_le_bytes([block[o], block[o + 1], block[o + 2], block[o + 3]]);
        }
        let [mut a, mut b, mut c, mut d] = self.state;
        for i in 0..64 {
            let (f, g) = match i {
                0..=15 => ((b & c) | ((!b) & d), i),
                16..=31 => ((d & b) | ((!d) & c), (5 * i + 1) % 16),
                32..=47 => (b ^ c ^ d, (3 * i + 5) % 16),
                _ => (c ^ (b | (!d)), (7 * i) % 16),
            };
            let temp = d;
            d = c;
            c = b;
            let sum = a.wrapping_add(f).wrapping_add(Self::K[i]).wrapping_add(m[g]);
            b = b.wrapping_add(sum.rotate_left(Self::S[i]));
            a = temp;
        }
        self.state[0] = self.state[0].wrapping_add(a);
        self.state[1] = self.state[1].wrapping_add(b);
        self.state[2] = self.state[2].wrapping_add(c);
        self.state[3] = self.state[3].wrapping_add(d);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn md5_matches_rfc1321_vectors() {
        let check = |input: &[u8], expected: &str| {
            let mut h = Md5::new();
            h.update(input);
            assert_eq!(h.finalize_hex(), expected);
        };
        check(b"", "d41d8cd98f00b204e9800998ecf8427e");
        check(b"abc", "900150983cd24fb0d6963f7d28e17f72");
        check(
            b"The quick brown fox jumps over the lazy dog",
            "9e107d9d372bb6826bd81d3542a419d6",
        );
    }
}
