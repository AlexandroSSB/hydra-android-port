//! Shared runtime state for Hydra Android: LevelDB, HydraApi, DownloadManager,
//! live download progress snapshot, and queued event notifications for Kotlin.

use std::collections::VecDeque;
use std::path::PathBuf;
use std::sync::{Arc, Mutex};

use hydra_core::api::HydraApi;
use hydra_core::repacks::Downloader;
use hydra_db::{Db, keys};
use hydra_downloads::manager::{Event, Manager, Progress, SeedStatus};
use serde_json::{Value, json};

use crate::torrent_bridge::AndroidTorrentBridge;

const MAX_EVENTS: usize = 128;

#[derive(Default)]
pub struct LiveSnapshot {
    pub active_progress: Option<Value>,
    pub extractions: std::collections::HashMap<String, f64>,
    pub seeding: Vec<Value>,
    pub events: VecDeque<Value>,
}

pub struct AppRuntime {
    pub db: Arc<Db>,
    pub api: Arc<HydraApi>,
    pub downloads: Arc<Manager>,
    pub torrent_bridge: Arc<AndroidTorrentBridge>,
    pub _tokio: tokio::runtime::Runtime,
    pub default_download_dir: PathBuf,
    pub live: Arc<Mutex<LiveSnapshot>>,
}

impl AppRuntime {
    pub fn start(
        files_dir: PathBuf,
        cache_dir: PathBuf,
        default_download_dir: PathBuf,
    ) -> Result<Arc<Self>, String> {
        std::fs::create_dir_all(&files_dir).map_err(|e| format!("files_dir: {e}"))?;
        std::fs::create_dir_all(&cache_dir).map_err(|e| format!("cache_dir: {e}"))?;
        let _ = std::fs::create_dir_all(&default_download_dir);

        // Ensure hydra_db::paths::native_user_data() points to our Android files dir.
        unsafe {
            std::env::set_var("HYDRA_USER_DATA", &files_dir);
        }

        let db_path = files_dir.join("hydra-db");
        let db = Arc::new(Db::open(&db_path).map_err(|e| format!("db_open: {e}"))?);

        // Ensure default preferences exist with Android download directory.
        ensure_default_prefs(&db, &default_download_dir);

        let http_client = reqwest::blocking::Client::builder()
            .user_agent(HydraApi::user_agent())
            .connect_timeout(std::time::Duration::from_secs(8))
            .timeout(std::time::Duration::from_secs(20))
            .tcp_keepalive(Some(std::time::Duration::from_secs(30)))
            .build()
            .map_err(|e| format!("http_client: {e}"))?;

        let api = Arc::new(HydraApi::new(db.clone(), http_client));

        let tokio = tokio::runtime::Builder::new_multi_thread()
            .worker_threads(2)
            .thread_name("hydra-android-rt")
            .enable_all()
            .build()
            .map_err(|e| format!("tokio: {e}"))?;

        let live = Arc::new(Mutex::new(LiveSnapshot::default()));
        let live_listener = live.clone();
        let db_listener = db.clone();

        let downloads = Manager::new(
            db.clone(),
            Some(api.clone()),
            &files_dir,
            Box::new(move |event| handle_download_event(&live_listener, &db_listener, event)),
        );

        let torrent_dir = cache_dir.join("torrents");
        let bridge = Arc::new(AndroidTorrentBridge::new(
            tokio.handle().clone(),
            torrent_dir,
        ));
        downloads.set_torrent_bridge(bridge.clone());
        downloads.set_enabled_downloaders(Downloader::ALL.to_vec());
        downloads.initialize_torrent();

        hydra_cloud_save::init(hydra_cloud_save::Ctx {
            db: db.clone(),
            api: api.clone(),
            user_data: files_dir.clone(),
            temp_dir: cache_dir.join("cloud-save"),
            is_game_running: Box::new(|_| false),
            emit: Box::new(|_| {}),
        });

        // Restore saved download & upload speed limits on startup.
        let saved_prefs = db.get::<Value>(keys::USER_PREFERENCES);
        let saved_limit = saved_prefs
            .as_ref()
            .and_then(|p| p.get("maxDownloadSpeedBytesPerSecond").and_then(Value::as_f64))
            .filter(|v| v.is_finite() && *v > 0.0)
            .map(|v| v.floor() as u64);
        downloads.set_speed_limit(saved_limit);
        let saved_upload = saved_prefs
            .as_ref()
            .and_then(|p| p.get("maxUploadSpeedBytesPerSecond").and_then(Value::as_f64))
            .filter(|v| v.is_finite() && *v > 0.0)
            .map(|v| v.floor() as u64);
        bridge.set_upload_limit(saved_upload);

        // Refresh global tracker list and "+N" new download options badges asynchronously on startup.
        let db_trackers = db.clone();
        std::thread::spawn(move || {
            hydra_downloads::global_trackers::refresh_on_startup(&db_trackers);
            let _ = hydra_core::download_sources::new_options::check(&db_trackers);
        });

        // Recover stuck active/extracting records and resume startup seeds.
        downloads.bootstrap();

        // Start background watch loop (progress polling every 2s).
        downloads.spawn_watch_loop();

        let runtime = Arc::new(AppRuntime {
            db,
            api,
            downloads,
            torrent_bridge: bridge,
            _tokio: tokio,
            default_download_dir,
            live,
        });

        Ok(runtime)
    }

    pub fn push_event(&self, event: Value) {
        if let Ok(mut live) = self.live.lock() {
            if live.events.len() >= MAX_EVENTS {
                live.events.pop_front();
            }
            live.events.push_back(event);
        }
    }

    pub fn drain_events(&self) -> Vec<Value> {
        if let Ok(mut live) = self.live.lock() {
            live.events.drain(..).collect()
        } else {
            Vec::new()
        }
    }
}

fn ensure_default_prefs(db: &Db, default_download_dir: &PathBuf) {
    let mut prefs: Value = db.get(keys::USER_PREFERENCES).unwrap_or_else(|| json!({}));
    let Some(obj) = prefs.as_object_mut() else {
        return;
    };
    let mut changed = false;
    let dl_missing = obj
        .get("downloadsPath")
        .and_then(Value::as_str)
        .is_none_or(|s| s.is_empty());
    if dl_missing {
        obj.insert(
            "downloadsPath".into(),
            json!(default_download_dir.to_string_lossy()),
        );
        changed = true;
    }
    if !obj.contains_key("extractFilesByDefault") {
        obj.insert("extractFilesByDefault".into(), json!(true));
        changed = true;
    }
    if !obj.contains_key("deleteArchiveFilesAfterExtractionByDefault") {
        obj.insert(
            "deleteArchiveFilesAfterExtractionByDefault".into(),
            json!(true),
        );
        changed = true;
    }
    if !obj.contains_key("seedAfterDownloadComplete") {
        obj.insert("seedAfterDownloadComplete".into(), json!(false));
        changed = true;
    }
    if !obj.contains_key("language") {
        obj.insert("language".into(), json!("auto"));
        changed = true;
    } else if !obj.contains_key("languageAutoMigrated") {
        // Migrate initial seeded default ("en") once to "auto" so device locale is detected.
        if obj.get("language").and_then(Value::as_str) == Some("en") {
            obj.insert("language".into(), json!("auto"));
        }
        obj.insert("languageAutoMigrated".into(), json!(true));
        changed = true;
    }
    if !obj.contains_key("showNsfwContent") {
        obj.insert("showNsfwContent".into(), json!(false));
        changed = true;
    }
    if changed {
        let _ = db.put(keys::USER_PREFERENCES, &prefs);
    }
}

fn progress_to_json(p: &Progress) -> Value {
    json!({
        "gameId": p.game_id,
        "progress": p.progress,
        "downloadSpeed": p.download_speed,
        "timeRemaining": if p.time_remaining.is_finite() { p.time_remaining } else { -1.0 },
        "numPeers": p.num_peers,
        "numSeeds": p.num_seeds,
        "isDownloadingMetadata": p.is_downloading_metadata,
        "isCheckingFiles": p.is_checking_files,
        "isReconnecting": p.is_reconnecting,
        "isRecovering": p.is_recovering,
        "recoveryProgress": p.recovery_progress,
        "bytesDownloaded": p.download.get("bytesDownloaded").and_then(Value::as_f64).unwrap_or(0.0),
        "fileSize": p.download.get("fileSize").and_then(Value::as_f64).unwrap_or(0.0),
        "folderName": p.download.get("folderName").and_then(Value::as_str).unwrap_or_default(),
        "title": p.game.as_ref().and_then(|g| g.get("title")).and_then(Value::as_str).unwrap_or_default(),
        "downloader": p.download.get("downloader").and_then(Value::as_i64).unwrap_or(-1),
    })
}

fn seed_to_json(s: &SeedStatus) -> Value {
    json!({
        "gameId": s.game_id,
        "folderName": s.folder_name,
        "fileSize": s.file_size,
        "progress": s.progress,
        "uploadSpeed": s.upload_speed,
        "numPeers": s.num_peers,
        "numSeeds": s.num_seeds,
        "status": s.status,
    })
}

fn handle_download_event(live: &Arc<Mutex<LiveSnapshot>>, db: &Arc<Db>, event: Event) {
    let Ok(mut snap) = live.lock() else {
        return;
    };
    let push = |s: &mut LiveSnapshot, v: Value| {
        if s.events.len() >= MAX_EVENTS {
            s.events.pop_front();
        }
        s.events.push_back(v);
    };
    match event {
        Event::Progress(Some(p)) => {
            let j = progress_to_json(&p);
            snap.active_progress = Some(j.clone());
            push(&mut snap, json!({ "type": "progress", "data": j }));
        }
        Event::Progress(None) => {
            snap.active_progress = None;
            push(&mut snap, json!({ "type": "progress", "data": Value::Null }));
        }
        Event::Updated => {
            push(&mut snap, json!({ "type": "updated" }));
        }
        Event::Completed { title, game_id } => {
            snap.active_progress = None;
            crate::commands::push_local_notification(db, "Download Complete", &title, "download_complete");
            push(
                &mut snap,
                json!({ "type": "completed", "gameId": game_id, "title": title }),
            );
        }
        Event::ExtractionProgress { game_id, progress } => {
            snap.extractions.insert(game_id.clone(), progress);
            push(
                &mut snap,
                json!({ "type": "extractionProgress", "gameId": game_id, "progress": progress }),
            );
        }
        Event::ExtractionComplete { game_id, notify } => {
            snap.extractions.remove(&game_id);
            push(
                &mut snap,
                json!({ "type": "extractionComplete", "gameId": game_id, "notify": notify }),
            );
        }
        Event::ExtractionFailed { game_id, failure } => {
            snap.extractions.remove(&game_id);
            push(
                &mut snap,
                json!({
                    "type": "extractionFailed",
                    "gameId": game_id,
                    "reason": format!("{failure:?}"),
                }),
            );
        }
        Event::SeedingStatus(seeds) => {
            let seeding_vals: Vec<Value> = seeds.iter().map(seed_to_json).collect();
            let data = json!(seeding_vals);
            snap.seeding = seeding_vals;
            push(&mut snap, json!({ "type": "seeding", "data": data }));
        }
        Event::Failed { game_id, error } => {
            snap.active_progress = None;
            push(
                &mut snap,
                json!({ "type": "failed", "gameId": game_id, "error": error }),
            );
        }
        Event::Halted { title, game_id } => {
            snap.active_progress = None;
            push(
                &mut snap,
                json!({ "type": "halted", "gameId": game_id, "title": title }),
            );
        }
        Event::ArchiveDeletionPrompt(paths) => {
            push(
                &mut snap,
                json!({ "type": "archiveDeletionPrompt", "paths": paths }),
            );
        }
        Event::ClassicsFilesReady { game_id, folder } => {
            push(
                &mut snap,
                json!({
                    "type": "classicsReady",
                    "gameId": game_id,
                    "folder": folder.to_string_lossy(),
                }),
            );
        }
    }
}
