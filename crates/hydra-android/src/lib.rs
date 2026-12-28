//! JNI entry points for `com.hydralauncher.android.core.HydraNative`.

mod commands;
mod state;
mod torrent_bridge;
mod verify;

use std::any::Any;
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::path::PathBuf;
use std::sync::{Arc, Mutex, OnceLock};

use jni::EnvUnowned;
use jni::objects::{JClass, JObject, JString};
use jni::sys::jstring;
use serde_json::{Value, json};

use crate::state::AppRuntime;

static RUNTIME: OnceLock<Arc<AppRuntime>> = OnceLock::new();
static INIT_LOCK: Mutex<()> = Mutex::new(());

fn panic_payload_msg(payload: Box<dyn Any + Send>) -> String {
    if let Some(s) = payload.downcast_ref::<&str>() {
        (*s).to_string()
    } else if let Some(s) = payload.downcast_ref::<String>() {
        s.clone()
    } else {
        "unknown_panic".to_string()
    }
}

fn jstring_to_string(env: &jni::Env, s: &JString) -> Result<String, String> {
    s.try_to_string(env)
        .map_err(|e| format!("jni_string: {e}"))
}

fn to_jstring(env: &mut jni::Env, value: String) -> Result<jstring, jni::errors::Error> {
    env.new_string(value).map(JString::into_raw)
}

fn ok_envelope(value: Value) -> String {
    json!({ "ok": true, "data": value }).to_string()
}

fn err_envelope(error: impl std::fmt::Display) -> String {
    json!({ "ok": false, "error": error.to_string() }).to_string()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_hydralauncher_android_core_HydraNative_nativeInit(
    mut unowned_env: EnvUnowned,
    _class: JClass,
    context: JObject,
    files_dir: JString,
    cache_dir: JString,
    default_download_dir: JString,
) -> jstring {
    android_logger::init_once(
        android_logger::Config::default()
            .with_max_level(log::LevelFilter::Info)
            .with_tag("HydraRust"),
    );

    unowned_env
        .with_env(|env| -> Result<jstring, jni::errors::Error> {
            let _init_guard = INIT_LOCK.lock().unwrap_or_else(|e| e.into_inner());
            if let Some(rt) = RUNTIME.get() {
                let _ = catch_unwind(AssertUnwindSafe(|| rt.downloads.initialize_torrent()));
                return to_jstring(env, ok_envelope(json!({ "alreadyInitialized": true })));
            }

            // Install rustls ring provider & Android platform TLS verifier before any HTTPS call.
            hydra_store::init_tls();
            if let Err(e) = rustls_platform_verifier::android::init_with_env(env, context) {
                log::error!("rustls-platform-verifier init failed: {e:?}");
                return to_jstring(env, err_envelope(format!("tls_init_failed: {e:?}")));
            }

            let files = match jstring_to_string(env, &files_dir) {
                Ok(s) => PathBuf::from(s),
                Err(e) => return to_jstring(env, err_envelope(e)),
            };
            let cache = match jstring_to_string(env, &cache_dir) {
                Ok(s) => PathBuf::from(s),
                Err(e) => return to_jstring(env, err_envelope(e)),
            };
            let dl = match jstring_to_string(env, &default_download_dir) {
                Ok(s) => PathBuf::from(s),
                Err(e) => return to_jstring(env, err_envelope(e)),
            };

            log::info!(
                "HydraRust init files={} cache={} downloads={}",
                files.display(),
                cache.display(),
                dl.display()
            );

            let out = match catch_unwind(AssertUnwindSafe(|| AppRuntime::start(files, cache, dl))) {
                Ok(Ok(rt)) => {
                    let _ = RUNTIME.set(rt);
                    ok_envelope(json!({
                        "initialized": true,
                        "version": hydra_core::config::app_version(),
                    }))
                }
                Ok(Err(e)) => {
                    log::error!("HydraRust start failed: {e}");
                    err_envelope(e)
                }
                Err(payload) => {
                    let msg = panic_payload_msg(payload);
                    log::error!("HydraRust start PANICKED: {msg}");
                    err_envelope(format!("native_panic: {msg}"))
                }
            };
            to_jstring(env, out)
        })
        .resolve::<jni::errors::ThrowRuntimeExAndDefault>()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_hydralauncher_android_core_HydraNative_nativeCall(
    mut unowned_env: EnvUnowned,
    _class: JClass,
    method: JString,
    params_json: JString,
) -> jstring {
    unowned_env
        .with_env(|env| -> Result<jstring, jni::errors::Error> {
            let Some(rt) = RUNTIME.get() else {
                return to_jstring(env, err_envelope("not_initialized"));
            };
            let method = match jstring_to_string(env, &method) {
                Ok(m) => m,
                Err(e) => return to_jstring(env, err_envelope(e)),
            };
            let params_str = match jstring_to_string(env, &params_json) {
                Ok(s) => s,
                Err(e) => return to_jstring(env, err_envelope(e)),
            };
            let params: Value = if params_str.trim().is_empty() {
                Value::Null
            } else {
                match serde_json::from_str(&params_str) {
                    Ok(v) => v,
                    Err(e) => {
                        return to_jstring(
                            env,
                            err_envelope(format!("invalid_params: {e}")),
                        );
                    }
                }
            };
            let out = match catch_unwind(AssertUnwindSafe(|| {
                commands::dispatch(rt, &method, &params)
            })) {
                Ok(Ok(value)) => ok_envelope(value),
                Ok(Err(err)) => {
                    log::warn!("nativeCall({method}) error: {err}");
                    err_envelope(err)
                }
                Err(payload) => {
                    let msg = panic_payload_msg(payload);
                    log::error!("nativeCall({method}) PANICKED: {msg}");
                    err_envelope(format!("native_panic: {msg}"))
                }
            };
            to_jstring(env, out)
        })
        .resolve::<jni::errors::ThrowRuntimeExAndDefault>()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_hydralauncher_android_core_HydraNative_nativePollEvents(
    mut unowned_env: EnvUnowned,
    _class: JClass,
) -> jstring {
    unowned_env
        .with_env(|env| -> Result<jstring, jni::errors::Error> {
            let Some(rt) = RUNTIME.get() else {
                return to_jstring(env, "[]".to_string());
            };
            let json = match catch_unwind(AssertUnwindSafe(|| {
                let events = rt.drain_events();
                serde_json::to_string(&events).unwrap_or_else(|_| "[]".to_string())
            })) {
                Ok(s) => s,
                Err(payload) => {
                    log::error!("nativePollEvents PANICKED: {}", panic_payload_msg(payload));
                    "[]".to_string()
                }
            };
            to_jstring(env, json)
        })
        .resolve::<jni::errors::ThrowRuntimeExAndDefault>()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_hydralauncher_android_core_HydraNative_nativeShutdown(
    _unowned_env: EnvUnowned,
    _class: JClass,
) {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        if let Some(rt) = RUNTIME.get() {
            rt.downloads.cancel_pending_debrid_preparations();
            rt.downloads.pause_active_for_quit();
            rt.downloads.shutdown_torrent();
        }
    }));
}
