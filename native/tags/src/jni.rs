//! Batas JNI ke Kotlin `com.m.player.data.TagsNative`.
//!
//! Semua entry point mengembalikan `String` error (null = sukses) dan
//! dibungkus catch_unwind supaya panic Rust tidak menyeberang ke JVM.

use crate::{read_cover, read_tags, probe_format, write_tags, Fields};
use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jbyteArray, jstring};
use jni::JNIEnv;
use std::panic::catch_unwind;

fn guard<T>(f: impl FnOnce() -> T, fallback: T) -> T {
    catch_unwind(std::panic::AssertUnwindSafe(f)).unwrap_or(fallback)
}

fn jstr(env: &mut JNIEnv, s: &str) -> jstring {
    match env.new_string(s) {
        Ok(v) => v.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn get_string(env: &mut JNIEnv, s: &JString) -> Option<String> {
    env.get_string(s).ok().map(|v| v.into())
}

/// Nama kelas pemanggil: com.m.player.data.TagsNative
#[no_mangle]
pub extern "system" fn Java_com_m_player_data_TagsNative_nativeProbe(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    path: JString<'_>,
) -> jstring {
    guard(
        || {
            let p = match get_string(&mut env, &path) {
                Some(v) => v,
                None => return std::ptr::null_mut(),
            };
            match probe_format(&p) {
                Ok(v) => jstr(&mut env, &v),
                Err(_) => std::ptr::null_mut(),
            }
        },
        std::ptr::null_mut(),
    )
}

#[no_mangle]
pub extern "system" fn Java_com_m_player_data_TagsNative_nativeRead(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    path: JString<'_>,
) -> jstring {
    guard(
        || {
            let p = match get_string(&mut env, &path) {
                Some(v) => v,
                None => return std::ptr::null_mut(),
            };
            match read_tags(&p) {
                Ok(v) => jstr(&mut env, &v),
                Err(_) => std::ptr::null_mut(),
            }
        },
        std::ptr::null_mut(),
    )
}

#[no_mangle]
pub extern "system" fn Java_com_m_player_data_TagsNative_nativeReadCover(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    path: JString<'_>,
) -> jbyteArray {
    guard(
        || {
            let p = match get_string(&mut env, &path) {
                Some(v) => v,
                None => return std::ptr::null_mut(),
            };
            match read_cover(&p) {
                Ok(Some(bytes)) => match env.byte_array_from_slice(&bytes) {
                    Ok(a) => a.into_raw(),
                    Err(_) => std::ptr::null_mut(),
                },
                _ => std::ptr::null_mut(),
            }
        },
        std::ptr::null_mut(),
    )
}

/// Tulis tag. `json` berisi field yang mau ditulis (null = tidak disentuh),
/// `cover` boleh null, `dropCover` menghapus sampul depan.
/// Kembalian: null = sukses, selain itu pesan error.
#[no_mangle]
pub extern "system" fn Java_com_m_player_data_TagsNative_nativeWrite(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    path: JString<'_>,
    json: JString<'_>,
    cover: JByteArray<'_>,
    cover_mime: JString<'_>,
    drop_cover: bool,
) -> jstring {
    guard(
        || {
            let p = match get_string(&mut env, &path) {
                Some(v) => v,
                None => return jstr(&mut env, "path kosong"),
            };
            let body = get_string(&mut env, &json).unwrap_or_else(|| String::from("{}"));
            let parsed: serde_json::Value = match serde_json::from_str(&body) {
                Ok(v) => v,
                Err(e) => return jstr(&mut env, &format!("json tidak valid: {e}")),
            };
            let field = |key: &str| -> Option<String> {
                parsed
                    .get(key)
                    .and_then(|v| if v.is_null() { None } else { v.as_str().map(|s| s.to_string()) })
            };
            let fields = Fields {
                title: field("title"),
                artist: field("artist"),
                album: field("album"),
                year: field("year"),
                track: field("track"),
                lyrics: field("lyrics"),
            };
            let cover_bytes: Option<Vec<u8>> = if cover.is_null() {
                None
            } else {
                match env.convert_byte_array(&cover) {
                    Ok(v) => Some(v),
                    Err(_) => None,
                }
            };
            let mime = if cover_mime.is_null() {
                None
            } else {
                get_string(&mut env, &cover_mime)
            };
            match write_tags(&p, &fields, cover_bytes.as_deref(), mime.as_deref(), drop_cover) {
                Ok(()) => std::ptr::null_mut(),
                Err(e) => jstr(&mut env, &e),
            }
        },
        std::ptr::null_mut(),
    )
}
