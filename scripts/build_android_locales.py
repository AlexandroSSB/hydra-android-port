#!/usr/bin/env python3
"""Extract curated Desktop Hydra translation keys for all 35 official languages
into android/app/src/main/assets/locales/<code>.json.

Preserves proper nouns (Hydra, Hydra Cloud, DroidDeck, ProtonDB, Steam Deck,
TorBox, Real-Debrid, AllDebrid, Premiumize, FitGirl, DODI, SteamGridDB,
HowLongToBeat, ZArchiver, Wi-Fi).
"""
import json
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC_DIR = ROOT / "assets" / "locales"
OUT_DIR = ROOT / "android" / "app" / "src" / "main" / "assets" / "locales"

LANGUAGES = [
    "pt-BR", "pt-PT", "en", "de", "el", "es", "nl", "fr", "hu", "it",
    "pl", "ru", "tr", "be", "uk", "zh", "id", "ko", "da", "ar",
    "fa", "fi", "ro", "ca", "bg", "kk", "cs", "nb", "et", "uz",
    "sv", "lv", "vi", "ja", "sl",
]

# Exact namespace.key entries harvested from Desktop Hydra's official locales
KEYS = [
    "language_name",
    # Home
    "home.surprise_me",
    "home.no_results",
    "home.start_typing",
    "home.hot",
    "home.weekly",
    "home.achievements",
    "home.see_all_in_catalogue",
    "home.view_game",
    # Sidebar / Navigation
    "sidebar.home",
    "sidebar.catalogue",
    "sidebar.library",
    "sidebar.my_library",
    "sidebar.downloads",
    "sidebar.settings",
    "sidebar.collections",
    "sidebar.favorites",
    "sidebar.notifications",
    "sidebar.friends",
    "sidebar.sign_in",
    "sidebar.filter",
    "sidebar.create",
    "sidebar.create_collection",
    "sidebar.custom_game_modal",
    "sidebar.custom_game_modal_title",
    "sidebar.custom_game_modal_executable_path",
    "sidebar.custom_game_modal_select_executable",
    "sidebar.custom_game_modal_browse",
    "sidebar.custom_game_modal_cancel",
    # Catalogue
    "catalogue.page_load_failed",
    "catalogue.retry_page",
    "catalogue.search",
    "catalogue.developers",
    "catalogue.genres",
    "catalogue.tags",
    "catalogue.publishers",
    "catalogue.protondb",
    "catalogue.download_sources",
    "catalogue.compatibility_requirements",
    "catalogue.protondb_minimum",
    "catalogue.steam_deck_minimum",
    "catalogue.steam_deck_compatible",
    "catalogue.compatibility_any",
    "catalogue.protondb_silver_plus",
    "catalogue.protondb_gold_plus",
    "catalogue.protondb_platinum_only",
    "catalogue.deck_playable_plus",
    "catalogue.deck_verified_only",
    "catalogue.clear_filters",
    "catalogue.release_year",
    "catalogue.release_year_gte",
    "catalogue.release_year_lte",
    "catalogue.sort_by",
    "catalogue.sort_popularity",
    "catalogue.sort_newest",
    "catalogue.sort_oldest",
    "catalogue.sort_title_asc",
    "catalogue.sort_title_desc",
    "catalogue.sort_highest_rating",
    "catalogue.sort_lowest_rating",
    "catalogue.active_filters",
    # Game Details
    "game_details.open_download_options",
    "game_details.download_options_title",
    "game_details.download_now",
    "game_details.add_to_queue",
    "game_details.select_files_to_download",
    "game_details.add_to_library",
    "game_details.already_in_library",
    "game_details.remove_from_library",
    "game_details.about_this_game",
    "game_details.similar_games",
    "game_details.no_similar_games",
    "game_details.minimum",
    "game_details.recommended",
    "game_details.play",
    "game_details.close",
    "game_details.cancel",
    "game_details.remove",
    "game_details.deck_playable",
    "game_details.options",
    "game_details.reviews",
    "game_details.leave_a_review",
    "game_details.no_reviews_yet",
    "game_details.requirements",
    "game_details.controller_support",
    "game_details.rating",
    "game_details.add_to_favorites",
    "game_details.remove_from_favorites",
    "game_details.transfer_game",
    # Downloads
    "downloads.resume",
    "downloads.pause",
    "downloads.paused",
    "downloads.completed",
    "downloads.cancel",
    "downloads.cancel_download",
    "downloads.keep_downloading",
    "downloads.yes_cancel",
    "downloads.remove",
    "downloads.delete",
    "downloads.downloading_metadata",
    "downloads.checking_files",
    "downloads.reconnecting",
    "downloads.seeding",
    "downloads.stop_seeding",
    "downloads.resume_seeding",
    "downloads.options",
    "downloads.extract",
    "downloads.extracting",
    "downloads.install",
    "downloads.download_in_progress",
    "downloads.queued_downloads",
    "downloads.downloads_completed",
    "downloads.queued",
    "downloads.no_downloads_title",
    "downloads.delete_source_archive",
    # Library
    "library.library",
    "library.hidden_games",
    "library.collections",
    "library.grid_view",
    "library.compact_view",
    "library.large_view",
    "library.installed",
    "library.category_all",
    "library.sort_by",
    "library.sort_title_asc",
    "library.sort_title_desc",
    "library.sort_most_played",
    "library.sort_installed_first",
    "library.rename_collection",
    # Achievements
    "achievement.your_achievements",
    "achievement.all_achievements",
    "achievement.unlocked",
    "achievement.locked",
    "achievement.hidden_achievement",
    "achievement.search_achievements",
    "achievement.no_achievements_found",
    "achievement.hydra_points",
    "achievement.earned_points",
    # Settings
    "settings.general",
    "settings.behavior",
    "settings.debrid",
    "settings.debrid_services",
    "settings.download_sources",
    "settings.language",
    "settings.account",
    "settings.appearance",
    "settings.privacy",
    "settings.public",
    "settings.private",
    "settings.friends_only",
    "settings.blocked_users",
    "settings.no_users_blocked",
    "settings.notifications",
    "settings.downloads_path",
    "settings.add_download_source",
    "settings.sync_download_sources",
    "settings.remove_download_source",
    "settings.download_source_matched",
    "settings.download_source_pending_matching",
    "settings.download_source_failed",
    "settings.seed_after_download_complete",
    "settings.extract_files_by_default",
    "settings.delete_archive_files_after_extraction",
    "settings.max_download_speed_unlimited",
    "settings.global_trackers",
    "settings.enable_download_notifications",
    "settings.enable_new_download_options_badges",
    "settings.updates",
    "settings.steam_sign_in",
    "settings.integration_sync",
    "settings.clear_themes",
    # Friends / Profile / Modal / Notifications
    "friends_window.your_friend_code",
    "friends_window.copy_friend_code",
    "friends_window.copied",
    "friends_window.close",
    "modal.close",
    "notifications.download_complete",
    "notifications_page.title",
    "notifications_page.empty_title",
    "notifications_page.clear_all",
    "app.successfully_signed_in",
    "app_shell.your_library",
    "app_shell.favorites",
    "user_profile.badges",
]

EMOJI_PREFIX = re.compile(r"^[\U0001F300-\U0001FAFF\u2600-\u27BF\uFE0F]+\s*")


def lookup(data: dict, dotted: str) -> str | None:
    if "." not in dotted:
        v = data.get(dotted)
        return v if isinstance(v, str) and v.strip() else None
    ns, key = dotted.split(".", 1)
    sect = data.get(ns)
    if isinstance(sect, dict):
        v = sect.get(key)
        if isinstance(v, str) and v.strip():
            # Keep clean text without raw leading emojis on section titles
            if dotted in ("home.weekly", "home.achievements", "home.hot"):
                v = EMOJI_PREFIX.sub("", v).strip()
            return v
    return None


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    en_data = json.loads((SRC_DIR / "en" / "translation.json").read_text(encoding="utf-8"))
    manifest = []
    total_bytes = 0

    for code in LANGUAGES:
        src = SRC_DIR / code / "translation.json"
        if not src.exists():
            raise SystemExit(f"Missing locale file: {src}")
        data = json.loads(src.read_text(encoding="utf-8"))
        out: dict[str, str] = {}
        matched = 0
        for k in KEYS:
            val = lookup(data, k)
            if val is not None:
                out[k] = val
                matched += 1
            else:
                fb = lookup(en_data, k)
                if fb is not None and code == "en":
                    out[k] = fb
        name = out.get("language_name", code)
        manifest.append({"code": code, "name": name, "rtl": code in ("ar", "fa")})
        encoded = json.dumps(out, ensure_ascii=False, separators=(",", ":"))
        (OUT_DIR / f"{code}.json").write_text(encoded, encoding="utf-8")
        total_bytes += len(encoded.encode("utf-8"))

    (OUT_DIR / "index.json").write_text(
        json.dumps(manifest, ensure_ascii=False, separators=(",", ":")),
        encoding="utf-8",
    )
    print(f"Generated {len(LANGUAGES)} locale files in {OUT_DIR} ({total_bytes / 1024:.1f} KB total)")


if __name__ == "__main__":
    main()
