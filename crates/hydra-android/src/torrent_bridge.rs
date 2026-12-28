//! Pure-Rust BitTorrent engine implementing `hydra_downloads::manager::TorrentBridge`
//! via `librqbit` for Android (`aarch64-linux-android`).

use std::collections::{HashMap, HashSet};
use std::num::NonZeroU32;
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use std::time::Duration;

use hydra_downloads::manager::TorrentBridge;
use librqbit::api::TorrentIdOrHash;
use librqbit::limits::LimitsConfig;
use librqbit::{
    AddTorrent, AddTorrentOptions, AddTorrentResponse, ManagedTorrent, Session, SessionOptions,
    SessionPersistenceConfig,
};
use serde_json::{Value, json};

const STATE_CHECKING_FILES: i64 = 1;
const STATE_DOWNLOADING_METADATA: i64 = 2;
const STATE_DOWNLOADING: i64 = 3;
const STATE_FINISHED: i64 = 4;
const STATE_SEEDING: i64 = 5;
const DEFAULT_METADATA_TIMEOUT: Duration = Duration::from_secs(60);

struct ManagedEntry {
    handle: Arc<ManagedTorrent>,
    url: String,
    save_path: PathBuf,
    folder_name: String,
    only_files: Option<Vec<usize>>,
    seeding: bool,
    paused: bool,
}

struct BridgeState {
    session: Option<Arc<Session>>,
    torrents: HashMap<String, ManagedEntry>,
    active_id: Option<String>,
    max_download_speed: Option<u64>,
    max_upload_speed: Option<u64>,
    session_dir: PathBuf,
}

pub struct AndroidTorrentBridge {
    runtime: tokio::runtime::Handle,
    state: Arc<Mutex<BridgeState>>,
    session_init: Mutex<()>,
}

fn to_bps(limit: Option<u64>) -> Option<NonZeroU32> {
    limit
        .filter(|&v| v > 0)
        .and_then(|v| NonZeroU32::new(v.min(u32::MAX as u64) as u32))
}

fn sanitize_folder_name(raw: &str, fallback: &str) -> String {
    let cleaned: String = raw
        .chars()
        .map(|ch| match ch {
            '/' | '\\' | ':' | '*' | '?' | '"' | '<' | '>' | '|' | '\0' => '_',
            _ => ch,
        })
        .collect();
    let trimmed = cleaned.trim().trim_matches('.');
    if trimmed.is_empty() {
        fallback.replace(':', "_")
    } else {
        trimmed.to_string()
    }
}

impl AndroidTorrentBridge {
    pub fn new(runtime: tokio::runtime::Handle, session_dir: PathBuf) -> Self {
        let _ = std::fs::create_dir_all(&session_dir);
        AndroidTorrentBridge {
            runtime,
            state: Arc::new(Mutex::new(BridgeState {
                session: None,
                torrents: HashMap::new(),
                active_id: None,
                max_download_speed: None,
                max_upload_speed: None,
                session_dir,
            })),
            session_init: Mutex::new(()),
        }
    }

    pub fn set_upload_limit(&self, limit: Option<u64>) {
        let session = if let Ok(mut guard) = self.state.lock() {
            guard.max_upload_speed = limit;
            guard.session.clone()
        } else {
            None
        };
        if let Some(session) = session {
            session.ratelimits.set_upload_bps(to_bps(limit));
        }
    }

    fn ensure_session(&self) -> Result<Arc<Session>, String> {
        {
            let guard = self.state.lock().map_err(|_| "torrent_poisoned".to_string())?;
            if let Some(session) = guard.session.clone() {
                return Ok(session);
            }
        }
        let _init_guard = self
            .session_init
            .lock()
            .map_err(|_| "torrent_poisoned".to_string())?;
        let (existing, session_dir, limit, upload_limit) = {
            let guard = self.state.lock().map_err(|_| "torrent_poisoned".to_string())?;
            (
                guard.session.clone(),
                guard.session_dir.clone(),
                guard.max_download_speed,
                guard.max_upload_speed,
            )
        };
        if let Some(session) = existing {
            return Ok(session);
        }
        let state_dir = session_dir.join("rqbit-state");
        let _ = std::fs::create_dir_all(&state_dir);
        let opts = SessionOptions {
            fastresume: true,
            persistence: Some(SessionPersistenceConfig::Json {
                folder: Some(state_dir),
            }),
            disable_dht: false,
            disable_dht_persistence: false,
            dht_config: None,
            listen_port_range: Some(6881..6899),
            ratelimits: LimitsConfig {
                download_bps: to_bps(limit),
                upload_bps: to_bps(upload_limit),
            },
            ..Default::default()
        };
        let session = self
            .runtime
            .block_on(Session::new_with_opts(session_dir, opts))
            .map_err(|e| format!("torrent_init_failed: {e}"))?;
        let mut guard = self.state.lock().map_err(|_| "torrent_poisoned".to_string())?;
        guard.session = Some(session.clone());
        Ok(session)
    }

    fn handle_start(
        &self,
        params: &Value,
        is_seed_resume: bool,
        timeout: Duration,
    ) -> Result<Value, String> {
        let game_id = params
            .get("game_id")
            .and_then(Value::as_str)
            .ok_or_else(|| "missing_game_id".to_string())?
            .to_string();
        let url = params
            .get("url")
            .and_then(Value::as_str)
            .ok_or_else(|| "missing_url".to_string())?
            .to_string();
        let save_path = params
            .get("save_path")
            .and_then(Value::as_str)
            .ok_or_else(|| "missing_save_path".to_string())?;
        let save_dir = PathBuf::from(save_path);
        std::fs::create_dir_all(&save_dir).map_err(|e| format!("save_path_error: {e}"))?;

        let only_files: Option<Vec<usize>> = params
            .get("file_indices")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .filter_map(|v| v.as_i64().filter(|&i| i >= 0).map(|i| i as usize))
                    .collect()
            })
            .filter(|v: &Vec<usize>| !v.is_empty());

        let trackers: Option<Vec<String>> = params
            .get("trackers")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .filter_map(|v| v.as_str().map(str::to_string))
                    .filter(|s| !s.is_empty())
                    .collect()
            })
            .filter(|v: &Vec<String>| !v.is_empty());

        let meta_timeout = params
            .get("metadata_timeout_ms")
            .and_then(Value::as_u64)
            .map(Duration::from_millis)
            .unwrap_or(timeout.max(DEFAULT_METADATA_TIMEOUT));

        let session = self.ensure_session()?;

        // Check existing handle for this game: reuse only if url & save_path match.
        let existing_info = {
            let guard = self.state.lock().map_err(|_| "torrent_poisoned".to_string())?;
            guard.torrents.get(&game_id).map(|e| {
                (
                    e.handle.clone(),
                    e.url == url && e.save_path == save_dir,
                    e.only_files == only_files,
                )
            })
        };
        if let Some((existing, same_source, same_files)) = existing_info {
            if same_source {
                if !same_files {
                    if let Some(ref files) = only_files {
                        let set: HashSet<usize> = files.iter().copied().collect();
                        let _ = self.runtime.block_on(session.update_only_files(&existing, &set));
                    }
                }
                let _ = self.runtime.block_on(session.unpause(&existing));
                let mut guard = self.state.lock().map_err(|_| "torrent_poisoned".to_string())?;
                if let Some(entry) = guard.torrents.get_mut(&game_id) {
                    entry.paused = false;
                    entry.seeding = is_seed_resume;
                    entry.only_files = only_files;
                }
                if !is_seed_resume {
                    guard.active_id = Some(game_id);
                }
                return Ok(json!({ "ok": true }));
            }
            let old_hash = TorrentIdOrHash::Hash(existing.info_hash());
            let _ = self.runtime.block_on(session.delete(old_hash, false));
            if let Ok(mut guard) = self.state.lock() {
                guard.torrents.remove(&game_id);
            }
        }

        // Inspect metadata once to decide single-file vs multi-file output folder,
        // and reuse `torrent_bytes` + `seen_peers` so we skip a second magnet handshake.
        let list_opts = AddTorrentOptions {
            list_only: true,
            trackers: trackers.clone(),
            ..Default::default()
        };
        let (entry_folder_name, multi_output_dir, cached_bytes, seen_peers) =
            match self.runtime.block_on(async {
                tokio::time::timeout(
                    meta_timeout,
                    session.add_torrent(AddTorrent::from_url(url.clone()), Some(list_opts)),
                )
                .await
            }) {
                Ok(Ok(AddTorrentResponse::ListOnly(info))) => {
                    let raw_name = info
                        .info
                        .name
                        .as_ref()
                        .map(|n| String::from_utf8_lossy(n.as_ref()).into_owned())
                        .unwrap_or_default();
                    let files: Vec<String> = info
                        .info
                        .iter_file_details()
                        .ok()
                        .map(|it| it.filter_map(|f| f.filename.to_string().ok()).collect())
                        .unwrap_or_default();
                    let cached = if info.torrent_bytes.is_empty() {
                        None
                    } else {
                        Some(info.torrent_bytes)
                    };
                    let peers = if info.seen_peers.is_empty() {
                        None
                    } else {
                        Some(info.seen_peers)
                    };
                    if files.len() > 1 {
                        let sub = sanitize_folder_name(&raw_name, &game_id);
                        (sub.clone(), Some(save_dir.join(&sub)), cached, peers)
                    } else {
                        let single = files
                            .first()
                            .cloned()
                            .filter(|s| !s.is_empty())
                            .unwrap_or_else(|| sanitize_folder_name(&raw_name, &game_id));
                        (single, None, cached, peers)
                    }
                }
                Ok(Err(e)) => return Err(format!("torrent_metadata_failed: {e}")),
                Err(_) => return Err("metadata_timeout".to_string()),
                _ => (sanitize_folder_name("", &game_id), None, None, None),
            };

        let output_dir = match multi_output_dir {
            Some(sub) => {
                std::fs::create_dir_all(&sub).map_err(|e| format!("save_path_error: {e}"))?;
                sub
            }
            None => save_dir.clone(),
        };

        let add_torrent = match cached_bytes {
            Some(bytes) => AddTorrent::from_bytes(bytes),
            None => AddTorrent::from_url(url.clone()),
        };
        let opts = AddTorrentOptions {
            overwrite: true,
            output_folder: Some(output_dir.to_string_lossy().into_owned()),
            only_files: only_files.clone(),
            trackers,
            initial_peers: seen_peers,
            paused: false,
            ..Default::default()
        };

        let response = self
            .runtime
            .block_on(async {
                tokio::time::timeout(
                    meta_timeout,
                    session.add_torrent(add_torrent, Some(opts)),
                )
                .await
            })
            .map_err(|_| "metadata_timeout".to_string())?
            .map_err(|e| format!("torrent_add_failed: {e}"))?;

        let handle = match response {
            AddTorrentResponse::Added(_, h) => h,
            AddTorrentResponse::AlreadyManaged(_, h) => {
                if let Some(ref files) = only_files {
                    let set: HashSet<usize> = files.iter().copied().collect();
                    let _ = self.runtime.block_on(session.update_only_files(&h, &set));
                }
                let _ = self.runtime.block_on(session.unpause(&h));
                h
            }
            AddTorrentResponse::ListOnly(_) => {
                return Err("torrent_unexpected_list_only".to_string());
            }
        };

        let mut guard = self.state.lock().map_err(|_| "torrent_poisoned".to_string())?;
        guard.torrents.insert(
            game_id.clone(),
            ManagedEntry {
                handle,
                url,
                save_path: save_dir,
                folder_name: entry_folder_name,
                only_files,
                seeding: is_seed_resume,
                paused: false,
            },
        );
        if !is_seed_resume {
            guard.active_id = Some(game_id);
        }
        Ok(json!({ "ok": true }))
    }

    fn handle_pause(&self, params: &Value, is_seeding: bool) -> Result<Value, String> {
        let game_id = params
            .get("game_id")
            .and_then(Value::as_str)
            .unwrap_or_default();
        let (session, handle) = {
            let mut guard = self.state.lock().map_err(|_| "torrent_poisoned".to_string())?;
            if !is_seeding && guard.active_id.as_deref() == Some(game_id) {
                guard.active_id = None;
            }
            let entry = guard.torrents.get_mut(game_id);
            let h = entry.map(|e| {
                e.paused = true;
                if is_seeding {
                    e.seeding = false;
                }
                e.handle.clone()
            });
            (guard.session.clone(), h)
        };
        if let (Some(session), Some(handle)) = (session, handle) {
            let _ = self.runtime.block_on(session.pause(&handle));
        }
        Ok(json!({ "ok": true }))
    }

    fn handle_cancel(&self, params: &Value) -> Result<Value, String> {
        let game_id = params
            .get("game_id")
            .and_then(Value::as_str)
            .unwrap_or_default();
        let delete_files = params
            .get("delete_files")
            .and_then(Value::as_bool)
            .unwrap_or(false);
        let (session, removed) = {
            let mut guard = self.state.lock().map_err(|_| "torrent_poisoned".to_string())?;
            if guard.active_id.as_deref() == Some(game_id) {
                guard.active_id = None;
            }
            (guard.session.clone(), guard.torrents.remove(game_id))
        };
        if let (Some(session), Some(entry)) = (session, removed) {
            let id = TorrentIdOrHash::Hash(entry.handle.info_hash());
            let _ = self.runtime.block_on(session.delete(id, delete_files));
        }
        Ok(json!({ "ok": true }))
    }

    fn torrent_status_json(&self, game_id: &str, entry: &ManagedEntry) -> Value {
        let stats = entry.handle.stats();
        let name = if !entry.folder_name.is_empty() {
            entry.folder_name.clone()
        } else {
            entry.handle.name().unwrap_or_default()
        };
        let total = stats.total_bytes as f64;
        let done = stats.progress_bytes as f64;
        let progress = if stats.finished {
            1.0
        } else if total > 0.0 {
            (done / total).clamp(0.0, 1.0)
        } else {
            0.0
        };
        let (download_speed, upload_speed, peers, seeds) = match stats.live.as_ref() {
            Some(live) => {
                // librqbit-core Speed::mbps is MiB/s (bps / 1024 / 1024), not megabits/s.
                let dl = (live.download_speed.mbps * 1_048_576.0).max(0.0);
                let ul = (live.upload_speed.mbps * 1_048_576.0).max(0.0);
                let peers = live.snapshot.peer_stats.live as u64;
                let seen = live.snapshot.peer_stats.seen as u64;
                (dl, ul, peers, seen.saturating_sub(peers))
            }
            None => (0.0, 0.0, 0, 0),
        };
        let is_seeding = (entry.seeding || stats.finished) && !entry.paused;
        let state = match stats.state {
            librqbit::TorrentStatsState::Initializing => STATE_CHECKING_FILES,
            librqbit::TorrentStatsState::Live => {
                if stats.finished {
                    if is_seeding {
                        STATE_SEEDING
                    } else {
                        STATE_FINISHED
                    }
                } else if stats.total_bytes == 0 {
                    STATE_DOWNLOADING_METADATA
                } else {
                    STATE_DOWNLOADING
                }
            }
            librqbit::TorrentStatsState::Paused => {
                if stats.finished {
                    STATE_FINISHED
                } else {
                    STATE_DOWNLOADING
                }
            }
            librqbit::TorrentStatsState::Error => 0,
        };
        json!({
            "gameId": game_id,
            "folderName": name,
            "fileSize": total,
            "bytesDownloaded": done,
            "progress": progress,
            "downloadSpeed": download_speed,
            "uploadSpeed": upload_speed,
            "numPeers": peers,
            "numSeeds": seeds,
            "status": state,
            "error": stats.error,
            "savePath": entry.save_path.to_string_lossy(),
        })
    }

    fn handle_status(&self) -> Result<Value, String> {
        let guard = self.state.lock().map_err(|_| "torrent_poisoned".to_string())?;
        let Some(active_id) = guard.active_id.as_deref() else {
            return Ok(Value::Null);
        };
        let Some(entry) = guard.torrents.get(active_id) else {
            return Ok(Value::Null);
        };
        Ok(self.torrent_status_json(active_id, entry))
    }

    fn handle_seed_status(&self) -> Result<Value, String> {
        let guard = self.state.lock().map_err(|_| "torrent_poisoned".to_string())?;
        let mut rows = Vec::new();
        for (id, entry) in &guard.torrents {
            let stats = entry.handle.stats();
            if (entry.seeding || stats.finished) && !entry.paused {
                rows.push(self.torrent_status_json(id, entry));
            }
        }
        Ok(Value::Array(rows))
    }

    fn handle_torrent_files(&self, params: &Value) -> Result<Value, String> {
        let magnet = params
            .get("magnet")
            .and_then(Value::as_str)
            .ok_or_else(|| "invalid_magnet".to_string())?;
        if !magnet.starts_with("magnet:") {
            return Err("invalid_magnet".to_string());
        }
        let timeout_ms = params
            .get("timeout_ms")
            .and_then(Value::as_u64)
            .unwrap_or(45_000);
        let trackers: Option<Vec<String>> = params
            .get("trackers")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .filter_map(|v| v.as_str().map(str::to_string))
                    .filter(|s| !s.is_empty())
                    .collect()
            })
            .filter(|v: &Vec<String>| !v.is_empty());

        let session = self.ensure_session()?;
        let opts = AddTorrentOptions {
            list_only: true,
            trackers,
            ..Default::default()
        };
        let resp = self
            .runtime
            .block_on(async {
                tokio::time::timeout(
                    Duration::from_millis(timeout_ms),
                    session.add_torrent(AddTorrent::from_url(magnet), Some(opts)),
                )
                .await
            })
            .map_err(|_| "metadata_timeout".to_string())?
            .map_err(|e| format!("metadata_incomplete: {e}"))?;

        match resp {
            AddTorrentResponse::ListOnly(info) => {
                let name = info
                    .info
                    .name
                    .as_ref()
                    .map(|n| String::from_utf8_lossy(n.as_ref()).into_owned())
                    .unwrap_or_default();
                let mut total_size: u64 = 0;
                let mut files = Vec::new();
                if let Ok(iter) = info.info.iter_file_details() {
                    for (idx, details) in iter.enumerate() {
                        let path = details.filename.to_string().unwrap_or_default();
                        let len = details.len;
                        total_size = total_size.saturating_add(len);
                        files.push(json!({
                            "index": idx as i64,
                            "path": path,
                            "length": len as f64,
                        }));
                    }
                }
                let archive_only = !files.is_empty()
                    && files.iter().all(|f| {
                        let p = f
                            .get("path")
                            .and_then(Value::as_str)
                            .unwrap_or_default()
                            .to_ascii_lowercase();
                        p.ends_with(".zip")
                            || p.ends_with(".rar")
                            || p.ends_with(".7z")
                            || p.contains(".part")
                    });
                Ok(json!({
                    "infoHash": info.info_hash.as_string(),
                    "name": name,
                    "totalSize": total_size as f64,
                    "archiveOnly": archive_only,
                    "files": files,
                }))
            }
            AddTorrentResponse::Added(_, h) | AddTorrentResponse::AlreadyManaged(_, h) => {
                let name = h.name().unwrap_or_default();
                let stats = h.stats();
                Ok(json!({
                    "infoHash": h.info_hash().as_string(),
                    "name": name,
                    "totalSize": stats.total_bytes as f64,
                    "archiveOnly": false,
                    "files": [],
                }))
            }
        }
    }
}

impl TorrentBridge for AndroidTorrentBridge {
    fn request(&self, method: &str, params: Value, timeout: Duration) -> Result<Value, String> {
        match method {
            "status" => self.handle_status(),
            "seed_status" => self.handle_seed_status(),
            "torrent_files" => self.handle_torrent_files(&params),
            "action" => {
                let action = params
                    .get("action")
                    .and_then(Value::as_str)
                    .unwrap_or_default();
                match action {
                    "start" => self.handle_start(&params, false, timeout),
                    "resume_seeding" => self.handle_start(&params, true, timeout),
                    "pause" => self.handle_pause(&params, false),
                    "pause_seeding" => self.handle_pause(&params, true),
                    "cancel" => self.handle_cancel(&params),
                    "set_download_limit" => {
                        let limit = params
                            .get("max_download_speed_bytes_per_second")
                            .and_then(Value::as_f64)
                            .filter(|v| v.is_finite() && *v > 0.0)
                            .map(|v| v.floor() as u64);
                        let session = if let Ok(mut guard) = self.state.lock() {
                            guard.max_download_speed = limit;
                            guard.session.clone()
                        } else {
                            None
                        };
                        if let Some(session) = session {
                            session.ratelimits.set_download_bps(to_bps(limit));
                        }
                        Ok(json!({ "ok": true }))
                    }
                    "set_network_interface" => Ok(json!({ "ok": true })),
                    other => Err(format!("unknown_torrent_action: {other}")),
                }
            }
            other => Err(format!("unknown_torrent_method: {other}")),
        }
    }

    fn shutdown(&self) {
        let session = {
            let Ok(mut guard) = self.state.lock() else {
                return;
            };
            guard.active_id = None;
            guard.torrents.clear();
            guard.session.take()
        };
        if let Some(session) = session {
            let _ = self.runtime.block_on(session.stop());
        }
    }
}
