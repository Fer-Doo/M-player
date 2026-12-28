//! Batas JNI ke Kotlin `com.m.player.RustDsp`.
//!
//! Aturan keamanan batas (skill android-jni-security): semua panjang dan
//! offset divalidasi terhadap kapasitas buffer sebelum pointer disentuh,
//! tidak ada JNIEnv yang disimpan lintas thread, tidak ada referensi global,
//! dan setiap entry point dibungkus catch_unwind agar panic Rust tidak
//! menyeberang ke JVM.

use crate::{Band, BandKind, Engine, Params, Shared, MAX_BANDS};
use jni::objects::{JByteBuffer, JClass, JFloatArray};
use jni::sys::{jboolean, jint, jlong};
use jni::JNIEnv;
use std::panic::catch_unwind;
use std::sync::Arc;

fn guard<T: Default>(f: impl FnOnce() -> T) -> T {
    catch_unwind(std::panic::AssertUnwindSafe(f)).unwrap_or_default()
}

#[no_mangle]
pub extern "system" fn Java_com_m_player_RustDsp_nativeCreateShared(
    _env: JNIEnv,
    _class: JClass,
) -> jlong {
    guard(|| Arc::into_raw(Shared::new()) as jlong)
}

#[no_mangle]
pub extern "system" fn Java_com_m_player_RustDsp_nativeDestroyShared(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    guard(|| {
        if handle != 0 {
            // SAFETY: handle berasal dari nativeCreateShared dan Kotlin
            // menjamin destroy dipanggil sekali, setelah engine dilepas.
            drop(unsafe { Arc::from_raw(handle as *const Shared) });
        }
    })
}

/// bands: FloatArray 40 elemen = 10 x [kind, freqHz, gainDb, q].
/// kind: 0 peaking, 1 low shelf, 2 high shelf.
#[no_mangle]
pub extern "system" fn Java_com_m_player_RustDsp_nativeSetParams(
    env: JNIEnv,
    _class: JClass,
    handle: jlong,
    enabled: jboolean,
    preamp_db: f32,
    bands: JFloatArray,
) {
    guard(|| {
        if handle == 0 {
            return;
        }
        let mut raw = [0f32; MAX_BANDS * 4];
        if env.get_float_array_region(&bands, 0, &mut raw).is_err() {
            let _ = env.exception_clear();
            return;
        }
        let mut parsed = [Band::default(); MAX_BANDS];
        for i in 0..MAX_BANDS {
            let kind = match raw[i * 4] as i32 {
                1 => BandKind::LowShelf,
                2 => BandKind::HighShelf,
                _ => BandKind::Peaking,
            };
            parsed[i] = Band {
                kind,
                freq_hz: raw[i * 4 + 1],
                gain_db: raw[i * 4 + 2],
                q: raw[i * 4 + 3],
            };
        }
        // SAFETY: handle hidup selama Kotlin memegangnya; Arc::from_raw
        // tidak dipakai di sini, hanya pinjam referensi.
        let shared = unsafe { &*(handle as *const Shared) };
        shared.set(Params { enabled: enabled != 0, preamp_db, bands: parsed });
    })
}

#[no_mangle]
pub extern "system" fn Java_com_m_player_RustDsp_nativeCreateEngine(
    _env: JNIEnv,
    _class: JClass,
    shared_handle: jlong,
) -> jlong {
    guard(|| {
        if shared_handle == 0 {
            return 0;
        }
        // SAFETY: sama seperti nativeSetParams; clone Arc agar engine
        // memegang kepemilikannya sendiri.
        let shared = unsafe { Arc::from_raw(shared_handle as *const Shared) };
        let engine = Box::new(Engine::new(Arc::clone(&shared)));
        std::mem::forget(shared);
        Box::into_raw(engine) as jlong
    })
}

#[no_mangle]
pub extern "system" fn Java_com_m_player_RustDsp_nativeDestroyEngine(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    guard(|| {
        if handle != 0 {
            // SAFETY: handle dari nativeCreateEngine, destroy sekali.
            drop(unsafe { Box::from_raw(handle as *mut Engine) });
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_m_player_RustDsp_nativeReset(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    guard(|| {
        if handle != 0 {
            // SAFETY: engine hanya disentuh thread audio (process/reset).
            unsafe { &mut *(handle as *mut Engine) }.reset();
        }
    })
}

/// Proses PCM di tempat pada direct ByteBuffer.
/// encoding: 0 = PCM16, 1 = PCM24, 2 = PCM32, 3 = float32 (little-endian).
#[no_mangle]
pub extern "system" fn Java_com_m_player_RustDsp_nativeProcess(
    env: JNIEnv,
    _class: JClass,
    handle: jlong,
    buffer: JByteBuffer,
    offset: jint,
    length: jint,
    channels: jint,
    encoding: jint,
    sample_rate: jint,
) {
    guard(|| {
        if handle == 0 || offset < 0 || length <= 0 || channels <= 0 || sample_rate <= 0 {
            return;
        }
        let capacity = match env.get_direct_buffer_capacity(&buffer) {
            Ok(c) => c,
            Err(_) => return,
        };
        let (offset, length) = (offset as usize, length as usize);
        if offset.checked_add(length).map_or(true, |end| end > capacity) {
            return;
        }
        let addr = match env.get_direct_buffer_address(&buffer) {
            Ok(a) if !a.is_null() => a,
            _ => return,
        };
        // SAFETY: offset+length sudah divalidasi terhadap kapasitas direct
        // buffer; Kotlin menjamin buffer tidak dipakai bersamaan di thread
        // lain selama queueInput (kontrak AudioProcessor Media3).
        let bytes = unsafe { std::slice::from_raw_parts_mut(addr.add(offset), length) };
        let engine = unsafe { &mut *(handle as *mut Engine) };
        process_pcm(engine, bytes, channels as usize, encoding, sample_rate as u32);
    })
}

fn process_pcm(engine: &mut Engine, bytes: &mut [u8], channels: usize, encoding: jint, sr: u32) {
    let bps = match encoding {
        0 => 2,
        1 => 3,
        2 | 3 => 4,
        _ => return,
    };
    let frames = bytes.len() / (bps * channels.max(1));
    if frames == 0 {
        return;
    }
    // Konversi per blok kecil di stack: tanpa alokasi di jalur audio.
    const BLOCK_FRAMES: usize = 1024;
    let mut block = [0f32; BLOCK_FRAMES * crate::MAX_CHANNELS];
    let ch = channels.min(crate::MAX_CHANNELS);
    let mut done = 0usize;
    while done < frames {
        let n = (frames - done).min(BLOCK_FRAMES);
        for f in 0..n {
            for c in 0..channels {
                let i = ((done + f) * channels + c) * bps;
                let v = match encoding {
                    0 => i16::from_le_bytes([bytes[i], bytes[i + 1]]) as f32 / 32768.0,
                    1 => {
                        let v = (bytes[i] as i32)
                            | ((bytes[i + 1] as i32) << 8)
                            | ((bytes[i + 2] as i32) << 16);
                        let v = if v & 0x80_0000 != 0 { v - 0x100_0000 } else { v };
                        v as f32 / 8_388_608.0
                    }
                    2 => i32::from_le_bytes([bytes[i], bytes[i + 1], bytes[i + 2], bytes[i + 3]])
                        as f32
                        / 2_147_483_648.0,
                    _ => f32::from_le_bytes([bytes[i], bytes[i + 1], bytes[i + 2], bytes[i + 3]]),
                };
                if c < ch {
                    block[f * ch + c] = v;
                }
            }
        }
        engine.process_f32(&mut block[..n * ch], ch, sr);
        for f in 0..n {
            for c in 0..ch {
                let i = ((done + f) * channels + c) * bps;
                let raw = block[f * ch + c];
                let v = if raw.is_finite() { raw.clamp(-1.0, 1.0) } else { 0.0 };
                match encoding {
                    0 => bytes[i..i + 2]
                        .copy_from_slice(&((v * 32767.0).round() as i16).to_le_bytes()),
                    1 => {
                        let s = (v * 8_388_607.0).round() as i32;
                        bytes[i] = s as u8;
                        bytes[i + 1] = (s >> 8) as u8;
                        bytes[i + 2] = (s >> 16) as u8;
                    }
                    2 => bytes[i..i + 4]
                        .copy_from_slice(&((v * 2_147_483_647.0).round() as i32).to_le_bytes()),
                    _ => bytes[i..i + 4].copy_from_slice(&v.to_le_bytes()),
                }
            }
        }
        done += n;
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{Band, BandKind, Params};

    fn pcm16_engine() -> Engine {
        let shared = Shared::new();
        let mut bands = [Band::default(); MAX_BANDS];
        bands[0] = Band { kind: BandKind::LowShelf, freq_hz: 100.0, gain_db: 6.0, q: 0.707 };
        bands[5] = Band { kind: BandKind::Peaking, freq_hz: 1000.0, gain_db: -4.0, q: 1.41 };
        shared.set(Params { enabled: true, preamp_db: -2.0, bands });
        Engine::new(shared)
    }

    fn sine_pcm16(frames: usize) -> Vec<u8> {
        let mut out = Vec::with_capacity(frames * 4);
        for i in 0..frames {
            let v = (0.4 * (2.0 * std::f64::consts::PI * 440.0 * i as f64 / 44_100.0).sin()
                * 32767.0) as i16;
            out.extend_from_slice(&v.to_le_bytes());
            out.extend_from_slice(&v.to_le_bytes());
        }
        out
    }

    /// Pola Media3: buffer kecil berurutan (frame AAC 1024, lalu chunk
    /// ganjil) harus menghasilkan keluaran identik dengan satu buffer besar.
    #[test]
    fn chunked_buffers_match_whole_buffer() {
        let input = sine_pcm16(44_100);
        let mut whole = input.clone();
        process_pcm(&mut pcm16_engine(), &mut whole, 2, 0, 44_100);

        let mut chunked = input.clone();
        let mut e = pcm16_engine();
        let mut offset = 0usize;
        for chunk_frames in [1024usize, 1024, 512, 1, 7, 4096, 333] {
            let len = (chunk_frames * 4).min(chunked.len() - offset);
            process_pcm(&mut e, &mut chunked[offset..offset + len], 2, 0, 44_100);
            offset += len;
        }
        process_pcm(&mut e, &mut chunked[offset..], 2, 0, 44_100);
        assert_eq!(whole, chunked);
        assert_ne!(whole, input, "EQ aktif harus mengubah sampel");
    }

    /// Byte sisa frame parsial tidak disentuh dan tidak panik.
    #[test]
    fn partial_frame_bytes_untouched() {
        let mut buf = sine_pcm16(100);
        buf.extend_from_slice(&[0xAB, 0xCD]);
        let tail = buf[400..].to_vec();
        process_pcm(&mut pcm16_engine(), &mut buf, 2, 0, 44_100);
        assert_eq!(&buf[400..], &tail[..]);
    }

    /// Buffer kosong / lebih kecil dari satu frame: no-op.
    #[test]
    fn tiny_buffers_noop() {
        let mut e = pcm16_engine();
        let mut empty: Vec<u8> = Vec::new();
        process_pcm(&mut e, &mut empty, 2, 0, 44_100);
        let mut tiny = vec![1u8, 2, 3];
        process_pcm(&mut e, &mut tiny, 2, 0, 44_100);
        assert_eq!(tiny, vec![1, 2, 3]);
    }
}
