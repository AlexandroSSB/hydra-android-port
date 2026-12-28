//! JSON-RPC command dispatcher exposed to Kotlin via JNI.

use std::path::{Path, PathBuf};
use std::sync::Arc;

use hydra_core::api::Options as ApiOptions;
use hydra_core::debrid;
use hydra_core::download_sources;
use hydra_core::executables;
use hydra_core::library_actions;
use hydra_core::repacks::{self, Downloader};
use hydra_db::keys;
use hydra_downloads::manager::{StartPayload, disk_usage};
use serde_json::{Map, Value, json};

use crate::state::AppRuntime;

pub fn dispatch(rt: &Arc<AppRuntime>, method: &str, params: &Value) -> Result<Value, String> {
    match method {
        // ---- Home & Catalogue ----
        "home_featured" => home_featured(rt, params),
        "home_section" => home_section(rt, params),
        "random_game" => random_game(rt, params),
        "catalogue_search" => catalogue_search(rt, params),
        "catalogue_filters" => catalogue_filters(rt, params),
        "catalogue_names" => catalogue_names_rpc(rt, params),
        "catalogue_suggestions" => catalogue_suggestions(rt, params),
        "search_history_get" => search_history_get(rt),
        "search_history_add" => search_history_add(rt, params),
        "search_history_clear" => search_history_clear(rt),
        "game_details" => game_details(rt, params),
        "game_extras" => game_extras(rt, params),
        "game_repacks" => game_repacks(rt, params),
        "game_reviews" => game_reviews(rt, params),
        "game_review_vote" => game_review_vote(rt, params),
        "game_review_submit" => game_review_submit(rt, params),
        "game_review_delete" => game_review_delete(rt, params),
        "game_review_replies" => game_review_replies(rt, params),

        // ---- Download Sources ----
        "sources_list" => Ok(json!(download_sources::stored(&rt.db))),
        "sources_add" => sources_add(rt, params),
        "sources_remove" => sources_remove(rt, params),
        "sources_remove_all" => sources_remove_all(rt),
        "sources_sync" => sources_sync(rt),
        "sources_sync_one" => sources_sync_one(rt, params),
        "game_clear_new_options" => game_clear_new_options(rt, params),
        "trackers_refresh" => trackers_refresh(rt, params),

        // ---- Library & Collections ----
        "library_list" => library_list(rt),
        "library_add" => library_add(rt, params),
        "library_add_custom" => library_add_custom(rt, params),
        "library_remove" => library_remove(rt, params),
        "library_toggle_favorite" => library_toggle_favorite(rt, params),
        "library_toggle_conceal" => library_toggle_conceal(rt, params),
        "library_scan_executables" => library_scan_executables(params),
        "library_scan_installed_games" => library_scan_installed_games(rt, params),
        "library_import_scanned" => library_import_scanned(rt, params),
        "collections_list" => collections_list(rt),
        "collections_create" => collections_create(rt, params),
        "collections_rename" => collections_rename(rt, params),
        "collections_delete" => collections_delete(rt, params),
        "collections_toggle_game" => collections_toggle_game(rt, params),
        "game_rename" => game_rename(rt, params),
        "game_set_playtime" => game_set_playtime(rt, params),
        "game_record_launch" => game_record_launch(rt, params),
        "game_artwork_search" => game_artwork_search(rt, params),
        "game_set_artwork" => game_set_artwork(rt, params),
        "game_transfer" => game_transfer(rt, params),
        "game_achievements" => game_achievements(rt, params),

        // ---- Hydra Cloud Sync, Profile & Notifications ----
        "cloud_sync_library" => cloud_sync_library(rt),
        "profile_get" => profile_get(rt),
        "profile_update_privacy" => profile_update_privacy(rt, params),
        "profile_unblock_user" => profile_unblock_user(rt, params),
        "notifications_list" => notifications_list(rt),
        "notifications_mark_read" => notifications_mark_read(rt, params),
        "notifications_delete" => notifications_delete(rt, params),
        "notifications_clear_all" => notifications_clear_all(rt),

        // ---- Social (Friends, Requests, User Profiles, Chat) ----
        "social_friends_list" => social_friends_list(rt, params),
        "social_friends_search" => social_friends_search(rt, params),
        "social_friend_action" => social_friend_action(rt, params),
        "social_user_profile" => social_user_profile(rt, params),
        "social_chats_list" => social_chats_list(rt, params),
        "social_chat_messages" => social_chat_messages(rt, params),
        "social_chat_send" => social_chat_send(rt, params),
        "social_chat_mark_read" => social_chat_mark_read(rt, params),
        "social_chat_react" => social_chat_react(rt, params),

        // ---- Downloads ----
        "downloads_state" => downloads_state(rt),
        "download_start" => download_start(rt, params),
        "download_pause" => download_pause(rt, params),
        "download_resume" => download_resume(rt, params),
        "download_cancel" => download_cancel(rt, params),
        "download_remove" => download_remove(rt, params),
        "download_debrid_files" => download_debrid_files(rt, params),
        "download_check_hosters" => download_check_hosters(rt, params),
        "download_move_queue" => download_move_queue(rt, params),
        "download_extract" => download_extract(rt, params),
        "download_set_speed_limit" => download_set_speed_limit(rt, params),
        "download_set_upload_limit" => download_set_upload_limit(rt, params),
        "download_pause_all" => download_pause_all(rt),
        "download_resume_all" => download_resume_all(rt),
        "download_clear_completed" => download_clear_completed(rt),
        "download_delete_archives" => download_delete_archives(params),
        "game_set_executable" => game_set_executable(rt, params),
        "game_installer_info" => game_installer_info(rt, params),
        "game_verify_repack" => game_verify_repack(rt, params),
        "game_scan_achievements" => game_scan_achievements(rt, params),
        "cloud_save_overview" => cloud_save_overview(rt, params),
        "cloud_save_sync" => cloud_save_sync(rt, params),
        "game_mark_installer_launched" => game_mark_installer_launched(rt, params),
        "game_scan_installed" => game_scan_installed(rt, params),
        "game_delete_installer_files" => game_delete_installer_files(rt, params),
        "download_pause_seed" => {
            let shop = str_param(params, "shop").unwrap_or("steam");
            let object_id = req_str(params, "objectId")?;
            rt.downloads.pause_game_seed(shop, &object_id);
            Ok(json!({ "ok": true }))
        }
        "download_resume_seed" => {
            let shop = str_param(params, "shop").unwrap_or("steam");
            let object_id = req_str(params, "objectId")?;
            rt.downloads.resume_game_seed(shop, &object_id);
            Ok(json!({ "ok": true }))
        }

        // ---- Prefs / Debrid / Auth / System ----
        "prefs_get" => Ok(rt.db.get(keys::USER_PREFERENCES).unwrap_or_else(|| json!({}))),
        "prefs_update" => prefs_update(rt, params),
        "debrid_test" => debrid_test(rt, params),
        "auth_status" => auth_status(rt),
        "auth_apply_callback" => auth_apply_callback(rt, params),
        "auth_logout" => {
            rt.api.clear_session();
            Ok(json!({ "ok": true }))
        }
        other => Err(format!("unknown_method: {other}")),
    }
}

fn str_param<'a>(params: &'a Value, key: &str) -> Option<&'a str> {
    params.get(key).and_then(Value::as_str).filter(|s| !s.is_empty())
}

fn req_str(params: &Value, key: &str) -> Result<String, String> {
    str_param(params, key)
        .map(str::to_string)
        .ok_or_else(|| format!("missing_param: {key}"))
}

fn show_nsfw_enabled(rt: &Arc<AppRuntime>, params: &Value) -> bool {
    if let Some(explicit) = params.get("showNsfw").and_then(Value::as_bool) {
        return explicit;
    }
    rt.db
        .get::<Value>(keys::USER_PREFERENCES)
        .and_then(|p| p.get("showNsfwContent").and_then(Value::as_bool))
        .unwrap_or(false)
}

fn is_nsfw_title_or_genres(title: &str, genres: &[String]) -> bool {
    if genres.iter().any(|g| {
        g.eq_ignore_ascii_case("sexual content") || g.eq_ignore_ascii_case("nudity")
    }) {
        return true;
    }
    let lower = title.to_lowercase();
    const NSFW_SUBSTRINGS: &[&str] = &[
        "18+",
        "adult only",
        "adults only",
        "hentai",
        "hent-ai",
        "eroge",
        "futanari",
        "nsfw",
        "porno",
        "porn",
        "ahegao",
        "oppai",
        "femdom",
        "bdsm",
        "h-game",
        "色色",
        "エロ",
    ];
    if NSFW_SUBSTRINGS.iter().any(|s| lower.contains(s)) {
        return true;
    }
    const NSFW_WORDS: &[&str] = &[
        "erotic", "erotica", "ecchi", "sex", "sexy", "fap", "lewd", "xxx", "milf", "boobs",
        "tits", "incest", "futa", "brothel", "horny", "cuck", "orgasm", "playmate", "fetish",
        "lust", "nude", "nudity", "waifu", "succubus", "uncensored", "stripper", "harem", "dik",
    ];
    lower
        .split(|c: char| !c.is_alphanumeric())
        .any(|tok| !tok.is_empty() && NSFW_WORDS.contains(&tok))
}

fn is_nsfw_edge(edge: &Value) -> bool {
    if let Some(sv) = edge.get("searchVector").and_then(Value::as_str) {
        let sv_lower = sv.to_lowercase();
        // Steam tag IDs: 9130 = Hentai, 24904 = NSFW, plus unambiguous adult publisher/title tokens.
        const NSFW_SV_MARKERS: &[&str] = &[
            "'9130':",
            "'24904':",
            "hentai",
            "hent-ai",
            "eroge",
            "futanari",
            "nsfw",
            "ahegao",
            "oppai",
            "femdom",
            "'horny':",
            "'futa':",
            "'porn':",
            "'porno':",
            "'ecchi':",
            "'lewd':",
            "'milf':",
            "'bdsm':",
            "'boobs':",
            "'incest':",
            "'brothel':",
            "'xxx':",
            "'erotic':",
            "'erotica':",
            "'succubus':",
        ];
        if NSFW_SV_MARKERS.iter().any(|m| sv_lower.contains(m)) {
            return true;
        }
    }
    let genres: Vec<String> = edge
        .get("genres")
        .and_then(Value::as_array)
        .map(|a| {
            a.iter()
                .filter_map(|v| v.as_str().map(str::to_string))
                .collect()
        })
        .unwrap_or_default();
    let title = edge.get("title").and_then(Value::as_str).unwrap_or("");
    is_nsfw_title_or_genres(title, &genres)
}

fn home_featured(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let lang = str_param(params, "language").unwrap_or("en");
    let show_nsfw = show_nsfw_enabled(rt, params);
    let mut data = rt
        .api
        .get(
            "/catalogue/featured",
            &[("language", lang.to_string())],
            ApiOptions::public(),
        )
        .map_err(|e| e.to_string())?;
    if let Some(arr) = data.as_array_mut() {
        if !show_nsfw {
            arr.retain(|e| !is_nsfw_edge(e));
        }
        download_sources::set_names(&rt.db, arr);
    }
    Ok(data)
}

fn home_section(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let category = str_param(params, "category").unwrap_or("hot");
    let take = params
        .get("take")
        .and_then(Value::as_u64)
        .unwrap_or(12)
        .max(5);
    let skip = params.get("skip").and_then(Value::as_u64).unwrap_or(0);
    let show_nsfw = show_nsfw_enabled(rt, params);
    let mut data = rt
        .api
        .get(
            &format!("/catalogue/{category}"),
            &[("take", take.to_string()), ("skip", skip.to_string())],
            ApiOptions::public(),
        )
        .map_err(|e| e.to_string())?;
    if let Some(arr) = data.as_array_mut() {
        if !show_nsfw {
            arr.retain(|e| !is_nsfw_edge(e));
        }
        download_sources::set_names(&rt.db, arr);
    }
    Ok(data)
}

fn catalogue_search(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let take = params.get("take").and_then(Value::as_u64).unwrap_or(24).max(5);
    let skip = params.get("skip").and_then(Value::as_u64).unwrap_or(0);
    let title = str_param(params, "title").unwrap_or("");
    let sort_by = str_param(params, "sortBy").unwrap_or("popularity");
    let sort_order = str_param(params, "sortOrder").unwrap_or("desc");
    let show_nsfw = show_nsfw_enabled(rt, params);

    let arr_or_empty = |k: &str| {
        params
            .get(k)
            .and_then(Value::as_array)
            .cloned()
            .unwrap_or_default()
    };
    let source_ids: Vec<String> = params
        .get("downloadSourceIds")
        .and_then(Value::as_array)
        .map(|a| {
            a.iter()
                .filter_map(|v| v.as_str().map(str::to_string))
                .collect()
        })
        .unwrap_or_default();

    let source_games = if source_ids.is_empty() {
        None
    } else {
        let games = download_sources::games_of(&rt.db, &source_ids);
        if games.is_empty() {
            return Ok(json!({ "edges": [], "count": 0, "nextSkip": skip, "hasMore": false }));
        }
        Some(games)
    };

    let fetch_page = |batch_take: u64, batch_skip: u64| -> Result<(Vec<Value>, u64), String> {
        let mut body = Map::new();
        body.insert("title".into(), json!(title));
        body.insert("sortBy".into(), json!(sort_by));
        body.insert("sortOrder".into(), json!(sort_order));
        body.insert("tags".into(), json!(arr_or_empty("tags")));
        body.insert("publishers".into(), json!(arr_or_empty("publishers")));
        body.insert("genres".into(), json!(arr_or_empty("genres")));
        body.insert("developers".into(), json!(arr_or_empty("developers")));
        body.insert("protondbSupportBadges".into(), json!(arr_or_empty("protondbSupportBadges")));
        body.insert("deckCompatibility".into(), json!(arr_or_empty("deckCompatibility")));
        if let Some(yr) = params.get("releaseYear").filter(|v| v.is_object()) {
            let mut range = Map::new();
            if let Some(gte) = yr.get("gte").and_then(Value::as_i64) {
                range.insert("gte".into(), json!(gte));
            }
            if let Some(lte) = yr.get("lte").and_then(Value::as_i64) {
                range.insert("lte".into(), json!(lte));
            }
            if !range.is_empty() {
                body.insert("releaseYear".into(), Value::Object(range));
            }
        }
        body.insert("take".into(), json!(batch_take));
        body.insert("skip".into(), json!(batch_skip));
        let response = if let Some(ref games) = source_games {
            body.insert("games".into(), json!(games));
            rt.api
                .post_gzip("/catalogue/search", &Value::Object(body), ApiOptions::public())
        } else {
            rt.api
                .post("/catalogue/search", &Value::Object(body), ApiOptions::public())
        }
        .map_err(|e| e.to_string())?;
        let edges = response
            .get("edges")
            .and_then(Value::as_array)
            .cloned()
            .unwrap_or_default();
        let count = response.get("count").and_then(Value::as_u64).unwrap_or(0);
        Ok((edges, count))
    };

    let mut collected: Vec<Value> = Vec::new();
    let mut cursor = skip;
    let mut total_count = 0u64;
    let mut exhausted = false;
    let max_rounds = if show_nsfw { 1 } else { 3 };
    let batch_size = if show_nsfw { take } else { (take * 2).clamp(10, 50) };

    for _ in 0..max_rounds {
        let (raw_edges, count) = fetch_page(batch_size, cursor)?;
        total_count = count;
        let raw_len = raw_edges.len() as u64;
        if raw_len == 0 {
            exhausted = true;
            break;
        }
        for edge in raw_edges {
            cursor += 1;
            if show_nsfw || !is_nsfw_edge(&edge) {
                collected.push(edge);
                if collected.len() as u64 >= take {
                    break;
                }
            }
        }
        if collected.len() as u64 >= take || raw_len < batch_size || (total_count > 0 && cursor >= total_count) {
            if raw_len < batch_size || (total_count > 0 && cursor >= total_count) {
                exhausted = true;
            }
            break;
        }
    }

    download_sources::set_names(&rt.db, &mut collected);
    let display_count = if !show_nsfw && skip == 0 && collected.is_empty() {
        0
    } else {
        total_count
    };
    let has_more = !exhausted && !collected.is_empty() && (total_count == 0 || cursor < total_count);
    Ok(json!({
        "edges": collected,
        "count": display_count,
        "nextSkip": cursor,
        "hasMore": has_more,
    }))
}

fn catalogue_filters(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let raw_lang = str_param(params, "language").unwrap_or("en");
    let show_nsfw = show_nsfw_enabled(rt, params);
    let lang = match raw_lang {
        "en" | "es" | "pt" | "ru" | "fr" => raw_lang,
        l if l.starts_with("pt") => "pt",
        l if l.starts_with("es") => "es",
        l if l.starts_with("fr") => "fr",
        l if l.starts_with("ru") => "ru",
        _ => "en",
    };
    let mut genres = rt
        .api
        .get(
            "/catalogue/steam/genres",
            &[("language", "en".to_string())],
            ApiOptions::public(),
        )
        .unwrap_or_else(|_| json!([]));
    if !show_nsfw {
        if let Some(arr) = genres.as_array_mut() {
            arr.retain(|v| {
                let s = v.as_str().unwrap_or("");
                !s.eq_ignore_ascii_case("sexual content") && !s.eq_ignore_ascii_case("nudity")
            });
        }
    }
    let raw_tags = rt
        .api
        .get(
            "/catalogue/steam/tags",
            &[("language", lang.to_string())],
            ApiOptions::public(),
        )
        .unwrap_or_else(|_| json!({}));
    const NSFW_TAG_IDS: &[i64] = &[9130, 24904, 12095, 6650, 40500];
    let tags = match raw_tags {
        Value::Object(map) => {
            let mut list: Vec<Value> = map
                .into_iter()
                .filter_map(|(name, id)| {
                    let n = id.as_i64()?;
                    if !show_nsfw && NSFW_TAG_IDS.contains(&n) {
                        return None;
                    }
                    Some(json!({ "id": n, "name": name }))
                })
                .collect();
            list.sort_by(|a, b| {
                a.get("name")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .cmp(b.get("name").and_then(Value::as_str).unwrap_or(""))
            });
            Value::Array(list)
        }
        other => other,
    };
    let sources = download_sources::stored(&rt.db);
    Ok(json!({
        "genres": genres,
        "tags": tags,
        "sources": sources,
    }))
}

fn game_details(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let lang = str_param(params, "language").unwrap_or("en");

    let api_url = hydra_core::config::api_url();
    let client = hydra_store::http_client();
    let assets = hydra_store::steam::hydra_assets(&client, &api_url, shop, &object_id)
        .or_else(|| {
            if shop == "steam" {
                object_id
                    .parse::<u64>()
                    .ok()
                    .map(hydra_store::steam::steam_cdn_assets)
            } else {
                None
            }
        });

    let steam = if shop == "steam" {
        object_id.parse::<u64>().ok().and_then(|app_id| {
            let steam_lang = hydra_store::steam::steam_language(lang);
            hydra_store::steam::app_details(&client, app_id, steam_lang)
                .ok()
                .flatten()
        })
    } else {
        None
    };

    let stats = rt
        .api
        .get(
            &format!("/games/{shop}/{object_id}/stats"),
            &[],
            ApiOptions::public(),
        )
        .ok();

    let key = library_actions::game_key(shop, &object_id);
    let in_library = rt.db.get_in::<Value>(keys::GAMES, &key);
    let exe_path = in_library
        .as_ref()
        .and_then(|g| g.get("executablePath").and_then(Value::as_str))
        .filter(|s| !s.is_empty())
        .map(str::to_string);
    let download = rt
        .db
        .get_in::<Value>(keys::DOWNLOADS, &key)
        .filter(|d| d.get("status").and_then(Value::as_str) != Some("removed"));
    let (finished_step, installer_path) = download
        .as_ref()
        .and_then(Value::as_object)
        .map(|d| compute_finished_step(d, exe_path.as_deref()))
        .unwrap_or((None, None));
    let source_downloads = download_sources::downloads(&rt.db, shop, &object_id);

    let title = steam
        .as_ref()
        .map(|s| s.name.clone())
        .or_else(|| {
            in_library
                .as_ref()
                .and_then(|g| g.get("title").and_then(Value::as_str).map(str::to_string))
        })
        .unwrap_or_else(|| object_id.clone());

    let screenshots: Vec<Value> = steam
        .as_ref()
        .map(|s| {
            s.screenshots
                .iter()
                .map(|sc| {
                    json!({
                        "thumbnail": sc.thumbnail,
                        "full": sc.full,
                    })
                })
                .collect()
        })
        .unwrap_or_default();

    let description_html = steam
        .as_ref()
        .map(|s| s.about_the_game.clone())
        .unwrap_or_default();
    let short_description = steam
        .as_ref()
        .map(|s| s.short_description.clone())
        .unwrap_or_default();
    let plain_description = if !short_description.is_empty() {
        strip_html(&short_description)
    } else {
        strip_html(&description_html)
    };

    let genres_vec = steam.as_ref().map(|s| s.genres.clone()).unwrap_or_default();
    let is_nsfw = steam
        .as_ref()
        .is_some_and(|s| s.content_descriptor_ids.contains(&3))
        || is_nsfw_title_or_genres(&title, &genres_vec);

    let controller_support = steam
        .as_ref()
        .map(|s| match s.controller_support {
            hydra_store::steam::ControllerSupport::Full => "full",
            hydra_store::steam::ControllerSupport::Partial => "partial",
            hydra_store::steam::ControllerSupport::None => "none",
        })
        .unwrap_or("none");

    let movies: Vec<Value> = steam
        .as_ref()
        .map(|s| {
            s.movies
                .iter()
                .filter_map(|m| {
                    let url = m.best_source()?.to_string();
                    let sd_url = m
                        .mp4
                        .as_ref()
                        .and_then(|v| v.sd.clone().or_else(|| v.max.clone()))
                        .or_else(|| m.webm.as_ref().and_then(|v| v.sd.clone().or_else(|| v.max.clone())));
                    Some(json!({
                        "id": m.id,
                        "name": m.name,
                        "thumbnail": m.thumbnail,
                        "url": url,
                        "sdUrl": sd_url,
                    }))
                })
                .collect()
        })
        .unwrap_or_default();

    let pc_req_min = steam
        .as_ref()
        .and_then(|s| s.pc_requirements.minimum.as_deref())
        .map(strip_html)
        .filter(|s| !s.is_empty());
    let pc_req_rec = steam
        .as_ref()
        .and_then(|s| s.pc_requirements.recommended.as_deref())
        .map(strip_html)
        .filter(|s| !s.is_empty());
    let supported_languages = steam
        .as_ref()
        .map(|s| strip_html(&s.supported_languages))
        .filter(|s| !s.is_empty());

    let lib_str = |k: &str| {
        in_library
            .as_ref()
            .and_then(|g| g.get(k).and_then(Value::as_str))
            .filter(|s| !s.is_empty())
            .map(str::to_string)
    };
    let effective_title = lib_str("title").unwrap_or(title);
    let icon_url = lib_str("customIconUrl")
        .or_else(|| assets.as_ref().and_then(|a| a.icon.clone()))
        .or_else(|| lib_str("iconUrl"));
    let cover_url = lib_str("customCoverImageUrl")
        .or_else(|| assets.as_ref().and_then(|a| a.cover.clone()))
        .or_else(|| lib_str("coverImageUrl"));
    let library_url = lib_str("customCoverImageUrl")
        .or_else(|| assets.as_ref().and_then(|a| a.library.clone()))
        .or_else(|| lib_str("libraryImageUrl"));
    let hero_url = lib_str("customHeroImageUrl")
        .or_else(|| assets.as_ref().and_then(|a| a.hero.clone()))
        .or_else(|| lib_str("libraryHeroImageUrl"));
    let logo_url = lib_str("customLogoImageUrl")
        .or_else(|| assets.as_ref().and_then(|a| a.logo.clone()));

    Ok(json!({
        "shop": shop,
        "objectId": object_id,
        "title": effective_title,
        "shortDescription": short_description,
        "description": plain_description,
        "aboutHtml": description_html,
        "releaseDate": steam.as_ref().map(|s| s.release_date.clone()),
        "developers": steam.as_ref().map(|s| s.developers.clone()).unwrap_or_default(),
        "publishers": steam.as_ref().map(|s| s.publishers.clone()).unwrap_or_default(),
        "genres": genres_vec,
        "isNsfw": is_nsfw,
        "controllerSupport": controller_support,
        "supportedLanguages": supported_languages,
        "pcRequirements": {
            "minimum": pc_req_min,
            "recommended": pc_req_rec,
        },
        "screenshots": screenshots,
        "movies": movies,
        "iconUrl": icon_url,
        "coverImageUrl": cover_url,
        "libraryImageUrl": library_url,
        "libraryHeroImageUrl": hero_url,
        "logoImageUrl": logo_url,
        "stats": stats,
        "inLibrary": in_library.is_some(),
        "libraryEntry": in_library,
        "download": download,
        "executablePath": exe_path,
        "finishedStep": finished_step,
        "installerPath": installer_path,
        "repacksCount": source_downloads.len(),
        "downloadSources": download_sources::names(&rt.db, shop, &object_id),
    }))
}

fn game_extras(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam").to_string();
    let object_id = req_str(params, "objectId")?;
    let show_nsfw = show_nsfw_enabled(rt, params);

    let (protondb, hltb, similar) = std::thread::scope(|s| {
        let rt1 = Arc::clone(rt);
        let sh1 = shop.clone();
        let id1 = object_id.clone();
        let h_proton = s.spawn(move || {
            rt1.api
                .get(
                    &format!("/games/{sh1}/{id1}/protondb"),
                    &[],
                    ApiOptions::public(),
                )
                .ok()
                .filter(Value::is_object)
        });

        let rt2 = Arc::clone(rt);
        let sh2 = shop.clone();
        let id2 = object_id.clone();
        let h_hltb = s.spawn(move || {
            rt2.api
                .get(
                    &format!("/games/{sh2}/{id2}/how-long-to-beat"),
                    &[],
                    ApiOptions::public(),
                )
                .ok()
                .and_then(|v| v.as_array().cloned())
                .unwrap_or_default()
        });

        let rt3 = Arc::clone(rt);
        let sh3 = shop.clone();
        let id3 = object_id.clone();
        let h_similar = s.spawn(move || {
            let mut list = rt3
                .api
                .get(
                    &format!("/catalogue/{sh3}/{id3}/similar"),
                    &[("take", "12".to_string())],
                    ApiOptions::public(),
                )
                .ok()
                .and_then(|v| v.as_array().cloned())
                .unwrap_or_default();
            if !show_nsfw {
                list.retain(|e| !is_nsfw_edge(e));
            }
            let mut seen = std::collections::HashSet::new();
            list.retain(|e| {
                let eid = e.get("objectId").and_then(Value::as_str).unwrap_or("");
                let eshop = e.get("shop").and_then(Value::as_str).unwrap_or("");
                !eid.is_empty() && eid != id3 && eshop == sh3 && seen.insert(eid.to_string())
            });
            list.truncate(9);
            download_sources::set_names(&rt3.db, &mut list);
            list
        });

        (
            h_proton.join().unwrap_or(None),
            h_hltb.join().unwrap_or_default(),
            h_similar.join().unwrap_or_default(),
        )
    });

    Ok(json!({
        "protondb": protondb,
        "hltb": hltb,
        "similar": similar,
    }))
}

fn catalogue_names_rpc(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let list = str_param(params, "list").unwrap_or("developers");
    if list != "developers" && list != "publishers" {
        return Err(format!("invalid_list: {list}"));
    }
    let key = format!("steam:{list}");
    let now_ms = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0);
    const CACHE_MS: i64 = 24 * 60 * 60 * 1000;
    let cached: Option<Value> = rt.db.get_in(keys::CATALOGUE_NAMES_CACHE, &key);
    if let Some(c) = &cached {
        if c.get("updatedAt")
            .and_then(Value::as_i64)
            .is_some_and(|at| at + CACHE_MS > now_ms)
        {
            if let Some(names) = c.get("names") {
                return Ok(names.clone());
            }
        }
    }
    match rt
        .api
        .get(&format!("/catalogue/steam/{list}"), &[], ApiOptions::public())
    {
        Ok(Value::Array(items)) => {
            let names: Vec<String> = items
                .into_iter()
                .filter_map(|v| v.as_str().map(str::to_string))
                .collect();
            let _ = rt.db.put_in(
                keys::CATALOGUE_NAMES_CACHE,
                &key,
                &json!({ "names": names, "updatedAt": now_ms }),
            );
            Ok(json!(names))
        }
        Ok(other) => Ok(other),
        Err(e) => {
            if let Some(names) = cached.and_then(|c| c.get("names").cloned()) {
                Ok(names)
            } else {
                Err(e.to_string())
            }
        }
    }
}

fn catalogue_suggestions(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let query = str_param(params, "query").unwrap_or("").trim();
    if query.chars().count() < 2 {
        return Ok(json!([]));
    }
    let limit = params
        .get("limit")
        .and_then(Value::as_u64)
        .unwrap_or(6)
        .clamp(1, 10);
    let show_nsfw = show_nsfw_enabled(rt, params);
    let mut items = rt
        .api
        .get(
            "/catalogue/search/suggestions",
            &[
                ("query", query.to_string()),
                ("limit", limit.to_string()),
                ("shop", "steam".to_string()),
            ],
            ApiOptions::public(),
        )
        .map_err(|e| e.to_string())?
        .as_array()
        .cloned()
        .unwrap_or_default();
    if !show_nsfw {
        items.retain(|e| !is_nsfw_edge(e));
    }
    Ok(Value::Array(items))
}

const SEARCH_HISTORY_KEY: &str = "searchHistory";

fn search_history_get(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    let list: Vec<Value> = rt.db.get(SEARCH_HISTORY_KEY).unwrap_or_default();
    let queries: Vec<String> = list
        .into_iter()
        .filter_map(|e| e.get("query").and_then(Value::as_str).map(str::to_string))
        .filter(|s| !s.is_empty())
        .take(15)
        .collect();
    Ok(json!(queries))
}

fn search_history_add(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let query = str_param(params, "query").unwrap_or("").trim();
    if query.is_empty() {
        return search_history_get(rt);
    }
    let now_ms = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0);
    let mut list: Vec<Value> = rt.db.get(SEARCH_HISTORY_KEY).unwrap_or_default();
    let lower = query.to_lowercase();
    list.retain(|e| {
        e.get("query")
            .and_then(Value::as_str)
            .is_some_and(|q| q.to_lowercase() != lower)
    });
    list.insert(
        0,
        json!({ "query": query, "timestamp": now_ms, "context": "catalogue" }),
    );
    list.truncate(15);
    let _ = rt.db.put(SEARCH_HISTORY_KEY, &list);
    search_history_get(rt)
}

fn search_history_clear(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    let _ = rt.db.put(SEARCH_HISTORY_KEY, &json!([]));
    Ok(json!([]))
}

fn random_game(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let show_nsfw = show_nsfw_enabled(rt, params);
    let seed = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_nanos() as u64)
        .unwrap_or(42);
    // Pick a random slice from the top 600 popular games on Hydra catalogue
    let skip = (seed % 560) as u64;
    let body = json!({
        "title": "",
        "sortBy": "popularity",
        "sortOrder": "desc",
        "tags": [],
        "publishers": [],
        "genres": [],
        "developers": [],
        "protondbSupportBadges": [],
        "deckCompatibility": [],
        "take": 20,
        "skip": skip,
    });
    let resp = rt
        .api
        .post("/catalogue/search", &body, ApiOptions::public())
        .map_err(|e| e.to_string())?;
    let mut edges = resp
        .get("edges")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    if !show_nsfw {
        edges.retain(|e| !is_nsfw_edge(e));
    }
    if edges.is_empty() {
        return Err("no_random_game_found".into());
    }
    let idx = ((seed >> 16) as usize) % edges.len();
    let mut chosen = vec![edges.swap_remove(idx)];
    download_sources::set_names(&rt.db, &mut chosen);
    Ok(chosen.remove(0))
}

fn serialize_reply(r: &hydra_core::reviews::Reply) -> Value {
    let translations: Map<String, Value> = r
        .translations
        .iter()
        .map(|(k, v)| (k.clone(), json!(v)))
        .collect();
    json!({
        "id": r.id,
        "html": r.html,
        "text": strip_html(&r.html),
        "createdAt": r.created_at,
        "upvotes": r.votes.upvotes,
        "downvotes": r.votes.downvotes,
        "hasUpvoted": r.votes.has_upvoted,
        "hasDownvoted": r.votes.has_downvoted,
        "isBlocked": r.is_blocked,
        "user": {
            "id": r.user.id,
            "displayName": r.user.display_name,
            "profileImageUrl": r.user.profile_image_url,
        },
        "translations": translations,
        "detectedLanguage": r.detected_language,
    })
}

fn serialize_review(r: &hydra_core::reviews::Review) -> Value {
    let translations: Map<String, Value> = r
        .translations
        .iter()
        .map(|(k, v)| (k.clone(), json!(v)))
        .collect();
    json!({
        "id": r.id,
        "html": r.html,
        "text": strip_html(&r.html),
        "score": r.score,
        "createdAt": r.created_at,
        "upvotes": r.votes.upvotes,
        "downvotes": r.votes.downvotes,
        "hasUpvoted": r.votes.has_upvoted,
        "hasDownvoted": r.votes.has_downvoted,
        "answerCount": r.answer_count,
        "answers": r.answers.iter().map(serialize_reply).collect::<Vec<_>>(),
        "isBlocked": r.is_blocked,
        "playTimeInSeconds": r.play_time_in_seconds,
        "user": {
            "id": r.user.id,
            "displayName": r.user.display_name,
            "profileImageUrl": r.user.profile_image_url,
        },
        "translations": translations,
        "detectedLanguage": r.detected_language,
    })
}

fn game_reviews(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let skip = params.get("skip").and_then(Value::as_u64).unwrap_or(0) as usize;
    let sort_by = str_param(params, "sortBy").unwrap_or("newest");
    let page = hydra_core::reviews::fetch_reviews(&rt.api, shop, &object_id, skip, sort_by, None)
        .map_err(|e| e.to_string())?;
    let has_reviewed = if rt.api.is_logged_in() {
        hydra_core::reviews::has_reviewed(&rt.api, shop, &object_id, None).unwrap_or(false)
    } else {
        false
    };
    Ok(json!({
        "reviews": page.reviews.iter().map(serialize_review).collect::<Vec<_>>(),
        "totalCount": page.total_count,
        "hasReviewed": has_reviewed,
    }))
}

fn game_review_vote(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let review_id = req_str(params, "reviewId")?;
    let up = params.get("up").and_then(Value::as_bool).unwrap_or(true);
    hydra_core::reviews::vote_review(&rt.api, shop, &object_id, &review_id, up)
        .map_err(|e| e.to_string())
}

fn game_review_submit(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let text = req_str(params, "text")?;
    let score = params.get("score").and_then(Value::as_i64).unwrap_or(5).clamp(1, 5);
    let escaped = text
        .replace('&', "&amp;")
        .replace('<', "&lt;")
        .replace('>', "&gt;")
        .replace('\n', "<br>");
    let html = format!("<p>{escaped}</p>");
    hydra_core::reviews::submit_review(&rt.api, shop, &object_id, &html, score, None)
        .map_err(|e| e.to_string())
}

fn game_review_delete(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let review_id = req_str(params, "reviewId")?;
    hydra_core::reviews::delete_review(&rt.api, shop, &object_id, &review_id)
        .map_err(|e| e.to_string())
}

fn game_review_replies(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let review_id = req_str(params, "reviewId")?;
    let skip = params.get("skip").and_then(Value::as_u64).unwrap_or(0) as usize;
    let page = hydra_core::reviews::fetch_replies(&rt.api, shop, &object_id, &review_id, skip)
        .map_err(|e| e.to_string())?;
    Ok(json!({
        "answers": page.answers.iter().map(serialize_reply).collect::<Vec<_>>(),
        "totalCount": page.total_count,
    }))
}

fn game_repacks(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let key = library_actions::game_key(shop, &object_id);
    let raw = download_sources::downloads(&rt.db, shop, &object_id);
    let prefs: Value = rt.db.get(keys::USER_PREFERENCES).unwrap_or_else(|| json!({}));
    let preferred_dl = prefs
        .get("preferredDownloader")
        .and_then(Value::as_i64)
        .and_then(Downloader::from_i64);
    let disabled_sources: std::collections::HashSet<String> = prefs
        .get("disabledDownloadSources")
        .and_then(Value::as_array)
        .map(|a| {
            a.iter()
                .filter_map(|v| v.as_str().map(str::to_string))
                .collect()
        })
        .unwrap_or_default();
    let since_ms = rt
        .db
        .get_utf8(keys::DOWNLOAD_SOURCES_SINCE_VALUE)
        .and_then(|s| hydra_core::library::parse_iso_millis(&s));
    let last_uri = rt
        .db
        .get_in::<Value>(keys::DOWNLOADS, &key)
        .and_then(|d| d.get("uri").and_then(Value::as_str).map(str::to_string))
        .filter(|s| !s.is_empty());

    let has_token = |k: &str| {
        prefs
            .get(k)
            .and_then(Value::as_str)
            .is_some_and(|s| !s.is_empty())
    };
    let is_debrid = |d: Downloader| {
        matches!(
            d,
            Downloader::TorBox
                | Downloader::RealDebrid
                | Downloader::AllDebrid
                | Downloader::Premiumize
        )
    };
    let is_linked = |d: Downloader| match d {
        Downloader::TorBox => has_token("torBoxApiToken"),
        Downloader::RealDebrid => has_token("realDebridApiToken"),
        Downloader::AllDebrid => has_token("allDebridApiToken"),
        Downloader::Premiumize => has_token("premiumizeApiToken"),
        _ => false,
    };

    let enriched: Vec<Value> = raw
        .into_iter()
        .filter(|item| {
            let sid = item
                .get("downloadSourceId")
                .and_then(Value::as_str)
                .unwrap_or("");
            sid.is_empty() || !disabled_sources.contains(sid)
        })
        .map(|mut item| {
            let Some(map) = item.as_object() else {
                return item;
            };
            let unavailable: std::collections::HashSet<String> = map
                .get("unavailableUris")
                .and_then(Value::as_array)
                .map(|a| {
                    a.iter()
                        .filter_map(|v| v.as_str().map(str::to_string))
                        .collect()
                })
                .unwrap_or_default();
            let mut all_uris: Vec<String> = map
                .get("uris")
                .and_then(Value::as_array)
                .map(|a| {
                    a.iter()
                        .filter_map(|v| v.as_str().map(str::to_string))
                        .filter(|u| !unavailable.contains(u))
                        .collect()
                })
                .unwrap_or_default();
            let groups: Vec<Vec<String>> = map
                .get("uriGroups")
                .and_then(Value::as_array)
                .map(|gs| {
                    gs.iter()
                        .filter_map(Value::as_array)
                        .map(|g| {
                            g.iter()
                                .filter_map(|v| v.as_str().map(str::to_string))
                                .filter(|u| !unavailable.contains(u))
                                .collect::<Vec<_>>()
                        })
                        .filter(|g| !g.is_empty())
                        .collect()
                })
                .unwrap_or_default();
            for g in &groups {
                if let Some(first) = g.first() {
                    let first_dls = repacks::downloaders_for_uri(first);
                    let valid_group = first_dls.iter().any(|d| {
                        g.iter()
                            .all(|u| repacks::downloaders_for_uri(u).contains(d))
                    });
                    if valid_group && !all_uris.contains(first) {
                        all_uris.push(first.clone());
                    }
                }
            }
            let uri_refs: Vec<&str> = all_uris.iter().map(String::as_str).collect();
            // Hide Hydra (Nimbus) & Epic since they are unavailable in standalone Android build.
            let mut found: Vec<Downloader> = repacks::downloaders_for_uris(uri_refs)
                .into_iter()
                .filter(|d| !matches!(d, Downloader::Hydra | Downloader::Epic))
                .collect();
            // Preferred downloader (when available) first, then linked Debrid, Torrent, hosters, unlinked Debrid.
            found.sort_by_key(|d| {
                let configured = !is_debrid(*d) || is_linked(*d);
                if Some(*d) == preferred_dl && configured {
                    0
                } else if is_linked(*d) {
                    1
                } else if *d == Downloader::Torrent {
                    2
                } else if !is_debrid(*d) {
                    3
                } else {
                    4
                }
            });
            let downloaders: Vec<Value> = found
                .into_iter()
                .filter_map(|d| {
                    let uri = repacks::uri_for(map, d).or_else(|| {
                        groups
                            .iter()
                            .find(|g| {
                                g.first()
                                    .is_some_and(|u| repacks::downloaders_for_uri(u).contains(&d))
                            })
                            .and_then(|g| g.first().cloned())
                    })?;
                    let parts: Option<Vec<String>> = groups
                        .iter()
                        .find(|g| g.first().map(String::as_str) == Some(uri.as_str()))
                        .cloned();
                    let debrid = is_debrid(d);
                    let linked = is_linked(d);
                    let available = !debrid || linked;
                    let not_configured = debrid && !linked;
                    Some(json!({
                        "id": d as i64,
                        "name": d.name(),
                        "uri": uri,
                        "parts": parts,
                        "linked": linked,
                        "available": available,
                        "notConfigured": not_configured,
                    }))
                })
                .collect();

            let title_str = map
                .get("title")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string();
            let src_name = map
                .get("downloadSourceName")
                .or_else(|| map.get("sourceName"))
                .or_else(|| map.get("repacker"))
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string();
            let upload_date = map
                .get("uploadDate")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string();
            let file_size_str = map
                .get("fileSize")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string();
            let file_size_bytes = repacks::parse_bytes(&file_size_str).unwrap_or(0);
            let avail = repacks::availability(map);
            let repack_id = map
                .get("id")
                .map(|v| v.as_str().map(str::to_string).unwrap_or_else(|| v.to_string()))
                .unwrap_or_else(|| format!("{title_str}|{upload_date}"));
            let source_id = map
                .get("downloadSourceId")
                .map(|v| v.as_str().map(str::to_string).unwrap_or_else(|| v.to_string()))
                .unwrap_or_default();
            let is_new = since_ms
                .zip(
                    map.get("createdAt")
                        .and_then(Value::as_str)
                        .and_then(hydra_core::library::parse_iso_millis),
                )
                .is_some_and(|(since, created)| created > since);
            let is_last = last_uri.as_deref().is_some_and(|lu| {
                all_uris.iter().any(|u| u == lu || u.contains(lu))
            });
            let hay = format!("{} {}", title_str.to_lowercase(), src_name.to_lowercase());
            let repack_kind = if [
                "fitgirl", "dodi", "elamigos", "repack", "kaos", "xatab", "chovka", "rg ",
            ]
            .iter()
            .any(|k| hay.contains(k))
            {
                "repack"
            } else if [
                "portable",
                "steamrip",
                "pre-installed",
                "preinstalled",
                "gog",
            ]
            .iter()
            .any(|k| hay.contains(k))
            {
                "portable"
            } else {
                "unknown"
            };

            if let Some(obj) = item.as_object_mut() {
                obj.insert("id".into(), json!(repack_id));
                obj.insert("downloadSourceId".into(), json!(source_id));
                obj.insert("availability".into(), json!(avail));
                obj.insert("isNew".into(), json!(is_new));
                obj.insert("isLastDownloaded".into(), json!(is_last));
                obj.insert("fileSizeBytes".into(), json!(file_size_bytes));
                obj.insert("repackKind".into(), json!(repack_kind));
                obj.insert("downloaders".into(), json!(downloaders));
            }
            item
        })
        .collect();
    Ok(json!(enriched))
}

fn sources_add(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let raw_url = req_str(params, "url")?;
    let url = if raw_url.trim().starts_with('/') {
        url::Url::from_file_path(raw_url.trim())
            .map(|u| u.to_string())
            .unwrap_or(raw_url)
    } else {
        raw_url
    };
    download_sources::add(&rt.db, &rt.api, &url).map_err(|e| match e {
        download_sources::AddError::AlreadyAdded => "source_already_added".to_string(),
        download_sources::AddError::Failed(msg) => msg,
    })?;
    rt.push_event(json!({ "type": "sourcesUpdated" }));
    Ok(json!(download_sources::stored(&rt.db)))
}

fn sources_remove(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let id = req_str(params, "id")?;
    download_sources::remove(&rt.db, Some(&id)).map_err(|e| e.to_string())?;
    rt.push_event(json!({ "type": "sourcesUpdated" }));
    Ok(json!(download_sources::stored(&rt.db)))
}

fn sources_remove_all(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    download_sources::remove(&rt.db, None).map_err(|e| e.to_string())?;
    rt.push_event(json!({ "type": "sourcesUpdated" }));
    Ok(json!([]))
}

fn sources_sync(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    let rt_weak = Arc::downgrade(rt);
    download_sources::sync(&rt.db, &rt.api, &|id| {
        if let Some(rt) = rt_weak.upgrade() {
            rt.push_event(json!({ "type": "sourceSynced", "id": id }));
        }
    })?;
    let _ = download_sources::new_options::check(&rt.db);
    let sources = download_sources::stored(&rt.db);
    rt.push_event(json!({ "type": "sourcesUpdated" }));
    Ok(json!(sources))
}

fn sources_sync_one(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let id = req_str(params, "id")?;
    let rt_weak = Arc::downgrade(rt);
    download_sources::sync_one(&rt.db, &rt.api, &id, &|done_id| {
        if let Some(rt) = rt_weak.upgrade() {
            rt.push_event(json!({ "type": "sourceSynced", "id": done_id }));
        }
    })?;
    let _ = download_sources::new_options::add_sources(&rt.db, &[id]);
    let sources = download_sources::stored(&rt.db);
    rt.push_event(json!({ "type": "sourcesUpdated" }));
    Ok(json!(sources))
}

fn game_clear_new_options(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let key = library_actions::game_key(shop, &object_id);
    let _ = rt.db.update_in(keys::GAMES, &key, |g| {
        if let Some(obj) = g.as_object_mut() {
            obj.remove("newDownloadOptionsCount");
        }
    });
    Ok(json!({ "ok": true }))
}

fn trackers_refresh(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let url = str_param(params, "url")
        .map(str::to_string)
        .or_else(|| {
            rt.db
                .get::<Value>(keys::USER_PREFERENCES)
                .and_then(|p| p.get("globalTrackersUrl").and_then(Value::as_str).map(str::to_string))
        })
        .unwrap_or_default();
    if url.trim().is_empty() {
        return Err("missing_tracker_url".into());
    }
    let list = hydra_downloads::global_trackers::fetch_and_cache(&rt.db, url.trim())?;
    Ok(json!({ "count": list.len() }))
}

fn library_list(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    let games: Vec<Value> = rt.db.values(keys::GAMES).map_err(|e| e.to_string())?;
    let downloads = rt.downloads.downloads();
    let dl_map: std::collections::HashMap<String, Value> = downloads
        .into_iter()
        .filter(|d| d.get("status").and_then(Value::as_str) != Some("removed"))
        .filter_map(|d| {
            let shop = d.get("shop")?.as_str()?;
            let oid = d.get("objectId")?.as_str()?;
            Some((library_actions::game_key(shop, oid), Value::Object(d)))
        })
        .collect();
    let mut out = Vec::with_capacity(games.len());
    for mut g in games {
        if g.get("isDeleted").and_then(Value::as_bool) == Some(true) {
            continue;
        }
        if let (Some(shop), Some(oid)) = (
            g.get("shop").and_then(Value::as_str).map(str::to_string),
            g.get("objectId").and_then(Value::as_str).map(str::to_string),
        ) {
            let key = library_actions::game_key(&shop, &oid);
            let dl = dl_map.get(&key).cloned();
            let exe_path = g
                .get("executablePath")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
                .map(str::to_string);
            let (finished_step, installer_path) = dl
                .as_ref()
                .and_then(Value::as_object)
                .map(|d| compute_finished_step(d, exe_path.as_deref()))
                .unwrap_or_else(|| {
                    if exe_path.as_deref().is_some_and(|p| Path::new(p).is_file()) {
                        (Some("play".into()), None)
                    } else {
                        (None, None)
                    }
                });
            let folder_path = dl
                .as_ref()
                .and_then(|d| {
                    let base = d.get("downloadPath").and_then(Value::as_str)?;
                    let folder = d.get("folderName").and_then(Value::as_str)?;
                    if folder.is_empty() {
                        Some(base.to_string())
                    } else {
                        Some(Path::new(base).join(folder).to_string_lossy().into_owned())
                    }
                })
                .or_else(|| {
                    g.get("installedPath")
                        .and_then(Value::as_str)
                        .filter(|s| !s.is_empty())
                        .map(str::to_string)
                })
                .or_else(|| {
                    exe_path
                        .as_deref()
                        .and_then(|p| Path::new(p).parent())
                        .map(|p| p.to_string_lossy().into_owned())
                });
            if let Some(obj) = g.as_object_mut() {
                obj.insert("id".into(), json!(key));
                obj.insert("download".into(), dl.unwrap_or(Value::Null));
                if let Some(custom_cover) = obj
                    .get("customCoverImageUrl")
                    .and_then(Value::as_str)
                    .filter(|s| !s.is_empty())
                    .map(str::to_string)
                {
                    obj.insert("coverImageUrl".into(), json!(custom_cover));
                }
                if let Some(custom_icon) = obj
                    .get("customIconUrl")
                    .and_then(Value::as_str)
                    .filter(|s| !s.is_empty())
                    .map(str::to_string)
                {
                    obj.insert("iconUrl".into(), json!(custom_icon));
                }
                if let Some(ep) = exe_path {
                    obj.insert("executablePath".into(), json!(ep));
                }
                if let Some(fs_step) = finished_step {
                    obj.insert("finishedStep".into(), json!(fs_step));
                }
                if let Some(ip) = installer_path {
                    obj.insert("installerPath".into(), json!(ip));
                }
                if let Some(fp) = folder_path {
                    obj.insert("installedPath".into(), json!(fp));
                }
            }
        }
        out.push(g);
    }
    Ok(json!(out))
}

fn library_add(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let title = req_str(params, "title")?;
    let icon_url = str_param(params, "iconUrl");
    let cover_url = str_param(params, "coverImageUrl");
    let hero_url = str_param(params, "libraryHeroImageUrl");

    let key = library_actions::game_key(shop, &object_id);
    if rt.db.get_in::<Value>(keys::GAMES, &key).is_none() {
        let mut game = Map::new();
        game.insert("objectId".into(), json!(object_id));
        game.insert("shop".into(), json!(shop));
        game.insert("title".into(), json!(title));
        game.insert("playTimeInMilliseconds".into(), json!(0));
        game.insert("isDeleted".into(), json!(false));
        game.insert("favorite".into(), json!(false));
        game.insert("createdAt".into(), json!(library_actions::now_iso()));
        if let Some(u) = icon_url {
            game.insert("iconUrl".into(), json!(u));
        }
        if let Some(u) = cover_url {
            game.insert("coverImageUrl".into(), json!(u));
            game.insert("libraryImageUrl".into(), json!(u));
        }
        if let Some(u) = hero_url {
            game.insert("libraryHeroImageUrl".into(), json!(u));
        }
        rt.db
            .put_in(keys::GAMES, &key, &Value::Object(game))
            .map_err(|e| e.to_string())?;
    }
    Ok(json!({ "ok": true, "id": key }))
}

fn library_remove(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let delete_files = params
        .get("deleteFiles")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let key = library_actions::game_key(shop, &object_id);
    // Cancel active/seeding transfers before touching disk.
    rt.downloads.pause_game_seed(shop, &object_id);
    let _ = rt.downloads.cancel_by_id(shop, &object_id);
    if delete_files {
        let _ = hydra_downloads::removal::delete_game_folder(&rt.db, &key, true);
    } else {
        let all = rt.downloads.downloads();
        let _ = hydra_downloads::layout::remove(&rt.db, &key, &all);
    }
    rt.db
        .delete_in(keys::GAMES, &key)
        .map_err(|e| e.to_string())?;
    rt.db.delete_in(keys::DOWNLOADS, &key).ok();
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({ "ok": true }))
}

fn library_toggle_favorite(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let key = library_actions::game_key(shop, &object_id);
    let mut new_val = false;
    rt.db
        .update_in(keys::GAMES, &key, |g| {
            let cur = g.get("favorite").and_then(Value::as_bool).unwrap_or(false);
            new_val = !cur;
            if let Some(obj) = g.as_object_mut() {
                obj.insert("favorite".into(), json!(new_val));
            }
        })
        .map_err(|e| e.to_string())?;
    Ok(json!({ "favorite": new_val }))
}

fn library_toggle_conceal(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let key = library_actions::game_key(shop, &object_id);
    let mut new_val = false;
    rt.db
        .update_in(keys::GAMES, &key, |g| {
            let cur = g.get("isConcealed").and_then(Value::as_bool).unwrap_or(false);
            new_val = !cur;
            if let Some(obj) = g.as_object_mut() {
                obj.insert("isConcealed".into(), json!(new_val));
            }
        })
        .map_err(|e| e.to_string())?;
    Ok(json!({ "isConcealed": new_val }))
}

fn library_add_custom(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let title = req_str(params, "title")?;
    let exe_path = req_str(params, "executablePath")?;
    let cover_url = str_param(params, "coverImageUrl");
    let object_id = uuid::Uuid::new_v4().simple().to_string();
    let shop = "custom";
    let key = library_actions::game_key(shop, &object_id);
    let installed_path = Path::new(&exe_path)
        .parent()
        .map(|p| p.to_string_lossy().into_owned())
        .unwrap_or_default();

    let mut game = Map::new();
    game.insert("objectId".into(), json!(object_id));
    game.insert("shop".into(), json!(shop));
    game.insert("title".into(), json!(title));
    game.insert("executablePath".into(), json!(exe_path));
    if !installed_path.is_empty() {
        game.insert("installedPath".into(), json!(installed_path));
    }
    if let Some(u) = cover_url {
        game.insert("coverImageUrl".into(), json!(u));
        game.insert("libraryImageUrl".into(), json!(u));
        game.insert("customCoverImageUrl".into(), json!(u));
    }
    game.insert("playTimeInMilliseconds".into(), json!(0));
    game.insert("isDeleted".into(), json!(false));
    game.insert("isConcealed".into(), json!(false));
    game.insert("favorite".into(), json!(false));
    game.insert("createdAt".into(), json!(library_actions::now_iso()));
    rt.db
        .put_in(keys::GAMES, &key, &Value::Object(game))
        .map_err(|e| e.to_string())?;
    Ok(json!({ "ok": true, "id": key, "objectId": object_id }))
}

fn clean_folder_query(name: &str) -> String {
    let mut s = name.to_string();
    for marker in ["[FitGirl", "[DODI", "(FitGirl", "(DODI", "Repack", "v1.", "v0.", "Build "] {
        if let Some(idx) = s.to_lowercase().find(&marker.to_lowercase()) {
            s.truncate(idx);
        }
    }
    s.replace(['_', '.', '-'], " ")
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

fn library_scan_installed_games(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let prefs: Value = rt.db.get(keys::USER_PREFERENCES).unwrap_or_else(|| json!({}));
    let mut scan_roots: Vec<PathBuf> = params
        .get("paths")
        .and_then(Value::as_array)
        .map(|a| {
            a.iter()
                .filter_map(|v| v.as_str().filter(|s| !s.is_empty()).map(PathBuf::from))
                .collect()
        })
        .unwrap_or_default();
    if scan_roots.is_empty() {
        for k in ["installPath", "downloadsPath"] {
            if let Some(p) = prefs.get(k).and_then(Value::as_str).filter(|s| !s.is_empty()) {
                let pb = PathBuf::from(p);
                if !scan_roots.contains(&pb) {
                    scan_roots.push(pb);
                }
            }
        }
        if scan_roots.is_empty() {
            scan_roots.push(rt.default_download_dir.clone());
        }
    }

    // Collect already-bound paths & folders so we don't duplicate existing library games
    let existing_games: Vec<Value> = rt.db.values(keys::GAMES).unwrap_or_default();
    let mut known_paths: std::collections::HashSet<String> = std::collections::HashSet::new();
    for g in &existing_games {
        if g.get("isDeleted").and_then(Value::as_bool) == Some(true) {
            continue;
        }
        for k in ["executablePath", "installedPath"] {
            if let Some(p) = g.get(k).and_then(Value::as_str).filter(|s| !s.is_empty()) {
                known_paths.insert(p.to_lowercase());
                if let Some(parent) = Path::new(p).parent() {
                    known_paths.insert(parent.to_string_lossy().to_lowercase());
                }
            }
        }
    }
    for d in rt.downloads.downloads() {
        if d.get("status").and_then(Value::as_str) == Some("removed") {
            continue;
        }
        if let (Some(base), Some(folder)) = (
            d.get("downloadPath").and_then(Value::as_str),
            d.get("folderName").and_then(Value::as_str),
        ) {
            if !folder.is_empty() {
                known_paths.insert(Path::new(base).join(folder).to_string_lossy().to_lowercase());
            }
        }
    }

    let mut candidates = Vec::new();
    let mut visited_dirs: std::collections::HashSet<String> = std::collections::HashSet::new();

    for root in scan_roots {
        let Ok(entries) = std::fs::read_dir(&root) else { continue };
        for entry in entries.flatten() {
            let Ok(ft) = entry.file_type() else { continue };
            if !ft.is_dir() {
                continue;
            }
            let dir_path = entry.path();
            let dir_str = dir_path.to_string_lossy().into_owned();
            let dir_lower = dir_str.to_lowercase();
            if !visited_dirs.insert(dir_lower.clone()) || known_paths.contains(&dir_lower) {
                continue;
            }
            let folder_name = entry.file_name().to_string_lossy().into_owned();
            if folder_name.starts_with('.') || folder_name.eq_ignore_ascii_case("HydraRepacks") {
                continue;
            }
            let exes = scan_exes_in_dir(&dir_path, true);
            let Some(best_exe) = exes.first() else { continue };
            let exe_abs = best_exe
                .get("absolutePath")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string();
            if exe_abs.is_empty() || known_paths.contains(&exe_abs.to_lowercase()) {
                continue;
            }
            let (folder_bytes, _) = folder_stats(&dir_path);
            let query = clean_folder_query(&folder_name);
            let mut matched_shop = "custom".to_string();
            let mut matched_id = String::new();
            let mut matched_title = if query.is_empty() { folder_name.clone() } else { query.clone() };
            let mut cover_url: Option<String> = None;

            if query.len() >= 2 {
                let body = json!({
                    "title": query,
                    "sortBy": "popularity",
                    "sortOrder": "desc",
                    "tags": [],
                    "publishers": [],
                    "genres": [],
                    "developers": [],
                    "protondbSupportBadges": [],
                    "deckCompatibility": [],
                    "take": 5,
                    "skip": 0,
                });
                if let Ok(resp) = rt.api.post("/catalogue/search", &body, ApiOptions::public()) {
                    if let Some(first) = resp.get("edges").and_then(Value::as_array).and_then(|a| a.first()) {
                        if let (Some(sh), Some(oid), Some(t)) = (
                            first.get("shop").and_then(Value::as_str),
                            first.get("objectId").and_then(Value::as_str),
                            first.get("title").and_then(Value::as_str),
                        ) {
                            matched_shop = sh.to_string();
                            matched_id = oid.to_string();
                            matched_title = t.to_string();
                            cover_url = first
                                .get("libraryImageUrl")
                                .or_else(|| first.get("coverImageUrl"))
                                .and_then(Value::as_str)
                                .map(str::to_string);
                        }
                    }
                }
            }

            candidates.push(json!({
                "folderPath": dir_str,
                "folderName": folder_name,
                "executablePath": exe_abs,
                "sizeBytes": folder_bytes,
                "matchedShop": matched_shop,
                "matchedObjectId": matched_id,
                "matchedTitle": matched_title,
                "coverImageUrl": cover_url,
            }));
            if candidates.len() >= 30 {
                break;
            }
        }
    }

    Ok(json!(candidates))
}

fn library_import_scanned(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let items = params
        .get("items")
        .and_then(Value::as_array)
        .cloned()
        .unwrap_or_default();
    let mut imported = 0u64;
    for item in items {
        let exe = item
            .get("executablePath")
            .and_then(Value::as_str)
            .unwrap_or_default();
        let title = item
            .get("matchedTitle")
            .or_else(|| item.get("folderName"))
            .and_then(Value::as_str)
            .unwrap_or_default();
        if exe.is_empty() || title.is_empty() {
            continue;
        }
        let shop = item
            .get("matchedShop")
            .and_then(Value::as_str)
            .filter(|s| !s.is_empty())
            .unwrap_or("custom");
        let oid = item
            .get("matchedObjectId")
            .and_then(Value::as_str)
            .filter(|s| !s.is_empty())
            .map(str::to_string)
            .unwrap_or_else(|| uuid::Uuid::new_v4().simple().to_string());
        let final_shop = if item
            .get("matchedObjectId")
            .and_then(Value::as_str)
            .is_some_and(|s| !s.is_empty())
        {
            shop
        } else {
            "custom"
        };
        let key = library_actions::game_key(final_shop, &oid);
        let folder = item
            .get("folderPath")
            .and_then(Value::as_str)
            .filter(|s| !s.is_empty())
            .map(str::to_string)
            .or_else(|| Path::new(exe).parent().map(|p| p.to_string_lossy().into_owned()));
        let cover = item.get("coverImageUrl").and_then(Value::as_str);

        if rt.db.get_in::<Value>(keys::GAMES, &key).is_some() {
            let _ = rt.db.update_in(keys::GAMES, &key, |g| {
                if let Some(obj) = g.as_object_mut() {
                    obj.insert("executablePath".into(), json!(exe));
                    if let Some(ref fp) = folder {
                        obj.insert("installedPath".into(), json!(fp));
                    }
                }
            });
        } else {
            let mut game = Map::new();
            game.insert("objectId".into(), json!(oid));
            game.insert("shop".into(), json!(final_shop));
            game.insert("title".into(), json!(title));
            game.insert("executablePath".into(), json!(exe));
            if let Some(fp) = folder {
                game.insert("installedPath".into(), json!(fp));
            }
            if let Some(c) = cover {
                game.insert("coverImageUrl".into(), json!(c));
                game.insert("libraryImageUrl".into(), json!(c));
            }
            game.insert("playTimeInMilliseconds".into(), json!(0));
            game.insert("isDeleted".into(), json!(false));
            game.insert("isConcealed".into(), json!(false));
            game.insert("favorite".into(), json!(false));
            game.insert("createdAt".into(), json!(library_actions::now_iso()));
            let _ = rt.db.put_in(keys::GAMES, &key, &Value::Object(game));
        }
        imported += 1;
    }
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({ "imported": imported }))
}

const LOCAL_COLLECTIONS_KEY: &str = "localCollections";

fn load_collections(rt: &Arc<AppRuntime>) -> Vec<Value> {
    rt.db.get::<Vec<Value>>(LOCAL_COLLECTIONS_KEY).unwrap_or_default()
}

fn save_collections(rt: &Arc<AppRuntime>, list: &[Value]) -> Result<(), String> {
    rt.db
        .put(LOCAL_COLLECTIONS_KEY, &Value::Array(list.to_vec()))
        .map_err(|e| e.to_string())
}

fn collections_list(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    Ok(Value::Array(load_collections(rt)))
}

fn collections_create(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let name = req_str(params, "name")?.trim().to_string();
    if name.is_empty() {
        return Err("empty_collection_name".into());
    }
    let mut list = load_collections(rt);
    let id = uuid::Uuid::new_v4().simple().to_string();
    list.push(json!({
        "id": id,
        "name": name,
        "gameIds": [],
        "createdAt": library_actions::now_iso(),
    }));
    save_collections(rt, &list)?;
    Ok(Value::Array(list))
}

fn collections_rename(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let id = req_str(params, "id")?;
    let name = req_str(params, "name")?.trim().to_string();
    if name.is_empty() {
        return Err("empty_collection_name".into());
    }
    let mut list = load_collections(rt);
    for c in &mut list {
        if c.get("id").and_then(Value::as_str) == Some(id.as_str()) {
            if let Some(obj) = c.as_object_mut() {
                obj.insert("name".into(), json!(name));
            }
        }
    }
    save_collections(rt, &list)?;
    Ok(Value::Array(list))
}

fn collections_delete(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let id = req_str(params, "id")?;
    let mut list = load_collections(rt);
    list.retain(|c| c.get("id").and_then(Value::as_str) != Some(id.as_str()));
    save_collections(rt, &list)?;
    Ok(Value::Array(list))
}

fn collections_toggle_game(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let cid = req_str(params, "collectionId")?;
    let game_key = req_str(params, "gameKey")?;
    let mut list = load_collections(rt);
    for c in &mut list {
        if c.get("id").and_then(Value::as_str) == Some(cid.as_str()) {
            if let Some(obj) = c.as_object_mut() {
                let mut ids: Vec<String> = obj
                    .get("gameIds")
                    .and_then(Value::as_array)
                    .map(|a| {
                        a.iter()
                            .filter_map(|v| v.as_str().map(str::to_string))
                            .collect()
                    })
                    .unwrap_or_default();
                if let Some(pos) = ids.iter().position(|x| x == &game_key) {
                    ids.remove(pos);
                } else {
                    ids.push(game_key.clone());
                }
                obj.insert("gameIds".into(), json!(ids));
            }
        }
    }
    save_collections(rt, &list)?;
    Ok(Value::Array(list))
}

fn game_rename(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let title = req_str(params, "title")?.trim().to_string();
    if title.is_empty() {
        return Err("empty_title".into());
    }
    let key = library_actions::game_key(shop, &object_id);
    rt.db
        .update_in(keys::GAMES, &key, |g| {
            if let Some(obj) = g.as_object_mut() {
                obj.insert("title".into(), json!(title));
            }
        })
        .map_err(|e| e.to_string())?;
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({ "ok": true, "title": title }))
}

fn game_set_playtime(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let ms = params
        .get("playTimeMs")
        .and_then(Value::as_u64)
        .unwrap_or(0);
    let key = library_actions::game_key(shop, &object_id);
    rt.db
        .update_in(keys::GAMES, &key, |g| {
            if let Some(obj) = g.as_object_mut() {
                obj.insert("playTimeInMilliseconds".into(), json!(ms));
            }
        })
        .map_err(|e| e.to_string())?;
    Ok(json!({ "ok": true, "playTimeInMilliseconds": ms }))
}

fn game_record_launch(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let delta_ms = params.get("deltaMs").and_then(Value::as_u64).unwrap_or(0);
    let key = library_actions::game_key(shop, &object_id);
    let now = library_actions::now_iso();
    let _ = rt.db.update_in(keys::GAMES, &key, |g| {
        if let Some(obj) = g.as_object_mut() {
            obj.insert("lastTimePlayed".into(), json!(now));
            if delta_ms > 0 {
                let cur = obj
                    .get("playTimeInMilliseconds")
                    .and_then(Value::as_u64)
                    .unwrap_or(0);
                obj.insert("playTimeInMilliseconds".into(), json!(cur.saturating_add(delta_ms)));
            }
        }
    });
    Ok(json!({ "ok": true }))
}

fn game_artwork_search(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let asset_type = str_param(params, "assetType").unwrap_or("grid");
    let page = params.get("page").and_then(Value::as_u64).unwrap_or(0) as usize;
    let res = hydra_core::artwork::fetch_page(&rt.api, shop, &object_id, asset_type, page)
        .map_err(|e| e.to_string())?;
    let items: Vec<Value> = res
        .items
        .into_iter()
        .map(|it| {
            json!({
                "id": it.id,
                "url": it.url,
                "thumb": it.thumb,
            })
        })
        .collect();
    Ok(json!({ "items": items, "hasMore": res.has_more }))
}

fn game_set_artwork(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let asset_type = str_param(params, "assetType").unwrap_or("grid");
    let url = params
        .get("url")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty());
    let key = library_actions::game_key(shop, &object_id);
    let (field, _) = hydra_core::artwork::manual_fields(asset_type);
    rt.db
        .update_in(keys::GAMES, &key, |g| {
            if let Some(obj) = g.as_object_mut() {
                if asset_type == "all" && url.is_none() {
                    for t in hydra_core::artwork::ASSET_TYPES {
                        let (f, _) = hydra_core::artwork::manual_fields(t);
                        obj.remove(f);
                    }
                } else if let Some(u) = url {
                    obj.insert(field.into(), json!(u));
                } else {
                    obj.remove(field);
                }
            }
        })
        .map_err(|e| e.to_string())?;
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({ "ok": true }))
}

fn copy_dir_recursive(src: &Path, dst: &Path) -> Result<u64, String> {
    std::fs::create_dir_all(dst).map_err(|e| format!("create_dir {}: {e}", dst.display()))?;
    let mut copied = 0u64;
    let entries = std::fs::read_dir(src).map_err(|e| format!("read_dir {}: {e}", src.display()))?;
    for entry in entries {
        let entry = entry.map_err(|e| e.to_string())?;
        let ft = entry.file_type().map_err(|e| e.to_string())?;
        let from = entry.path();
        let to = dst.join(entry.file_name());
        if ft.is_dir() {
            copied += copy_dir_recursive(&from, &to)?;
        } else if ft.is_file() {
            copied += std::fs::copy(&from, &to).map_err(|e| format!("copy {}: {e}", from.display()))?;
        }
    }
    Ok(copied)
}

fn game_transfer(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let dest_root_str = req_str(params, "destRoot")?;
    let dest_root = PathBuf::from(&dest_root_str);
    if !dest_root.exists() {
        std::fs::create_dir_all(&dest_root).map_err(|e| format!("dest_dir: {e}"))?;
    }
    let key = library_actions::game_key(shop, &object_id);
    let game = rt
        .db
        .get_in::<Value>(keys::GAMES, &key)
        .ok_or_else(|| "game_not_found".to_string())?;
    let dl = rt.db.get_in::<Value>(keys::DOWNLOADS, &key);
    let exe_path = game
        .get("executablePath")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .map(PathBuf::from);
    let src_dir = game
        .get("installedPath")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .map(PathBuf::from)
        .or_else(|| {
            dl.as_ref().and_then(|d| {
                let base = d.get("downloadPath").and_then(Value::as_str)?;
                let folder = d.get("folderName").and_then(Value::as_str)?;
                if folder.is_empty() { None } else { Some(Path::new(base).join(folder)) }
            })
        })
        .or_else(|| exe_path.as_deref().and_then(Path::parent).map(Path::to_path_buf))
        .ok_or_else(|| "source_folder_not_found".to_string())?;

    if !src_dir.is_dir() {
        return Err(format!("source_not_dir: {}", src_dir.display()));
    }
    let folder_name = src_dir
        .file_name()
        .and_then(|n| n.to_str())
        .ok_or_else(|| "invalid_folder_name".to_string())?
        .to_string();
    let dst_dir = dest_root.join(&folder_name);
    if src_dir == dst_dir {
        return Err("same_destination".to_string());
    }
    if dst_dir.starts_with(&src_dir) {
        return Err("dest_inside_source".to_string());
    }
    let (needed, _) = folder_stats(&src_dir);
    if let Some(usage) = disk_usage(&dest_root) {
        if usage.free < needed.saturating_add(256 * 1024 * 1024) {
            return Err("not_enough_disk_space".to_string());
        }
    }

    // Try fast atomic rename on same mount first, fallback to recursive copy + remove.
    let moved_bytes = if std::fs::rename(&src_dir, &dst_dir).is_ok() {
        needed
    } else {
        let bytes = copy_dir_recursive(&src_dir, &dst_dir)?;
        std::fs::remove_dir_all(&src_dir).map_err(|e| format!("cleanup_old: {e}"))?;
        bytes
    };

    let new_exe = exe_path.as_deref().and_then(|ep| {
        ep.strip_prefix(&src_dir)
            .ok()
            .map(|rel| dst_dir.join(rel).to_string_lossy().into_owned())
    });

    let _ = rt.db.update_in(keys::GAMES, &key, |g| {
        if let Some(obj) = g.as_object_mut() {
            obj.insert("installedPath".into(), json!(dst_dir.to_string_lossy()));
            if let Some(ref ne) = new_exe {
                obj.insert("executablePath".into(), json!(ne));
            }
        }
    });
    if dl.is_some() {
        let _ = rt.db.update_in(keys::DOWNLOADS, &key, |d| {
            if let Some(obj) = d.as_object_mut() {
                obj.insert("downloadPath".into(), json!(dest_root.to_string_lossy()));
                obj.insert("folderName".into(), json!(folder_name));
            }
        });
    }
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({
        "ok": true,
        "newPath": dst_dir.to_string_lossy(),
        "newExecutablePath": new_exe,
        "bytes": moved_bytes,
    }))
}

fn library_scan_executables(params: &Value) -> Result<Value, String> {
    let target = PathBuf::from(req_str(params, "path")?);
    if !target.exists() {
        return Ok(json!([]));
    }
    if target.is_file() {
        let file_name = target
            .file_name()
            .map(|n| n.to_string_lossy().into_owned())
            .unwrap_or_default();
        if file_name.to_ascii_lowercase().ends_with(".exe") {
            let size = target.metadata().map(|m| m.len()).unwrap_or(0);
            return Ok(json!([{
                "name": file_name,
                "relativePath": file_name,
                "absolutePath": target.to_string_lossy(),
                "sizeBytes": size,
                "recommended": true,
            }]));
        }
        return Ok(json!([]));
    }
    let mut found = Vec::new();
    let mut queue = std::collections::VecDeque::new();
    queue.push_back((target.clone(), 0usize));
    while let Some((dir, depth)) = queue.pop_front() {
        if depth > 4 || found.len() >= 100 {
            break;
        }
        let Ok(entries) = std::fs::read_dir(&dir) else {
            continue;
        };
        let mut subdirs = Vec::new();
        for entry in entries.flatten() {
            let Ok(ft) = entry.file_type() else {
                continue;
            };
            if ft.is_symlink() {
                continue;
            }
            let path = entry.path();
            let file_name = entry.file_name().to_string_lossy().into_owned();
            if ft.is_dir() {
                if !executables::is_redistributable_directory(&file_name) {
                    subdirs.push(path);
                }
                continue;
            }
            let lower = file_name.to_ascii_lowercase();
            if !lower.ends_with(".exe") {
                continue;
            }
            let rel = path
                .strip_prefix(&target)
                .unwrap_or(&path)
                .to_string_lossy()
                .into_owned();
            let size = entry.metadata().map(|m| m.len()).unwrap_or(0);
            let is_bad = lower.contains("unins")
                || lower.contains("crashhandler")
                || lower.contains("unitycrashhandler")
                || lower.contains("quicksfv")
                || executables::is_redistributable_path(&rel)
                || executables::is_third_party_installer_path(&rel);
            found.push(json!({
                "name": file_name,
                "relativePath": rel,
                "absolutePath": path.to_string_lossy(),
                "sizeBytes": size,
                "recommended": !is_bad,
            }));
            if found.len() >= 100 {
                break;
            }
        }
        for sub in subdirs {
            queue.push_back((sub, depth + 1));
        }
    }
    found.sort_by(|a, b| {
        let sa = a.get("recommended").and_then(Value::as_bool).unwrap_or(false);
        let sb = b.get("recommended").and_then(Value::as_bool).unwrap_or(false);
        sb.cmp(&sa).then_with(|| {
            let ba = a.get("sizeBytes").and_then(Value::as_u64).unwrap_or(0);
            let bb = b.get("sizeBytes").and_then(Value::as_u64).unwrap_or(0);
            bb.cmp(&ba)
        })
    });
    Ok(json!(found))
}

fn downloads_state(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    let layout = rt.downloads.layout();
    let prefs: Value = rt.db.get(keys::USER_PREFERENCES).unwrap_or_else(|| json!({}));
    let dl_path = prefs
        .get("downloadsPath")
        .and_then(Value::as_str)
        .filter(|s| !s.is_empty())
        .map(PathBuf::from)
        .unwrap_or_else(|| rt.default_download_dir.clone());
    let disk = disk_usage(&dl_path).map(|u| json!({ "totalBytes": u.total, "freeBytes": u.free }));
    let (active_progress, extractions, seeding) = if let Ok(live) = rt.live.lock() {
        (
            live.active_progress.clone(),
            live.extractions.clone(),
            live.seeding.clone(),
        )
    } else {
        (None, Default::default(), Vec::new())
    };

    let enrich = |d: hydra_downloads::layout::Download| -> Value {
        let mut obj = d;
        if let (Some(shop), Some(oid)) = (
            obj.get("shop").and_then(Value::as_str).map(str::to_string),
            obj.get("objectId").and_then(Value::as_str).map(str::to_string),
        ) {
            let key = library_actions::game_key(&shop, &oid);
            let mut exe_path: Option<String> = None;
            if let Some(game) = rt.db.get_in::<Value>(keys::GAMES, &key) {
                if let Some(t) = game.get("title") {
                    obj.entry("title".to_string()).or_insert_with(|| t.clone());
                }
                if let Some(c) = game.get("coverImageUrl").or_else(|| game.get("libraryImageUrl")) {
                    obj.insert("coverImageUrl".into(), c.clone());
                }
                exe_path = game
                    .get("executablePath")
                    .and_then(Value::as_str)
                    .filter(|s| !s.is_empty())
                    .map(str::to_string);
            }
            if let Some(&ep) = extractions.get(&key) {
                obj.insert("extracting".into(), json!(true));
                obj.insert("extractionProgress".into(), json!(ep));
            }
            if let Some(dl_name) = obj
                .get("downloader")
                .and_then(Value::as_i64)
                .and_then(Downloader::from_i64)
                .map(|dl| dl.name())
            {
                obj.insert("downloaderName".into(), json!(dl_name));
            }
            if let Some(ref ep) = exe_path {
                obj.insert("executablePath".into(), json!(ep));
            }
            let (finished_step, installer_path) =
                compute_finished_step(&obj, exe_path.as_deref());
            if let Some(fs_step) = finished_step {
                obj.insert("finishedStep".into(), json!(fs_step));
            }
            if let Some(ip) = installer_path {
                obj.insert("installerPath".into(), json!(ip));
            }
        }
        Value::Object(obj)
    };

    let all = rt.downloads.downloads();
    let active = all
        .iter()
        .find(|d| hydra_downloads::layout::is_active_like(d))
        .cloned()
        .map(enrich);
    let queue: Vec<Value> = hydra_downloads::layout::queued_in_order(&all, &layout)
        .into_iter()
        .map(enrich)
        .collect();
    let paused: Vec<Value> = hydra_downloads::layout::paused_in_order(&all, &layout)
        .into_iter()
        .map(enrich)
        .collect();
    let completed: Vec<Value> = all
        .into_iter()
        .filter(|d| {
            hydra_downloads::layout::is_completed_like(d)
                && !hydra_downloads::layout::is_active_like(d)
        })
        .map(enrich)
        .collect();

    Ok(json!({
        "active": active,
        "queue": queue,
        "paused": paused,
        "completed": completed,
        "seeding": seeding,
        "liveProgress": active_progress,
        "downloadsPath": dl_path.to_string_lossy(),
        "diskSpace": disk,
    }))
}

fn download_start(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam").to_string();
    let object_id = req_str(params, "objectId")?;
    let title = req_str(params, "title")?;
    let uri = req_str(params, "uri")?;
    let downloader_id = params
        .get("downloader")
        .and_then(Value::as_i64)
        .ok_or_else(|| "missing_param: downloader".to_string())?;
    let downloader =
        Downloader::from_i64(downloader_id).ok_or_else(|| "invalid_downloader".to_string())?;

    let prefs: Value = rt.db.get(keys::USER_PREFERENCES).unwrap_or_else(|| json!({}));
    let download_path = str_param(params, "downloadPath")
        .map(str::to_string)
        .or_else(|| {
            prefs
                .get("downloadsPath")
                .and_then(Value::as_str)
                .filter(|s| !s.is_empty())
                .map(str::to_string)
        })
        .unwrap_or_else(|| rt.default_download_dir.to_string_lossy().into_owned());

    let auto_extract = params
        .get("automaticallyExtract")
        .and_then(Value::as_bool)
        .or_else(|| prefs.get("extractFilesByDefault").and_then(Value::as_bool))
        .unwrap_or(true);
    let delete_archive = params
        .get("automaticallyDeleteArchiveFiles")
        .and_then(Value::as_bool)
        .or_else(|| {
            prefs
                .get("deleteArchiveFilesAfterExtractionByDefault")
                .and_then(Value::as_bool)
        })
        .unwrap_or(true);
    let parts = params.get("parts").and_then(Value::as_array).map(|a| {
        a.iter()
            .filter_map(|v| v.as_str().map(str::to_string))
            .collect::<Vec<_>>()
    });
    let file_indices = params
        .get("fileIndices")
        .and_then(Value::as_array)
        .map(|a| a.iter().filter_map(Value::as_i64).collect::<Vec<_>>());
    let selected_files_size = params.get("selectedFilesSize").and_then(Value::as_u64);
    let file_size = str_param(params, "fileSize").map(str::to_string);

    // Ensure game exists in library so Downloads & Library stay linked.
    let _ = library_add(
        rt,
        &json!({
            "shop": shop,
            "objectId": object_id,
            "title": title,
            "coverImageUrl": params.get("coverImageUrl").cloned().unwrap_or(Value::Null),
            "iconUrl": params.get("iconUrl").cloned().unwrap_or(Value::Null),
            "libraryHeroImageUrl": params.get("libraryHeroImageUrl").cloned().unwrap_or(Value::Null),
        }),
    );

    let payload = StartPayload {
        object_id,
        title,
        shop,
        download_path,
        downloader,
        uri,
        parts,
        automatically_extract: auto_extract,
        automatically_delete_archive_files: delete_archive,
        file_size,
        file_indices,
        selected_files_size,
    };

    let queue_only = params
        .get("queueOnly")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let source_name = str_param(params, "downloadSourceName").map(str::to_string);
    let key = library_actions::game_key(&payload.shop, &payload.object_id);
    if queue_only {
        rt.downloads.add_game_to_queue(payload)?;
    } else {
        rt.downloads.start_game_download(payload)?;
    }
    if let Some(sn) = source_name {
        let _ = rt.db.update_in(keys::DOWNLOADS, &key, |d| {
            if let Some(m) = d.as_object_mut() {
                m.insert("downloadSourceName".into(), json!(sn));
            }
        });
    }
    Ok(json!({ "ok": true, "queued": queue_only }))
}

fn download_pause(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let ok = rt.downloads.pause_by_id_confirmed(shop, &object_id, true);
    Ok(json!({ "ok": ok }))
}

fn download_resume(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    rt.downloads
        .resume_checked(shop, &object_id, "interruptActive", None)
        .map_err(|e| {
            let key = library_actions::game_key(shop, &object_id);
            let dl = rt
                .db
                .get_in::<Value>(keys::DOWNLOADS, &key)
                .and_then(|d| d.get("downloader").and_then(Value::as_i64))
                .and_then(Downloader::from_i64)
                .unwrap_or(Downloader::Torrent);
            hydra_downloads::errors::describe(&e, dl)
        })?;
    Ok(json!({ "ok": true }))
}

fn download_cancel(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let ok = rt.downloads.cancel_by_id(shop, &object_id);
    Ok(json!({ "ok": ok }))
}

fn download_remove(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let key = library_actions::game_key(shop, &object_id);
    rt.downloads.pause_game_seed(shop, &object_id);
    let _ = rt.downloads.cancel_by_id(shop, &object_id);
    let all = rt.downloads.downloads();
    let _ = hydra_downloads::layout::remove(&rt.db, &key, &all);
    rt.db.delete_in(keys::DOWNLOADS, &key).ok();
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({ "ok": true }))
}

fn download_debrid_files(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let uri = req_str(params, "uri")?;
    let downloader_id = params
        .get("downloader")
        .and_then(Value::as_i64)
        .unwrap_or(Downloader::Torrent as i64);
    let downloader =
        Downloader::from_i64(downloader_id).ok_or_else(|| "invalid_downloader".to_string())?;
    let files = match downloader {
        Downloader::Torrent => rt.downloads.torrent_files(&uri)?,
        Downloader::TorBox | Downloader::RealDebrid => rt.downloads.debrid_files(&uri, downloader)?,
        _ => return Err("file_selection_unavailable".to_string()),
    };
    Ok(json!({
        "name": files.name,
        "totalSize": files.total_size,
        "archiveOnly": files.archive_only,
        "files": files.files.into_iter().map(|f| json!({
            "index": f.index,
            "path": f.path,
            "size": f.size,
        })).collect::<Vec<_>>(),
    }))
}

fn download_check_hosters(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let urls: Vec<String> = params
        .get("urls")
        .and_then(Value::as_array)
        .map(|a| {
            a.iter()
                .filter_map(|v| v.as_str().map(str::to_string))
                .take(50)
                .collect()
        })
        .unwrap_or_default();
    if urls.is_empty() {
        return Ok(json!([]));
    }
    let response = rt
        .api
        .post(
            "/hosters/availability",
            &json!({ "urls": urls }),
            ApiOptions::public(),
        )
        .unwrap_or_else(|_| json!([]));
    Ok(response)
}

fn download_move_queue(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let dir = str_param(params, "direction").unwrap_or("up");
    let moved = rt.downloads.move_in_queue(shop, &object_id, dir == "up");
    if moved {
        rt.push_event(json!({ "type": "updated" }));
    }
    Ok(json!({ "ok": moved }))
}

fn now_ms() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn compute_finished_step(
    download: &hydra_downloads::layout::Download,
    executable_path: Option<&str>,
) -> (Option<String>, Option<String>) {
    let extracting = download
        .get("extracting")
        .and_then(Value::as_bool)
        .unwrap_or(false)
        || download.get("status").and_then(Value::as_str) == Some("extracting");
    if extracting {
        return (Some("extracting".into()), None);
    }
    if !hydra_downloads::layout::is_completed_like(download) {
        return (None, None);
    }
    if let Some(exe) = executable_path.filter(|s| !s.is_empty()) {
        if Path::new(exe).is_file() {
            return (Some("play".into()), None);
        }
    }
    let folder = download
        .get("folderName")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .to_lowercase();
    if folder.ends_with(".rar") || folder.contains(".part1.rar") {
        return (Some("extract_rar".into()), None);
    }
    if folder.ends_with(".zip") || folder.ends_with(".7z") {
        return (Some("extract".into()), None);
    }
    if let Some(inst) = hydra_downloads::installer::find_download_installer(Some(download)) {
        return (
            Some("install".into()),
            Some(inst.to_string_lossy().into_owned()),
        );
    }
    (Some("select_executable".into()), None)
}

fn folder_stats(dir: &Path) -> (u64, u32) {
    let mut bytes = 0u64;
    let mut bins = 0u32;
    let mut queue = std::collections::VecDeque::new();
    queue.push_back((dir.to_path_buf(), 0usize));
    while let Some((cur, depth)) = queue.pop_front() {
        if depth > 3 {
            continue;
        }
        let Ok(entries) = std::fs::read_dir(&cur) else {
            continue;
        };
        for entry in entries.flatten() {
            let Ok(ft) = entry.file_type() else {
                continue;
            };
            if ft.is_symlink() {
                continue;
            }
            let p = entry.path();
            if ft.is_dir() {
                queue.push_back((p, depth + 1));
            } else if ft.is_file() {
                bytes = bytes.saturating_add(entry.metadata().map(|m| m.len()).unwrap_or(0));
                let lower = entry.file_name().to_string_lossy().to_lowercase();
                if lower.ends_with(".bin") || lower.ends_with(".arc") || lower.ends_with(".doi") {
                    bins = bins.saturating_add(1);
                }
            }
        }
    }
    (bytes, bins)
}

fn scan_exes_in_dir(target: &Path, skip_installers: bool) -> Vec<Value> {
    let mut found = Vec::new();
    if !target.exists() {
        return found;
    }
    let mut queue = std::collections::VecDeque::new();
    queue.push_back((target.to_path_buf(), 0usize));
    while let Some((dir, depth)) = queue.pop_front() {
        if depth > 4 || found.len() >= 100 {
            break;
        }
        let Ok(entries) = std::fs::read_dir(&dir) else {
            continue;
        };
        let mut subdirs = Vec::new();
        for entry in entries.flatten() {
            let Ok(ft) = entry.file_type() else {
                continue;
            };
            if ft.is_symlink() {
                continue;
            }
            let path = entry.path();
            let file_name = entry.file_name().to_string_lossy().into_owned();
            if ft.is_dir() {
                if !executables::is_redistributable_directory(&file_name) {
                    subdirs.push(path);
                }
                continue;
            }
            let lower = file_name.to_ascii_lowercase();
            if !lower.ends_with(".exe") {
                continue;
            }
            if skip_installers
                && (lower == "setup.exe"
                    || lower.starts_with("setup")
                    || lower.starts_with("install")
                    || lower.starts_with("unins")
                    || lower.contains("quicksfv"))
            {
                continue;
            }
            let rel = path
                .strip_prefix(target)
                .unwrap_or(&path)
                .to_string_lossy()
                .into_owned();
            let size = entry.metadata().map(|m| m.len()).unwrap_or(0);
            let is_bad = lower.contains("unins")
                || lower.contains("crashhandler")
                || lower.contains("unitycrashhandler")
                || lower.contains("quicksfv")
                || executables::is_redistributable_path(&rel)
                || executables::is_third_party_installer_path(&rel);
            found.push(json!({
                "name": file_name,
                "relativePath": rel,
                "absolutePath": path.to_string_lossy(),
                "sizeBytes": size,
                "recommended": !is_bad,
            }));
            if found.len() >= 100 {
                break;
            }
        }
        for sub in subdirs {
            queue.push_back((sub, depth + 1));
        }
    }
    found.sort_by(|a, b| {
        let sa = a.get("recommended").and_then(Value::as_bool).unwrap_or(false);
        let sb = b.get("recommended").and_then(Value::as_bool).unwrap_or(false);
        sb.cmp(&sa).then_with(|| {
            let ba = a.get("sizeBytes").and_then(Value::as_u64).unwrap_or(0);
            let bb = b.get("sizeBytes").and_then(Value::as_u64).unwrap_or(0);
            bb.cmp(&ba)
        })
    });
    found
}

fn game_set_executable(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let exe_path = params
        .get("executablePath")
        .and_then(Value::as_str)
        .map(str::trim)
        .unwrap_or("");
    let key = library_actions::game_key(shop, &object_id);
    if rt.db.get_in::<Value>(keys::GAMES, &key).is_none() {
        let _ = library_add(
            rt,
            &json!({
                "shop": shop,
                "objectId": object_id,
                "title": str_param(params, "title").unwrap_or(&object_id),
            }),
        );
    }
    rt.db
        .update_in(keys::GAMES, &key, |g| {
            if let Some(obj) = g.as_object_mut() {
                if exe_path.is_empty() {
                    obj.remove("executablePath");
                } else {
                    obj.insert("executablePath".into(), json!(exe_path));
                }
            }
        })
        .map_err(|e| e.to_string())?;
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({
        "ok": true,
        "executablePath": if exe_path.is_empty() { Value::Null } else { json!(exe_path) },
    }))
}

fn game_installer_info(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let key = library_actions::game_key(shop, &object_id);
    let game = rt.db.get_in::<Value>(keys::GAMES, &key);
    let title = game
        .as_ref()
        .and_then(|g| g.get("title").and_then(Value::as_str))
        .unwrap_or(&object_id)
        .to_string();
    let exe_path = game
        .as_ref()
        .and_then(|g| g.get("executablePath").and_then(Value::as_str))
        .filter(|s| !s.is_empty())
        .map(str::to_string);
    let dl = hydra_downloads::layout::get(&rt.db, &key);
    let dl_folder = dl
        .as_ref()
        .and_then(hydra_downloads::installer::download_folder_path);
    let installer = hydra_downloads::installer::find_download_installer(dl.as_ref());
    let (finished_step, _) = dl
        .as_ref()
        .map(|d| compute_finished_step(d, exe_path.as_deref()))
        .unwrap_or((None, None));
    let (folder_size, bin_count) = dl_folder
        .as_deref()
        .filter(|p| p.is_dir())
        .map(folder_stats)
        .unwrap_or((0, 0));
    let dl_dir = dl
        .as_ref()
        .and_then(|d| d.get("downloadPath").and_then(Value::as_str))
        .filter(|s| !s.is_empty())
        .map(PathBuf::from)
        .unwrap_or_else(|| rt.default_download_dir.clone());
    let free_bytes = disk_usage(&dl_dir).map(|u| u.free).unwrap_or(0);
    let (installer_type, installer_kind, default_mode, has_md5, missing_parts) = dl_folder
        .as_deref()
        .map(|f| {
            let c = crate::verify::classify_installer(f, installer.as_deref(), &title);
            (c.label, c.kind, c.default_mode, c.has_md5, c.missing_parts)
        })
        .unwrap_or_else(|| ("Windows Installer".into(), "unknown", "guided", false, Vec::new()));
    let installer_launched = dl
        .as_ref()
        .and_then(|d| d.get("installerLaunched").and_then(Value::as_bool))
        .unwrap_or(false);
    let playable_exes = dl_folder
        .as_deref()
        .filter(|p| p.is_dir())
        .map(|p| scan_exes_in_dir(p, true))
        .unwrap_or_default();

    Ok(json!({
        "shop": shop,
        "objectId": object_id,
        "finishedStep": finished_step.unwrap_or_else(|| "select_executable".into()),
        "downloadFolder": dl_folder.map(|p| p.to_string_lossy().into_owned()),
        "installerPath": installer.map(|p| p.to_string_lossy().into_owned()),
        "installerType": installer_type,
        "installerKind": installer_kind,
        "defaultMode": default_mode,
        "hasMd5": has_md5,
        "missingParts": missing_parts,
        "executablePath": exe_path,
        "binCount": bin_count,
        "folderSizeBytes": folder_size,
        "freeBytes": free_bytes,
        "installerLaunched": installer_launched,
        "playableExes": playable_exes,
    }))
}

fn game_verify_repack(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let verify_md5 = params
        .get("verifyMd5")
        .and_then(Value::as_bool)
        .unwrap_or(true);
    let key = library_actions::game_key(shop, &object_id);
    let dl = hydra_downloads::layout::get(&rt.db, &key);
    let Some(dl_folder) = dl
        .as_ref()
        .and_then(hydra_downloads::installer::download_folder_path)
        .filter(|p| p.is_dir())
    else {
        return Err("download folder not found".into());
    };
    Ok(crate::verify::verify_repack_folder(&dl_folder, verify_md5))
}

fn game_scan_achievements(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    use hydra_core::achievement_files::{Folders, find_for_game, parse};
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let mut dirs = Vec::<PathBuf>::new();
    if let Some(arr) = params.get("prefixPaths").and_then(Value::as_array) {
        for p in arr.iter().filter_map(Value::as_str) {
            let pb = PathBuf::from(p);
            if pb.is_dir() {
                dirs.push(pb);
            }
        }
    }
    let game_folder = str_param(params, "gameFolder")
        .filter(|s| !s.is_empty())
        .map(PathBuf::from)
        .filter(|p| p.is_dir());

    let mut unlocked = std::collections::BTreeMap::<String, i64>::new();
    let mut scanned = 0usize;
    let mut files_found = 0usize;
    for prefix in &dirs {
        let user = Folders::wine_user(prefix, "steamuser");
        let folders = Folders::wine(prefix, &user);
        scanned += 1;
        for f in find_for_game(&object_id, &folders) {
            files_found += 1;
            for u in parse(&f.path, f.source) {
                unlocked.entry(u.name).or_insert(u.unlock_time);
            }
        }
    }
    if let Some(ref gf) = game_folder {
        scanned += 1;
        let folders = Folders {
            app_data: gf.clone(),
            local_app_data: gf.clone(),
            documents: gf.clone(),
            public_documents: gf.clone(),
            program_data: gf.clone(),
        };
        for f in find_for_game(&object_id, &folders) {
            files_found += 1;
            for u in parse(&f.path, f.source) {
                unlocked.entry(u.name).or_insert(u.unlock_time);
            }
        }
    }

    let key = library_actions::game_key(shop, &object_id);
    if !unlocked.is_empty() {
        let arr: Vec<Value> = unlocked
            .iter()
            .map(|(name, ts)| json!({ "name": name, "unlockTime": ts }))
            .collect();
        let _ = rt.db.update_in(keys::GAMES, &key, |g| {
            if let Some(obj) = g.as_object_mut() {
                obj.insert("localAchievementsCount".into(), json!(arr.len()));
                obj.insert("localUnlockedAchievements".into(), json!(arr));
            }
        });
    }

    Ok(json!({
        "ok": true,
        "scannedDirs": scanned,
        "filesFound": files_found,
        "unlockedCount": unlocked.len(),
    }))
}

fn ensure_staged_prefix_marker(prefix_dir: &Path) {
    let _ = std::fs::create_dir_all(prefix_dir.join("drive_c"));
    let _ = std::fs::create_dir_all(prefix_dir.join("dosdevices"));
    for reg in ["system.reg", "user.reg", "userdef.reg"] {
        let p = prefix_dir.join(reg);
        if !p.exists() {
            let _ = std::fs::write(p, "WINE REGISTRY Version 2\n");
        }
    }
}

fn cloud_save_overview(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let staged_prefix = str_param(params, "stagedPrefix")
        .filter(|s| !s.is_empty())
        .map(PathBuf::from);
    let key = library_actions::game_key(shop, &object_id);
    if let Some(ref pfx) = staged_prefix {
        ensure_staged_prefix_marker(pfx);
        let pfx_str = pfx.to_string_lossy().into_owned();
        let _ = rt.db.update_in(keys::GAMES, &key, |g| {
            if let Some(obj) = g.as_object_mut() {
                obj.insert("winePrefixPath".into(), json!(pfx_str));
            }
        });
    }
    let ctx = hydra_cloud_save::ctx::ctx();
    if !ctx.is_logged_in() {
        return Ok(json!({ "ok": false, "error": "not_logged_in" }));
    }
    if !ctx.has_active_subscription() {
        return Ok(json!({ "ok": false, "error": "no_subscription" }));
    }
    let game_id = hydra_cloud_save::model::GameId::new(shop, &object_id);
    match hydra_cloud_save::details::overview(&ctx, &game_id) {
        Ok(ov) => Ok(json!({
            "ok": true,
            "state": serde_json::to_value(ov.state).unwrap_or(Value::Null),
            "hasChanged": ov.has_changed,
            "localSizeBytes": ov.local_snapshot_summary.total_size_bytes,
            "updatedAt": ov.local_snapshot_summary.updated_at,
            "suggestedAction": serde_json::to_value(ov.suggested_action).unwrap_or(Value::Null),
            "discoveredVariants": ov.discovered_variant_count,
        })),
        Err(e) => Err(e.to_string()),
    }
}

fn cloud_save_sync(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let staged_prefix = str_param(params, "stagedPrefix")
        .filter(|s| !s.is_empty())
        .map(PathBuf::from);
    let key = library_actions::game_key(shop, &object_id);
    if let Some(ref pfx) = staged_prefix {
        ensure_staged_prefix_marker(pfx);
        let pfx_str = pfx.to_string_lossy().into_owned();
        let _ = rt.db.update_in(keys::GAMES, &key, |g| {
            if let Some(obj) = g.as_object_mut() {
                obj.insert("winePrefixPath".into(), json!(pfx_str));
            }
        });
    }
    let ctx = hydra_cloud_save::ctx::ctx();
    let game_id = hydra_cloud_save::model::GameId::new(shop, &object_id);
    let res = hydra_cloud_save::sync::sync_game(
        &ctx,
        &game_id,
        hydra_cloud_save::model::SyncTrigger::Manual,
        None,
        None,
        None,
    )
    .map_err(|e| e.to_string())?;
    Ok(json!({
        "ok": true,
        "state": serde_json::to_value(res.final_state).unwrap_or(Value::Null),
        "action": serde_json::to_value(res.action).unwrap_or(Value::Null),
    }))
}

fn game_mark_installer_launched(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let installer_path = str_param(params, "installerPath").map(str::to_string);
    let key = library_actions::game_key(shop, &object_id);
    let now = now_ms();
    let _ = rt.db.update_in(keys::DOWNLOADS, &key, |d| {
        if let Some(obj) = d.as_object_mut() {
            obj.insert("installerLaunched".into(), json!(true));
            obj.insert("installerStartedAt".into(), json!(now));
            if let Some(ip) = installer_path.as_deref() {
                obj.insert("installerPath".into(), json!(ip));
            }
        }
    });
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({ "ok": true, "startedAt": now }))
}

fn game_scan_installed(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let key = library_actions::game_key(shop, &object_id);
    let game = rt.db.get_in::<Value>(keys::GAMES, &key);
    let title = game
        .as_ref()
        .and_then(|g| g.get("title").and_then(Value::as_str))
        .unwrap_or(&object_id)
        .to_string();
    let dl = hydra_downloads::layout::get(&rt.db, &key);
    let dl_path = dl
        .as_ref()
        .and_then(|d| d.get("downloadPath").and_then(Value::as_str))
        .filter(|s| !s.is_empty())
        .map(str::to_string)
        .unwrap_or_else(|| rt.default_download_dir.to_string_lossy().into_owned());
    let repack_folder = dl
        .as_ref()
        .and_then(hydra_downloads::installer::download_folder_path);
    let started_at = dl
        .as_ref()
        .and_then(|d| d.get("installerStartedAt").and_then(Value::as_i64))
        .unwrap_or(0);

    let mut targets = hydra_downloads::installer::installer_target_directories(&dl_path, None);
    if let Some(install_path) = rt
        .db
        .get::<Value>(keys::USER_PREFERENCES)
        .and_then(|p| p.get("installPath").and_then(Value::as_str).map(str::to_string))
        .filter(|s| !s.trim().is_empty())
    {
        let ip = PathBuf::from(install_path.trim());
        if ip.is_dir() {
            targets.retain(|t| t != &ip);
            targets.insert(0, ip);
        }
    }
    let excluded: Vec<PathBuf> = repack_folder.iter().cloned().collect();
    let mut ranked_folders: Vec<(PathBuf, bool)> = Vec::new();
    let mut seen_folders = std::collections::HashSet::new();

    let snapshot_folders: std::collections::HashSet<String> = params
        .get("snapshotFolders")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(|s| s.to_string())
                .collect()
        })
        .unwrap_or_default();

    if !snapshot_folders.is_empty() {
        for dir in &targets {
            let Ok(entries) = std::fs::read_dir(dir) else {
                continue;
            };
            for entry in entries.flatten() {
                if !entry.file_type().is_ok_and(|t| t.is_dir()) {
                    continue;
                }
                let p = entry.path();
                if excluded.iter().any(|ex| ex == &p) {
                    continue;
                }
                let name = entry.file_name().to_string_lossy().into_owned();
                if !snapshot_folders.contains(&name) && seen_folders.insert(p.clone()) {
                    ranked_folders.push((p, true));
                }
            }
        }
    }

    if started_at > 0 {
        for f in hydra_downloads::installer::folders_changed_since(&targets, started_at, &excluded)
        {
            if seen_folders.insert(f.clone()) {
                ranked_folders.push((f, true));
            }
        }
    }

    const STOP_WORDS: &[&str] = &[
        "the", "and", "for", "with", "from", "into", "that", "this", "edition", "repack",
        "fitgirl", "dodi", "game", "del", "las", "los", "una", "por", "con",
    ];
    let tokens: Vec<String> = title
        .to_lowercase()
        .split(|c: char| !c.is_alphanumeric())
        .filter(|t| t.len() >= 3 && !STOP_WORDS.contains(t))
        .map(str::to_string)
        .collect();
    for dir in &targets {
        let Ok(entries) = std::fs::read_dir(dir) else {
            continue;
        };
        for entry in entries.flatten() {
            if !entry.file_type().is_ok_and(|t| t.is_dir()) {
                continue;
            }
            let p = entry.path();
            if excluded.iter().any(|ex| ex == &p) {
                continue;
            }
            let name = entry.file_name().to_string_lossy().to_lowercase();
            let match_count = tokens.iter().filter(|t| name.contains(t.as_str())).count();
            let needed = if tokens.len() >= 2 { 2 } else { 1 };
            if !tokens.is_empty() && match_count >= needed && seen_folders.insert(p.clone()) {
                ranked_folders.push((p, false));
            }
        }
    }

    let mut candidates: Vec<Value> = Vec::new();
    let mut seen_exes = std::collections::HashSet::new();
    let mut changed_recommended: Vec<(String, usize, u64)> = Vec::new();
    let mut title_recommended: Vec<(String, usize, u64)> = Vec::new();

    for (folder, is_changed) in &ranked_folders {
        for exe in scan_exes_in_dir(folder, true) {
            let abs = exe
                .get("absolutePath")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            if !abs.is_empty() && seen_exes.insert(abs.clone()) {
                if exe.get("recommended").and_then(Value::as_bool) == Some(true) {
                    let lower_name = exe
                        .get("name")
                        .and_then(Value::as_str)
                        .unwrap_or("")
                        .to_lowercase();
                    let tok_hits = tokens
                        .iter()
                        .filter(|t| lower_name.contains(t.as_str()))
                        .count();
                    let sz = exe.get("sizeBytes").and_then(Value::as_u64).unwrap_or(0);
                    if *is_changed {
                        changed_recommended.push((abs.clone(), tok_hits, sz));
                    } else {
                        title_recommended.push((abs.clone(), tok_hits, sz));
                    }
                }
                candidates.push(exe);
            }
        }
    }

    // Finally include non-installer .exe files inside the repack folder itself (e.g. portable/in-place).
    if let Some(ref rf) = repack_folder {
        for exe in scan_exes_in_dir(rf, true) {
            let abs = exe
                .get("absolutePath")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            if !abs.is_empty() && seen_exes.insert(abs) {
                candidates.push(exe);
            }
        }
    }

    let pick_best = |mut list: Vec<(String, usize, u64)>| -> Option<String> {
        if list.is_empty() {
            return None;
        }
        list.sort_by(|a, b| b.1.cmp(&a.1).then_with(|| b.2.cmp(&a.2)));
        Some(list.remove(0).0)
    };

    let best_bound = pick_best(changed_recommended).or_else(|| {
        if title_recommended.len() == 1 {
            Some(title_recommended.remove(0).0)
        } else {
            pick_best(title_recommended.into_iter().filter(|x| x.1 > 0).collect())
        }
    });

    let auto_bound = if let Some(bound) = best_bound {
        let _ = game_set_executable(
            rt,
            &json!({ "shop": shop, "objectId": object_id, "executablePath": bound }),
        );
        Some(bound)
    } else {
        None
    };

    Ok(json!({
        "candidates": candidates,
        "autoBound": auto_bound,
    }))
}

fn game_delete_installer_files(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let key = library_actions::game_key(shop, &object_id);
    let exe_path = rt
        .db
        .get_in::<Value>(keys::GAMES, &key)
        .and_then(|g| g.get("executablePath").and_then(Value::as_str).map(str::to_string))
        .filter(|s| !s.is_empty())
        .ok_or_else(|| "Bind an installed game executable first before deleting installer files.".to_string())?;
    let exe_file = PathBuf::from(&exe_path);
    if !exe_file.is_file() {
        return Err("Bound game executable does not exist on disk.".into());
    }
    let dl = hydra_downloads::layout::get(&rt.db, &key)
        .ok_or_else(|| "No download record found.".to_string())?;
    let repack_folder = hydra_downloads::installer::download_folder_path(&dl)
        .ok_or_else(|| "No repack folder found.".to_string())?;
    let exe_canon = std::fs::canonicalize(&exe_file).unwrap_or(exe_file);
    let folder_canon = std::fs::canonicalize(&repack_folder).unwrap_or_else(|_| repack_folder.clone());
    if exe_canon.starts_with(&folder_canon) {
        return Err("Safety check: bound .exe is inside the repack folder. Install to another folder first.".into());
    }
    let (freed, _) = if repack_folder.is_dir() {
        folder_stats(&repack_folder)
    } else {
        (repack_folder.metadata().map(|m| m.len()).unwrap_or(0), 0)
    };
    if repack_folder.exists() {
        if repack_folder.is_dir() {
            std::fs::remove_dir_all(&repack_folder).map_err(|e| format!("delete failed: {e}"))?;
        } else {
            std::fs::remove_file(&repack_folder).map_err(|e| format!("delete failed: {e}"))?;
        }
    }
    let _ = rt.db.update_in(keys::DOWNLOADS, &key, |d| {
        if let Some(obj) = d.as_object_mut() {
            obj.insert("installerCleaned".into(), json!(true));
        }
    });
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({ "ok": true, "freedBytes": freed }))
}

fn download_extract(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let id = library_actions::game_key(shop, &object_id);
    let started = rt.downloads.extract_game_download(&id);
    Ok(json!({ "started": started }))
}

fn parse_speed_limit(v: &Value) -> Option<u64> {
    v.as_f64()
        .filter(|n| n.is_finite() && *n > 0.0)
        .map(|n| n.floor() as u64)
}

fn download_set_speed_limit(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let limit = params
        .get("bytesPerSecond")
        .and_then(parse_speed_limit);
    rt.downloads.set_speed_limit(limit);
    Ok(json!({ "ok": true }))
}

fn download_set_upload_limit(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let limit = params
        .get("bytesPerSecond")
        .and_then(parse_speed_limit);
    rt.torrent_bridge.set_upload_limit(limit);
    let mut prefs: Value = rt.db.get(keys::USER_PREFERENCES).unwrap_or_else(|| json!({}));
    if let Some(obj) = prefs.as_object_mut() {
        match limit {
            Some(v) => {
                obj.insert("maxUploadSpeedBytesPerSecond".into(), json!(v));
            }
            None => {
                obj.remove("maxUploadSpeedBytesPerSecond");
            }
        }
        let _ = rt.db.put(keys::USER_PREFERENCES, &prefs);
    }
    Ok(json!({ "ok": true }))
}

fn download_pause_all(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    let dls = rt.downloads.downloads();
    let mut paused = 0u64;
    for d in dls {
        let status = d.get("status").and_then(Value::as_str).unwrap_or("");
        if status == "active" {
            let shop = d.get("shop").and_then(Value::as_str).unwrap_or("steam");
            let oid = d.get("objectId").and_then(Value::as_str).unwrap_or("");
            if !oid.is_empty() && rt.downloads.pause_by_id_confirmed(shop, oid, true) {
                paused += 1;
            }
        }
    }
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({ "paused": paused }))
}

fn download_resume_all(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    let dls = rt.downloads.downloads();
    let mut resumed = 0u64;
    let mut first_started = dls
        .iter()
        .any(|d| d.get("status").and_then(Value::as_str) == Some("active"));
    for d in dls {
        let status = d.get("status").and_then(Value::as_str).unwrap_or("");
        if status == "paused" {
            let shop = d.get("shop").and_then(Value::as_str).unwrap_or("steam");
            let oid = d.get("objectId").and_then(Value::as_str).unwrap_or("");
            if oid.is_empty() {
                continue;
            }
            let mode = if first_started { "queue" } else { "interruptActive" };
            if rt.downloads.resume_checked(shop, oid, mode, None).is_ok() {
                first_started = true;
                resumed += 1;
            }
        }
    }
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({ "resumed": resumed }))
}

fn download_clear_completed(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    let all = rt.downloads.downloads();
    let mut removed = 0u64;
    for d in &all {
        let status = d.get("status").and_then(Value::as_str).unwrap_or("");
        if status == "complete" {
            let shop = d.get("shop").and_then(Value::as_str).unwrap_or("steam");
            let oid = d.get("objectId").and_then(Value::as_str).unwrap_or("");
            if oid.is_empty() {
                continue;
            }
            let key = library_actions::game_key(shop, oid);
            rt.downloads.pause_game_seed(shop, oid);
            let _ = hydra_downloads::layout::remove(&rt.db, &key, &all);
            let _ = rt.db.delete_in(keys::DOWNLOADS, &key);
            removed += 1;
        }
    }
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({ "removed": removed }))
}

fn download_delete_archives(params: &Value) -> Result<Value, String> {
    let paths: Vec<String> = params
        .get("paths")
        .and_then(Value::as_array)
        .map(|a| {
            a.iter()
                .filter_map(|v| v.as_str().map(str::to_string))
                .collect()
        })
        .unwrap_or_default();
    let mut deleted = 0u64;
    for raw in paths {
        let p = Path::new(&raw);
        let lower = raw.to_ascii_lowercase();
        let is_archive = lower.ends_with(".zip")
            || lower.ends_with(".7z")
            || lower.ends_with(".rar")
            || lower.contains(".part");
        if is_archive && p.is_file() && std::fs::remove_file(p).is_ok() {
            deleted += 1;
        }
    }
    Ok(json!({ "deleted": deleted }))
}

fn prefs_update(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let mut prefs: Value = rt.db.get(keys::USER_PREFERENCES).unwrap_or_else(|| json!({}));
    if let (Some(target), Some(patch)) = (prefs.as_object_mut(), params.as_object()) {
        for (k, v) in patch {
            target.insert(k.clone(), v.clone());
        }
    }
    rt.db
        .put(keys::USER_PREFERENCES, &prefs)
        .map_err(|e| e.to_string())?;
    if let Some(limit) = params.get("maxDownloadSpeedBytesPerSecond") {
        rt.downloads.set_speed_limit(parse_speed_limit(limit));
    }
    if let Some(limit) = params.get("maxUploadSpeedBytesPerSecond") {
        rt.torrent_bridge.set_upload_limit(parse_speed_limit(limit));
    }
    Ok(prefs)
}

fn debrid_test(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let provider_str = req_str(params, "provider")?;
    let normalized = match provider_str.as_str() {
        "real-debrid" | "realDebrid" => "realDebrid",
        "torbox" | "torBox" => "torbox",
        "alldebrid" | "allDebrid" => "allDebrid",
        "premiumize" => "premiumize",
        other => other,
    };
    let token = req_str(params, "apiKey")?;
    let provider = debrid::Provider::parse(normalized)
        .ok_or_else(|| format!("unknown_debrid_provider: {provider_str}"))?;
    let account = debrid::authenticate(
        &hydra_store::http_client(),
        provider,
        &token,
        hydra_core::config::app_version(),
    )
    .map_err(|e| match e {
        debrid::AuthError::FreeAccount(user) => {
            format!("Real-Debrid free account ({user}) cannot be used")
        }
        debrid::AuthError::Invalid => "Invalid API token".to_string(),
    })?;
    let mut prefs: Value = rt.db.get(keys::USER_PREFERENCES).unwrap_or_else(|| json!({}));
    if let Some(obj) = prefs.as_object_mut() {
        obj.insert(provider.token_key().into(), json!(token));
    }
    let _ = rt.db.put(keys::USER_PREFERENCES, &prefs);
    Ok(json!({ "ok": true, "account": account, "tokenKey": provider.token_key() }))
}

fn auth_status(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    let logged_in = rt.api.is_logged_in();
    let user = if logged_in {
        let u = rt
            .api
            .get(
                "/profile/me",
                &hydra_core::api::me_query(),
                ApiOptions::default(),
            )
            .ok();
        if let Some(ref val) = u {
            let _ = rt.db.put(keys::USER, val);
        }
        u
    } else {
        None
    };
    Ok(json!({
        "loggedIn": logged_in,
        "authUrl": hydra_core::config::auth_url(),
        "user": user,
    }))
}

fn game_achievements(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let shop = str_param(params, "shop").unwrap_or("steam");
    let object_id = req_str(params, "objectId")?;
    let lang = str_param(params, "language").unwrap_or("en");

    if !rt.api.is_logged_in() {
        let mut preview_items = Vec::new();
        let mut total_count = 0usize;
        if shop == "steam" {
            let steam_lang = if lang.starts_with("es") { "spanish" } else { "english" };
            let url = format!(
                "https://store.steampowered.com/api/appdetails?appids={object_id}&filters=achievements&l={steam_lang}"
            );
            if let Ok(client) = reqwest::Client::builder()
                .timeout(std::time::Duration::from_secs(10))
                .build()
            {
                let res = rt._tokio.block_on(async {
                    let resp = client.get(&url).send().await.ok()?;
                    resp.json::<Value>().await.ok()
                });
                if let Some(val) = res {
                    if let Some(ach) = val
                        .get(&object_id)
                        .and_then(|g| g.get("data"))
                        .and_then(|d| d.get("achievements"))
                    {
                        total_count = ach.get("total").and_then(Value::as_u64).unwrap_or(0) as usize;
                        if let Some(arr) = ach.get("highlighted").and_then(Value::as_array) {
                            for (idx, h) in arr.iter().enumerate() {
                                let name = h
                                    .get("localized_name")
                                    .or_else(|| h.get("name"))
                                    .and_then(Value::as_str)
                                    .unwrap_or_default();
                                let icon = h.get("path").and_then(Value::as_str).unwrap_or_default();
                                if !name.is_empty() {
                                    preview_items.push(json!({
                                        "name": format!("preview_{idx}"),
                                        "displayName": name,
                                        "description": "",
                                        "icon": icon,
                                        "iconGray": icon,
                                        "hidden": h.get("hidden").and_then(Value::as_i64) == Some(1),
                                        "unlocked": false,
                                        "unlockTime": Value::Null,
                                        "globalUnlockPercentage": Value::Null,
                                        "points": 0,
                                    }));
                                }
                            }
                        }
                    }
                }
            }
        }
        return Ok(json!({
            "items": preview_items,
            "totalCount": total_count,
            "unlockedCount": 0,
            "totalPoints": 0,
            "earnedPoints": 0,
            "requiresLogin": true,
        }));
    }

    let defs = rt
        .api
        .get(
            &format!("/games/{shop}/{object_id}/achievements"),
            &[("language", lang.to_string())],
            ApiOptions::default(),
        )
        .ok()
        .and_then(|v| v.as_array().cloned())
        .unwrap_or_default();

    let user_id = rt
        .db
        .get::<Value>(keys::USER)
        .and_then(|u| u.get("id").and_then(Value::as_str).map(str::to_string))
        .unwrap_or_default();
    let unlocked_map: std::collections::HashMap<String, i64> = if !user_id.is_empty() && rt.api.is_logged_in() {
        rt.api
            .get(
                &format!("/users/{user_id}/games/achievements"),
                &[
                    ("shop", shop.to_string()),
                    ("objectId", object_id.to_string()),
                    ("language", lang.to_string()),
                ],
                ApiOptions::public(),
            )
            .ok()
            .and_then(|v| v.as_array().cloned())
            .unwrap_or_default()
            .into_iter()
            .filter_map(|a| {
                let name = a.get("name")?.as_str()?.to_uppercase();
                let t = a.get("unlockTime").and_then(Value::as_f64)?;
                (t != 0.0).then_some((name, t as i64))
            })
            .collect()
    } else {
        std::collections::HashMap::new()
    };

    let mut total_points = 0i64;
    let mut earned_points = 0i64;
    let mut unlocked_count = 0usize;
    let mut items: Vec<Value> = defs
        .iter()
        .map(|d| {
            let text = |k: &str| d.get(k).and_then(Value::as_str).unwrap_or_default();
            let name = text("name");
            let display_name = text("displayName");
            let icon = text("icon");
            let icon_gray = text("icongray");
            let hidden = d.get("hidden").and_then(Value::as_bool).unwrap_or(false)
                || d.get("hidden").and_then(Value::as_i64) == Some(1);
            let unlock_time = unlocked_map.get(&name.to_uppercase()).copied();
            let unlocked = unlock_time.is_some();
            let pts = d.get("points").and_then(Value::as_f64).map(|p| p as i64).unwrap_or(0);
            total_points += pts;
            if unlocked {
                unlocked_count += 1;
                earned_points += pts;
            }
            json!({
                "name": name,
                "displayName": if display_name.is_empty() { name } else { display_name },
                "description": text("description"),
                "icon": icon,
                "iconGray": if icon_gray.is_empty() || icon_gray.ends_with('/') { icon } else { icon_gray },
                "hidden": hidden,
                "unlocked": unlocked,
                "unlockTime": unlock_time,
                "globalUnlockPercentage": d.get("globalUnlockPercentage").and_then(Value::as_f64),
                "points": pts,
            })
        })
        .collect();

    items.sort_by(|a, b| {
        let ua = a.get("unlocked").and_then(Value::as_bool).unwrap_or(false);
        let ub = b.get("unlocked").and_then(Value::as_bool).unwrap_or(false);
        ub.cmp(&ua).then_with(|| {
            let ha = a.get("hidden").and_then(Value::as_bool).unwrap_or(false);
            let hb = b.get("hidden").and_then(Value::as_bool).unwrap_or(false);
            ha.cmp(&hb)
        })
    });

    Ok(json!({
        "items": items,
        "totalCount": defs.len(),
        "unlockedCount": unlocked_count,
        "totalPoints": total_points,
        "earnedPoints": earned_points,
    }))
}

fn cloud_sync_library(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    if !rt.api.is_logged_in() {
        return Err("not_logged_in".into());
    }
    if let Ok(me) = rt
        .api
        .get("/profile/me", &hydra_core::api::me_query(), ApiOptions::default())
    {
        let _ = rt.db.put(keys::USER, &me);
    }
    let keep_going = || true;
    let uploaded = hydra_core::library_sync::upload_local_games(&rt.db, &rt.api, &keep_going)
        .unwrap_or(0);
    let auth = hydra_core::library_sync::auth_context(&rt.db);
    let has_sub = rt
        .db
        .get::<Value>(keys::USER)
        .and_then(|u| u.get("subscription").and_then(|s| s.get("status")).and_then(Value::as_str).map(|s| s == "active"))
        .unwrap_or(false);
    let ctx = hydra_core::library_sync::MergeContext {
        can_reconcile_custom_artwork: has_sub,
        auth,
        current: &keep_going,
        progress: None,
        epic_connection_id: None,
    };
    let merged = match hydra_core::library_sync::merge_with_remote_games(&rt.db, &rt.api, &ctx) {
        Ok(report) => report.created + report.updated,
        Err(e) => return Err(format!("sync_merge_failed: {e:?}")),
    };
    // Also merge cloud collections into localCollections if returned
    if let Ok(Value::Array(remote_cols)) = rt.api.get(
        "/profile/games/collections",
        &[],
        ApiOptions { needs_auth: true, ..Default::default() },
    ) {
        let mut local_cols = load_collections(rt);
        for rc in remote_cols {
            let Some(cid) = rc.get("id").and_then(Value::as_str) else { continue };
            let Some(cname) = rc.get("name").and_then(Value::as_str) else { continue };
            if !local_cols.iter().any(|c| c.get("id").and_then(Value::as_str) == Some(cid)) {
                local_cols.push(json!({
                    "id": cid,
                    "name": cname,
                    "gameIds": [],
                    "createdAt": library_actions::now_iso(),
                }));
            }
        }
        let _ = save_collections(rt, &local_cols);
    }
    rt.push_event(json!({ "type": "updated" }));
    Ok(json!({ "ok": true, "uploaded": uploaded, "merged": merged }))
}

fn profile_get(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    if !rt.api.is_logged_in() {
        return Err("not_logged_in".into());
    }
    let me = rt
        .api
        .get("/profile/me", &hydra_core::api::me_query(), ApiOptions::default())
        .map_err(|e| e.to_string())?;
    let _ = rt.db.put(keys::USER, &me);
    let uid = me.get("id").and_then(Value::as_str).unwrap_or_default().to_string();

    let (stats, blocked, badges) = std::thread::scope(|s| {
        let rt1 = Arc::clone(rt);
        let u1 = uid.clone();
        let h_stats = s.spawn(move || {
            if u1.is_empty() { return None; }
            rt1.api
                .get(&format!("/users/{u1}/stats"), &[], ApiOptions::public())
                .ok()
        });
        let rt2 = Arc::clone(rt);
        let h_blocked = s.spawn(move || {
            rt2.api
                .get(
                    "/profile/blocks",
                    &[("take", "50".into()), ("skip", "0".into())],
                    ApiOptions::default(),
                )
                .ok()
                .and_then(|v| {
                    v.get("blocks")
                        .and_then(Value::as_array)
                        .cloned()
                        .or_else(|| v.as_array().cloned())
                })
                .unwrap_or_default()
        });
        let rt3 = Arc::clone(rt);
        let u3 = uid.clone();
        let h_badges = s.spawn(move || {
            if u3.is_empty() { return Vec::new(); }
            rt3.api
                .get(&format!("/users/{u3}/badges"), &[], ApiOptions::public())
                .ok()
                .and_then(|v| v.as_array().cloned())
                .unwrap_or_default()
        });
        (
            h_stats.join().unwrap_or(None),
            h_blocked.join().unwrap_or_default(),
            h_badges.join().unwrap_or_default(),
        )
    });

    Ok(json!({
        "user": me,
        "stats": stats,
        "badges": badges,
        "blockedUsers": blocked,
    }))
}

fn profile_update_privacy(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    if !rt.api.is_logged_in() {
        return Err("not_logged_in".into());
    }
    let visibility = req_str(params, "profileVisibility")?;
    let body = json!({ "profileVisibility": visibility });
    let resp = rt
        .api
        .patch("/profile", &body, ApiOptions::default())
        .map_err(|e| e.to_string())?;
    let _ = rt.db.put(keys::USER, &resp);
    Ok(json!({ "ok": true, "profileVisibility": visibility }))
}

fn profile_unblock_user(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    if !rt.api.is_logged_in() {
        return Err("not_logged_in".into());
    }
    let user_id = req_str(params, "userId")?;
    rt.api
        .post(&format!("/users/{user_id}/unblock"), &Value::Null, ApiOptions::default())
        .map_err(|e| e.to_string())?;
    Ok(json!({ "ok": true }))
}

const LOCAL_NOTIFICATIONS_KEY: &str = "localNotifications";

pub fn push_local_notification(db: &hydra_db::Db, title: &str, body: &str, kind: &str) {
    let mut list: Vec<Value> = db.get(LOCAL_NOTIFICATIONS_KEY).unwrap_or_default();
    list.insert(
        0,
        json!({
            "id": uuid::Uuid::new_v4().simple().to_string(),
            "title": title,
            "body": body,
            "kind": kind,
            "isRead": false,
            "isLocal": true,
            "createdAt": library_actions::now_iso(),
        }),
    );
    list.truncate(40);
    let _ = db.put(LOCAL_NOTIFICATIONS_KEY, &list);
}

fn notifications_list(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    let mut out: Vec<Value> = rt
        .db
        .get::<Vec<Value>>(LOCAL_NOTIFICATIONS_KEY)
        .unwrap_or_default();
    if rt.api.is_logged_in() {
        if let Ok(resp) = rt.api.get("/profile/notifications", &[], ApiOptions::default()) {
            let api_items = resp
                .as_array()
                .cloned()
                .or_else(|| resp.get("notifications").and_then(Value::as_array).cloned())
                .unwrap_or_default();
            for item in api_items {
                let id = item
                    .get("id")
                    .map(|v| v.as_str().map(str::to_string).unwrap_or_else(|| v.to_string()))
                    .unwrap_or_default();
                let title = item
                    .get("title")
                    .or_else(|| item.get("type"))
                    .and_then(Value::as_str)
                    .unwrap_or("Hydra")
                    .to_string();
                let body = item
                    .get("description")
                    .or_else(|| item.get("message"))
                    .or_else(|| item.get("body"))
                    .and_then(Value::as_str)
                    .unwrap_or_default()
                    .to_string();
                let is_read = item.get("isRead").and_then(Value::as_bool).unwrap_or(false);
                let created_at = item
                    .get("createdAt")
                    .and_then(Value::as_str)
                    .unwrap_or_default()
                    .to_string();
                out.push(json!({
                    "id": id,
                    "title": title,
                    "body": body,
                    "kind": item.get("type").and_then(Value::as_str).unwrap_or("cloud"),
                    "isRead": is_read,
                    "isLocal": false,
                    "createdAt": created_at,
                }));
            }
        }
    }
    out.sort_by(|a, b| {
        let ta = a.get("createdAt").and_then(Value::as_str).unwrap_or("");
        let tb = b.get("createdAt").and_then(Value::as_str).unwrap_or("");
        tb.cmp(ta)
    });
    let unread = out
        .iter()
        .filter(|n| n.get("isRead").and_then(Value::as_bool) != Some(true))
        .count();
    Ok(json!({ "items": out, "unreadCount": unread }))
}

fn notifications_mark_read(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let id = req_str(params, "id")?;
    let is_local = params.get("isLocal").and_then(Value::as_bool).unwrap_or(true);
    if is_local {
        let mut list: Vec<Value> = rt.db.get(LOCAL_NOTIFICATIONS_KEY).unwrap_or_default();
        for n in &mut list {
            if n.get("id").and_then(Value::as_str) == Some(id.as_str()) {
                if let Some(obj) = n.as_object_mut() {
                    obj.insert("isRead".into(), json!(true));
                }
            }
        }
        let _ = rt.db.put(LOCAL_NOTIFICATIONS_KEY, &list);
    } else if rt.api.is_logged_in() {
        let _ = rt.api.patch(
            &format!("/profile/notifications/{id}/read"),
            &json!({}),
            ApiOptions::default(),
        );
    }
    notifications_list(rt)
}

fn notifications_delete(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let id = req_str(params, "id")?;
    let is_local = params.get("isLocal").and_then(Value::as_bool).unwrap_or(true);
    if is_local {
        let mut list: Vec<Value> = rt.db.get(LOCAL_NOTIFICATIONS_KEY).unwrap_or_default();
        list.retain(|n| n.get("id").and_then(Value::as_str) != Some(id.as_str()));
        let _ = rt.db.put(LOCAL_NOTIFICATIONS_KEY, &list);
    } else if rt.api.is_logged_in() {
        let _ = rt.api.delete(
            &format!("/profile/notifications/{id}"),
            ApiOptions::default(),
        );
    }
    notifications_list(rt)
}

fn notifications_clear_all(rt: &Arc<AppRuntime>) -> Result<Value, String> {
    let _ = rt.db.put(LOCAL_NOTIFICATIONS_KEY, &json!([]));
    notifications_list(rt)
}

fn auth_apply_callback(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    use base64::Engine as _;
    let url_str = req_str(params, "url")?;
    let parsed = url::Url::parse(&url_str).map_err(|e| e.to_string())?;
    let mut access = None;
    let mut refresh = None;
    let mut expires_in = 3600.0;
    let mut workwonders_jwt: Option<String> = None;

    for (k, v) in parsed.query_pairs() {
        match k.as_ref() {
            "payload" => {
                let raw = v.trim().replace(' ', "+");
                let decoded = base64::engine::general_purpose::STANDARD
                    .decode(raw.as_bytes())
                    .or_else(|_| base64::engine::general_purpose::STANDARD_NO_PAD.decode(raw.as_bytes()))
                    .or_else(|_| base64::engine::general_purpose::URL_SAFE.decode(raw.as_bytes()))
                    .or_else(|_| {
                        base64::engine::general_purpose::URL_SAFE_NO_PAD.decode(raw.as_bytes())
                    })
                    .map_err(|e| format!("invalid_auth_payload_b64: {e}"))?;
                let payload: Value = serde_json::from_slice(&decoded)
                    .map_err(|e| format!("invalid_auth_payload_json: {e}"))?;
                if let Some(a) = payload
                    .get("accessToken")
                    .or_else(|| payload.get("access_token"))
                    .and_then(Value::as_str)
                {
                    access = Some(a.to_string());
                }
                if let Some(r) = payload
                    .get("refreshToken")
                    .or_else(|| payload.get("refresh_token"))
                    .and_then(Value::as_str)
                {
                    refresh = Some(r.to_string());
                }
                if let Some(n) = payload
                    .get("expiresIn")
                    .or_else(|| payload.get("expires_in"))
                    .and_then(Value::as_f64)
                {
                    expires_in = n;
                }
                if let Some(w) = payload.get("workwondersJwt").and_then(Value::as_str) {
                    workwonders_jwt = Some(w.to_string());
                }
            }
            "access_token" | "accessToken" | "token" => {
                if access.is_none() {
                    access = Some(v.into_owned());
                }
            }
            "refresh_token" | "refreshToken" => {
                if refresh.is_none() {
                    refresh = Some(v.into_owned());
                }
            }
            "expires_in" | "expiresIn" => {
                if let Ok(n) = v.parse::<f64>() {
                    expires_in = n;
                }
            }
            _ => {}
        }
    }
    let access_token = access.ok_or_else(|| "missing_access_token".to_string())?;
    let refresh_token = refresh.unwrap_or_default();
    let _ = hydra_core::library_sync::clear_games_remote_ids(&rt.db);
    rt.api.sign_in(&access_token, &refresh_token, expires_in);
    if let Some(jwt) = workwonders_jwt {
        let mut auth: Value = rt.db.get(keys::AUTH).unwrap_or_else(|| json!({}));
        if let Some(obj) = auth.as_object_mut() {
            obj.insert("workwondersJwt".into(), json!(jwt));
        }
        let _ = rt.db.put(keys::AUTH, &auth);
    }
    Ok(json!({ "ok": true, "loggedIn": true }))
}

// ---- Social (Friends, Requests, Profiles, Chat) ----------------------------

fn social_friends_list(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    if !rt.api.is_logged_in() {
        return Err("not_logged_in".into());
    }
    let language = str_param(params, "language").unwrap_or("en").to_string();

    let (friends_res, requests, unread, official_unread, me) = std::thread::scope(|s| {
        let rt1 = Arc::clone(rt);
        let h_friends = s.spawn(move || {
            hydra_core::chat::fetch_all_profile_friends(|take, skip| {
                rt1.api
                    .get(
                        hydra_core::chat::PROFILE_FRIENDS_PATH,
                        &[("take", take.to_string()), ("skip", skip.to_string())],
                        ApiOptions::default(),
                    )
                    .map(|v| hydra_core::chat::parse::<hydra_core::chat::ProfileFriends>(&v).unwrap_or_default())
            })
        });
        let rt2 = Arc::clone(rt);
        let h_requests = s.spawn(move || {
            rt2.api
                .get("/profile/friend-requests", &[], ApiOptions::default())
                .ok()
                .and_then(|v| hydra_core::chat::parse::<Vec<hydra_core::chat::FriendRequest>>(&v))
                .unwrap_or_default()
        });
        let rt3 = Arc::clone(rt);
        let h_unread = s.spawn(move || {
            rt3.api
                .get("/profile/chats/unread", &[], ApiOptions::default())
                .ok()
                .and_then(|v| hydra_core::chat::parse::<hydra_core::chat::ChatUnreadSummary>(&v))
                .unwrap_or_default()
        });
        let rt4 = Arc::clone(rt);
        let lang4 = language.clone();
        let h_official = s.spawn(move || {
            rt4.api
                .get(
                    &format!("{}/unread", hydra_core::chat::OFFICIAL_MESSAGES_PATH),
                    &[("language", lang4)],
                    ApiOptions::default(),
                )
                .ok()
                .and_then(|v| hydra_core::chat_unread::parse_official_unread_summary(&v))
                .map(|s| s.unread_count)
                .unwrap_or(0)
        });
        let rt5 = Arc::clone(rt);
        let h_me = s.spawn(move || {
            let cached = rt5.db.get::<Value>(keys::USER);
            if cached.as_ref().and_then(|u| u.get("id").and_then(Value::as_str)).is_some_and(|s| !s.is_empty()) {
                cached
            } else {
                rt5.api
                    .get("/profile/me", &hydra_core::api::me_query(), ApiOptions::default())
                    .ok()
                    .or(cached)
            }
        });
        (
            h_friends.join().unwrap_or_else(|_| Ok(Default::default())),
            h_requests.join().unwrap_or_default(),
            h_unread.join().unwrap_or_default(),
            h_official.join().unwrap_or(0),
            h_me.join().unwrap_or(None),
        )
    });

    let profile_friends = friends_res.map_err(|e| e.to_string())?;
    if let Some(ref m) = me {
        let _ = rt.db.put(keys::USER, m);
    }
    let my_id = me
        .as_ref()
        .and_then(|u| u.get("id").and_then(Value::as_str))
        .unwrap_or_default()
        .to_string();

    Ok(json!({
        "myId": my_id,
        "totalFriends": profile_friends.total_friends,
        "onlineFriends": profile_friends.online_friends,
        "friends": profile_friends.friends,
        "requests": requests,
        "chatUnreadTotal": unread.total_unread + official_unread,
        "officialUnread": official_unread,
        "unreadByFriend": unread.conversations,
    }))
}

fn social_friends_search(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    if !rt.api.is_logged_in() {
        return Err("not_logged_in".into());
    }
    let query = str_param(params, "query").unwrap_or("").trim().to_string();
    if query.is_empty() {
        return Ok(json!({ "friends": [] }));
    }
    let resp = rt
        .api
        .get(
            hydra_core::chat::FRIENDS_SEARCH_PATH,
            &[
                ("query", query),
                ("take", "30".into()),
                ("skip", "0".into()),
            ],
            ApiOptions::default(),
        )
        .map_err(|e| e.to_string())?;
    let friends = resp
        .get("friends")
        .and_then(|v| hydra_core::chat::parse::<Vec<hydra_core::chat::UserFriend>>(v))
        .unwrap_or_default();
    Ok(json!({ "friends": friends }))
}

fn social_friend_action(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    if !rt.api.is_logged_in() {
        return Err("not_logged_in".into());
    }
    let action = req_str(params, "action")?;
    let target = req_str(params, "target")?;
    if action == "UNBLOCK" {
        rt.api
            .post(&format!("/users/{target}/unblock"), &Value::Null, ApiOptions::default())
            .map_err(|e| e.to_string())?;
        return Ok(json!({ "ok": true }));
    }
    if action == "SEND" {
        let code = hydra_core::chat::normalize_friend_code(&target);
        if code.chars().count() != hydra_core::chat::FRIEND_CODE_LENGTH {
            return Err("friend_code_length_error".into());
        }
        hydra_core::profile::friend_action(&rt.api, "SEND", &code).map_err(|e| {
            let msg = e.to_string();
            if let Some(key) = hydra_core::chat::get_add_friend_error_key(&msg) {
                key.as_str().to_string()
            } else {
                msg
            }
        })?;
        return Ok(json!({ "ok": true }));
    }
    hydra_core::profile::friend_action(&rt.api, &action, &target).map_err(|e| e.to_string())?;
    Ok(json!({ "ok": true }))
}

fn social_user_profile(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    let user_id = req_str(params, "userId")?;
    let opts = if rt.api.is_logged_in() {
        ApiOptions::default()
    } else {
        ApiOptions::public()
    };
    let user = rt
        .api
        .get(&format!("/users/{user_id}"), &[], opts)
        .map_err(|e| {
            let msg = e.to_string();
            if hydra_core::chat::is_user_not_found_error(&msg) {
                "friend_code_not_found".to_string()
            } else {
                msg
            }
        })?;

    let (stats, library, friends, badges) = std::thread::scope(|s| {
        let rt1 = Arc::clone(rt);
        let u1 = user_id.clone();
        let h_stats = s.spawn(move || {
            rt1.api
                .get(&format!("/users/{u1}/stats"), &[], opts)
                .ok()
        });
        let rt2 = Arc::clone(rt);
        let u2 = user_id.clone();
        let h_lib = s.spawn(move || {
            let q = vec![
                ("take", "24".to_string()),
                ("skip", "0".to_string()),
                ("shop", "steam".to_string()),
                ("shop", "epic".to_string()),
                ("shop", "launchbox".to_string()),
            ];
            hydra_core::profile::get_user_library(&rt2.api, &u2, &q, opts)
                .ok()
                .and_then(|v| v.get("library").and_then(Value::as_array).cloned())
                .unwrap_or_default()
        });
        let rt3 = Arc::clone(rt);
        let u3 = user_id.clone();
        let h_friends = s.spawn(move || {
            if !rt3.api.is_logged_in() {
                return Vec::new();
            }
            hydra_core::profile::fetch_friends(&rt3.api, Some(&u3), 12, 0, &["steam", "launchbox"])
                .ok()
                .and_then(|v| v.get("friends").and_then(Value::as_array).cloned())
                .unwrap_or_default()
        });
        let rt4 = Arc::clone(rt);
        let u4 = user_id.clone();
        let h_badges = s.spawn(move || {
            rt4.api
                .get(&format!("/users/{u4}/badges"), &[], ApiOptions::public())
                .ok()
                .and_then(|v| v.as_array().cloned())
                .unwrap_or_default()
        });
        (
            h_stats.join().unwrap_or(None),
            h_lib.join().unwrap_or_default(),
            h_friends.join().unwrap_or_default(),
            h_badges.join().unwrap_or_default(),
        )
    });

    Ok(json!({
        "user": user,
        "stats": stats,
        "library": library,
        "friends": friends,
        "badges": badges,
    }))
}

fn social_chats_list(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    if !rt.api.is_logged_in() {
        return Err("not_logged_in".into());
    }
    let language = str_param(params, "language").unwrap_or("en").to_string();
    let (chats_res, official_opt) = std::thread::scope(|s| {
        let rt1 = Arc::clone(rt);
        let h1 = s.spawn(move || {
            rt1.api
                .get(
                    hydra_core::chat::CHAT_CONVERSATIONS_PATH,
                    &[("limit", "50".to_string())],
                    ApiOptions::default(),
                )
                .map(|v| {
                    hydra_core::chat::parse::<hydra_core::chat::ChatConversationsPage>(&v)
                        .unwrap_or_default()
                })
        });
        let rt2 = Arc::clone(rt);
        let lang2 = language.clone();
        let h2 = s.spawn(move || {
            rt2.api
                .get(
                    hydra_core::chat::OFFICIAL_MESSAGES_PATH,
                    &[("limit", "1".to_string()), ("language", lang2)],
                    ApiOptions::default(),
                )
                .ok()
                .and_then(|v| hydra_core::chat::parse_official_messages_page(&v))
        });
        (
            h1.join().unwrap_or_else(|_| Ok(Default::default())),
            h2.join().unwrap_or(None),
        )
    });

    let page = chats_res.map_err(|e| e.to_string())?;
    let mut conversations: Vec<Value> = page
        .conversations
        .into_iter()
        .map(|c| serde_json::to_value(c).unwrap_or(Value::Null))
        .collect();

    if let Some(off) = official_opt {
        if let Some(last) = off.messages.first() {
            let official_conv = json!({
                "friendId": hydra_core::chat::OFFICIAL_CHAT_FRIEND_ID,
                "friend": {
                    "id": hydra_core::chat::OFFICIAL_CHAT_FRIEND_ID,
                    "displayName": if off.sender.display_name.is_empty() { "Hydra" } else { &off.sender.display_name },
                    "profileImageUrl": off.sender.profile_image_url,
                    "isOfficial": true,
                },
                "lastMessage": {
                    "senderId": hydra_core::chat::OFFICIAL_CHAT_FRIEND_ID,
                    "body": last.body,
                    "hidden": false,
                    "attachmentCount": last.attachments.len(),
                    "seq": last.seq,
                    "createdAt": last.created_at,
                },
                "lastMessageAt": last.created_at,
                "lastReadSeq": 0,
                "unreadCount": off.unread_count,
                "canSend": false,
            });
            conversations.insert(0, official_conv);
        }
    }

    Ok(json!({ "conversations": conversations }))
}

fn social_chat_messages(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    if !rt.api.is_logged_in() {
        return Err("not_logged_in".into());
    }
    let friend_id = req_str(params, "friendId")?;
    let before_seq = params.get("beforeSeq").and_then(Value::as_i64);
    let language = str_param(params, "language").unwrap_or("en").to_string();

    if friend_id == hydra_core::chat::OFFICIAL_CHAT_FRIEND_ID {
        let mut query = vec![("limit", "50".to_string()), ("language", language)];
        if let Some(seq) = before_seq {
            query.push(("beforeSeq", seq.to_string()));
        }
        let resp = rt
            .api
            .get(hydra_core::chat::OFFICIAL_MESSAGES_PATH, &query, ApiOptions::default())
            .map_err(|e| e.to_string())?;
        let page = hydra_core::chat::parse_official_messages_page(&resp).unwrap_or_default();
        let mut msgs: Vec<Value> = page
            .messages
            .into_iter()
            .map(|m| {
                json!({
                    "seq": m.seq,
                    "senderId": hydra_core::chat::OFFICIAL_CHAT_FRIEND_ID,
                    "fromMe": false,
                    "body": m.body,
                    "hidden": false,
                    "clientNonce": m.id,
                    "createdAt": m.created_at,
                    "reactions": [],
                    "attachments": m.attachments,
                })
            })
            .collect();
        msgs.sort_by_key(|m| m.get("seq").and_then(Value::as_i64).unwrap_or(0));
        return Ok(json!({
            "messages": msgs,
            "hasMore": page.has_more_before,
            "canSend": false,
            "unreadCount": page.unread_count,
            "isOfficial": true,
        }));
    }

    if !hydra_core::chat::is_friend_id(&friend_id) {
        return Err("invalid_friend_id".into());
    }
    let mut query = vec![("limit", "50".to_string())];
    if let Some(seq) = before_seq {
        query.push(("beforeSeq", seq.to_string()));
    }
    let path = hydra_core::chat::chat_path(&friend_id, "messages");
    let resp = rt
        .api
        .get(&path, &query, ApiOptions::default())
        .map_err(|e| e.to_string())?;
    let page = hydra_core::chat::parse::<hydra_core::chat::ChatMessagesPage>(&resp)
        .unwrap_or_default();

    let mut msgs: Vec<Value> = page
        .messages
        .into_iter()
        .map(|m| {
            let from_me = m.sender_id != friend_id;
            let reply = m.reply_to.as_ref().map(|r| {
                json!({
                    "seq": m.reply_to_seq.unwrap_or(0),
                    "fromMe": r.sender_id != friend_id,
                    "body": r.body,
                    "hidden": r.hidden,
                    "attachmentCount": r.attachment_count.unwrap_or(0),
                })
            });
            let reactions: Vec<Value> = m
                .reactions
                .unwrap_or_default()
                .into_iter()
                .map(|r| {
                    json!({
                        "userId": r.user_id,
                        "fromMe": r.user_id != friend_id,
                        "emoji": r.emoji,
                    })
                })
                .collect();
            json!({
                "seq": m.seq,
                "senderId": m.sender_id,
                "fromMe": from_me,
                "body": m.body,
                "hidden": m.hidden,
                "clientNonce": m.client_nonce,
                "createdAt": m.created_at,
                "replyTo": reply,
                "reactions": reactions,
                "attachments": m.attachments.unwrap_or_default(),
            })
        })
        .collect();
    msgs.sort_by_key(|m| m.get("seq").and_then(Value::as_i64).unwrap_or(0));

    Ok(json!({
        "messages": msgs,
        "hasMore": page.has_more,
        "canSend": page.can_send,
        "lastReadSeq": page.last_read_seq,
        "unreadCount": page.unread_count,
        "isOfficial": false,
    }))
}

fn social_chat_send(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    if !rt.api.is_logged_in() {
        return Err("not_logged_in".into());
    }
    let friend_id = req_str(params, "friendId")?;
    if !hydra_core::chat::is_friend_id(&friend_id) {
        return Err("invalid_friend_id".into());
    }
    let text = req_str(params, "body")?.trim().to_string();
    if text.is_empty() {
        return Err("empty_message".into());
    }
    let client_nonce = str_param(params, "clientNonce")
        .map(str::to_string)
        .unwrap_or_else(|| uuid::Uuid::new_v4().to_string());
    let mut body = json!({
        "body": text,
        "clientNonce": client_nonce,
    });
    if let Some(reply_seq) = params.get("replyToSeq").and_then(Value::as_i64) {
        body["replyToSeq"] = json!(reply_seq);
    }
    let path = hydra_core::chat::chat_path(&friend_id, "messages");
    let resp = rt
        .api
        .post(&path, &body, ApiOptions::default())
        .map_err(|e| e.to_string())?;
    Ok(resp)
}

fn social_chat_mark_read(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    if !rt.api.is_logged_in() {
        return Err("not_logged_in".into());
    }
    let friend_id = req_str(params, "friendId")?;
    let seq = params.get("seq").and_then(Value::as_i64).unwrap_or(0);
    if seq <= 0 {
        return Ok(json!({ "ok": true }));
    }
    if friend_id == hydra_core::chat::OFFICIAL_CHAT_FRIEND_ID {
        let _ = rt.api.post(
            &format!("{}/read", hydra_core::chat::OFFICIAL_MESSAGES_PATH),
            &json!({ "upToSeq": seq }),
            ApiOptions::default(),
        );
        return Ok(json!({ "ok": true }));
    }
    if !hydra_core::chat::is_friend_id(&friend_id) {
        return Err("invalid_friend_id".into());
    }
    let _ = rt.api.post(
        &hydra_core::chat::chat_path(&friend_id, "read"),
        &json!({ "seq": seq }),
        ApiOptions::default(),
    );
    Ok(json!({ "ok": true }))
}

fn social_chat_react(rt: &Arc<AppRuntime>, params: &Value) -> Result<Value, String> {
    if !rt.api.is_logged_in() {
        return Err("not_logged_in".into());
    }
    let friend_id = req_str(params, "friendId")?;
    if !hydra_core::chat::is_friend_id(&friend_id) {
        return Err("invalid_friend_id".into());
    }
    let seq = params
        .get("seq")
        .and_then(Value::as_i64)
        .ok_or_else(|| "missing_param: seq".to_string())?;
    let path = hydra_core::chat::chat_path(&friend_id, &format!("messages/{seq}/reaction"));
    let emoji = str_param(params, "emoji");
    let resp = match emoji {
        Some(e) => rt
            .api
            .put(&path, &json!({ "emoji": e }), ApiOptions::default())
            .map_err(|err| err.to_string())?,
        None => rt
            .api
            .delete(&path, ApiOptions::default())
            .map_err(|err| err.to_string())?,
    };
    Ok(resp)
}

fn strip_html(html: &str) -> String {
    let normalized = html
        .replace("<br>", "\n")
        .replace("<br/>", "\n")
        .replace("<br />", "\n")
        .replace("<BR>", "\n")
        .replace("</p>", "\n\n")
        .replace("</li>", "\n");
    let mut out = String::with_capacity(normalized.len());
    let mut in_tag = false;
    for ch in normalized.chars() {
        match ch {
            '<' => in_tag = true,
            '>' => in_tag = false,
            _ if !in_tag => out.push(ch),
            _ => {}
        }
    }
    out.replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .lines()
        .map(|l| l.split_whitespace().collect::<Vec<_>>().join(" "))
        .filter(|l| !l.is_empty())
        .collect::<Vec<_>>()
        .join("\n")
}
