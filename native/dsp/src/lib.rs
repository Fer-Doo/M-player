//! Mesin DSP Rust untuk Mplayer: EQ parametrik rantai biquad (RBJ Audio EQ
//! Cookbook), sampai 10 band, preamp, f32 interleaved, tanpa alokasi di
//! jalur audio.
//!
//! Parameter ditulis dari thread UI lewat [`Shared`] (snapshot + nomor versi
//! atomik); thread audio hanya membaca versi dan menyalin snapshot bila
//! berubah. Koefisien dihaluskan per sampel menuju target (~10 ms) agar
//! geser slider tidak crackle. State filter f64 (direct form II transposed)
//! supaya band rendah (31 Hz) stabil di sample rate tinggi.

use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Mutex};

pub mod jni;

pub const MAX_BANDS: usize = 10;
pub const MAX_CHANNELS: usize = 8;

#[derive(Clone, Copy, Debug, PartialEq)]
pub enum BandKind {
    Peaking,
    LowShelf,
    HighShelf,
}

#[derive(Clone, Copy, Debug)]
pub struct Band {
    pub kind: BandKind,
    pub freq_hz: f32,
    pub gain_db: f32,
    pub q: f32,
}

impl Default for Band {
    fn default() -> Self {
        Self { kind: BandKind::Peaking, freq_hz: 1000.0, gain_db: 0.0, q: 1.0 }
    }
}

#[derive(Clone, Copy, Debug)]
pub struct Params {
    pub enabled: bool,
    pub preamp_db: f32,
    pub bands: [Band; MAX_BANDS],
}

impl Default for Params {
    fn default() -> Self {
        Self { enabled: false, preamp_db: 0.0, bands: [Band::default(); MAX_BANDS] }
    }
}

/// Snapshot parameter bersama UI <-> audio. Mutex hanya disentuh saat
/// parameter berubah (UI) dan sekali per buffer audio bila versi berubah;
/// tidak pernah dipegang selama pemrosesan sampel.
pub struct Shared {
    params: Mutex<Params>,
    version: AtomicU64,
}

impl Shared {
    pub fn new() -> Arc<Self> {
        Arc::new(Self { params: Mutex::new(Params::default()), version: AtomicU64::new(0) })
    }

    pub fn set(&self, p: Params) {
        if let Ok(mut g) = self.params.lock() {
            *g = p;
        }
        self.version.fetch_add(1, Ordering::Release);
    }

    /// Snapshot tanpa pernah memblokir thread audio: bila UI sedang
    /// menulis parameter, kembalikan None dan engine memakai parameter
    /// lama satu buffer lagi (versi belum ditandai terlihat).
    fn snapshot(&self) -> Option<Params> {
        self.params.try_lock().ok().map(|g| *g)
    }
}

/// Koefisien biquad ternormalisasi [b0, b1, b2, a1, a2] (a0 = 1).
type Coeffs = [f64; 5];
const IDENTITY: Coeffs = [1.0, 0.0, 0.0, 0.0, 0.0];

fn coeffs_for(band: &Band, sample_rate: f64) -> Coeffs {
    let gain = band.gain_db.clamp(-24.0, 24.0) as f64;
    if gain.abs() < 0.01 || sample_rate <= 0.0 {
        return IDENTITY;
    }
    let freq = (band.freq_hz as f64).clamp(10.0, sample_rate * 0.45);
    let q = (band.q as f64).clamp(0.1, 18.0);
    let a = 10f64.powf(gain / 40.0);
    let w0 = 2.0 * std::f64::consts::PI * freq / sample_rate;
    let (sin_w, cos_w) = w0.sin_cos();
    let alpha = sin_w / (2.0 * q);
    let (b0, b1, b2, a0, a1, a2) = match band.kind {
        BandKind::Peaking => (
            1.0 + alpha * a,
            -2.0 * cos_w,
            1.0 - alpha * a,
            1.0 + alpha / a,
            -2.0 * cos_w,
            1.0 - alpha / a,
        ),
        BandKind::LowShelf => {
            let s = 2.0 * a.sqrt() * alpha;
            (
                a * ((a + 1.0) - (a - 1.0) * cos_w + s),
                2.0 * a * ((a - 1.0) - (a + 1.0) * cos_w),
                a * ((a + 1.0) - (a - 1.0) * cos_w - s),
                (a + 1.0) + (a - 1.0) * cos_w + s,
                -2.0 * ((a - 1.0) + (a + 1.0) * cos_w),
                (a + 1.0) + (a - 1.0) * cos_w - s,
            )
        }
        BandKind::HighShelf => {
            let s = 2.0 * a.sqrt() * alpha;
            (
                a * ((a + 1.0) + (a - 1.0) * cos_w + s),
                -2.0 * a * ((a - 1.0) + (a + 1.0) * cos_w),
                a * ((a + 1.0) + (a - 1.0) * cos_w - s),
                (a + 1.0) - (a - 1.0) * cos_w + s,
                2.0 * ((a - 1.0) - (a + 1.0) * cos_w),
                (a + 1.0) - (a - 1.0) * cos_w - s,
            )
        }
    };
    [b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0]
}

pub struct Engine {
    shared: Arc<Shared>,
    seen_version: u64,
    sample_rate: f64,
    enabled: bool,
    coeffs: [Coeffs; MAX_BANDS],
    target: [Coeffs; MAX_BANDS],
    preamp: f64,
    preamp_target: f64,
    /// State DF-II transposed per [channel][band] = [z1, z2].
    state: [[[f64; 2]; MAX_BANDS]; MAX_CHANNELS],
}

impl Engine {
    pub fn new(shared: Arc<Shared>) -> Self {
        Self {
            shared,
            seen_version: u64::MAX,
            sample_rate: 0.0,
            enabled: false,
            coeffs: [IDENTITY; MAX_BANDS],
            target: [IDENTITY; MAX_BANDS],
            preamp: 1.0,
            preamp_target: 1.0,
            state: [[[0.0; 2]; MAX_BANDS]; MAX_CHANNELS],
        }
    }

    pub fn reset(&mut self) {
        self.state = [[[0.0; 2]; MAX_BANDS]; MAX_CHANNELS];
    }

    fn refresh(&mut self, sample_rate: f64) {
        let version = self.shared.version.load(Ordering::Acquire);
        if version == self.seen_version && sample_rate == self.sample_rate {
            return;
        }
        let p = match self.shared.snapshot() {
            Some(p) => p,
            None => return, // UI sedang menulis; coba lagi buffer berikut
        };
        self.seen_version = version;
        self.sample_rate = sample_rate;
        self.enabled = p.enabled;
        self.preamp_target = 10f64.powf(p.preamp_db.clamp(-24.0, 24.0) as f64 / 20.0);
        for i in 0..MAX_BANDS {
            self.target[i] = if p.enabled { coeffs_for(&p.bands[i], sample_rate) } else { IDENTITY };
        }
        if !p.enabled {
            self.preamp_target = 1.0;
        }
    }

    /// Proses interleaved f32 di tempat. Tanpa alokasi, tanpa lock selama
    /// sampel diproses.
    pub fn process_f32(&mut self, buf: &mut [f32], channels: usize, sample_rate: u32) {
        let channels = channels.clamp(1, MAX_CHANNELS);
        self.refresh(sample_rate as f64);
        // Jalur cepat: mati dan koefisien sudah identitas -> jangan sentuh.
        if !self.enabled
            && self.coeffs == [IDENTITY; MAX_BANDS]
            && (self.preamp - 1.0).abs() < 1e-9
        {
            return;
        }
        // Konstanta penghalusan ~10 ms pada 48 kHz, diskalakan sample rate.
        let smooth = (480.0 / sample_rate.max(1) as f64).clamp(0.0002, 0.05);
        for frame in buf.chunks_exact_mut(channels) {
            self.preamp += (self.preamp_target - self.preamp) * smooth;
            for i in 0..MAX_BANDS {
                for k in 0..5 {
                    self.coeffs[i][k] += (self.target[i][k] - self.coeffs[i][k]) * smooth;
                }
            }
            for (ch, sample) in frame.iter_mut().enumerate() {
                let mut x = *sample as f64 * self.preamp;
                for i in 0..MAX_BANDS {
                    let c = self.coeffs[i];
                    if c == IDENTITY {
                        continue;
                    }
                    let z = &mut self.state[ch][i];
                    let y = c[0] * x + z[0];
                    z[0] = c[1] * x - c[3] * y + z[1];
                    z[1] = c[2] * x - c[4] * y;
                    x = y;
                }
                // Pengaman terakhir saja; headroom limiter di sisi Kotlin
                // yang menjaga puncak, ini hanya anti-overflow format PCM.
                *sample = x.clamp(-1.0, 1.0) as f32;
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn engine_with(bands: [Band; MAX_BANDS], preamp_db: f32) -> Engine {
        let shared = Shared::new();
        shared.set(Params { enabled: true, preamp_db, bands });
        let mut e = Engine::new(shared);
        // Panaskan penghalusan koefisien sampai konvergen.
        let mut warm = vec![0.0f32; 48_000];
        e.process_f32(&mut warm, 1, 48_000);
        e.reset();
        e
    }

    fn sine_rms(e: &mut Engine, freq: f64, amp: f32) -> f64 {
        let n = 48_000;
        let mut buf: Vec<f32> = (0..n)
            .map(|i| amp * (2.0 * std::f64::consts::PI * freq * i as f64 / 48_000.0).sin() as f32)
            .collect();
        e.process_f32(&mut buf, 1, 48_000);
        let tail = &buf[n / 2..];
        (tail.iter().map(|s| (*s as f64).powi(2)).sum::<f64>() / tail.len() as f64).sqrt()
    }

    #[test]
    fn flat_is_identity() {
        let mut e = engine_with([Band::default(); MAX_BANDS], 0.0);
        let mut buf: Vec<f32> = (0..4096).map(|i| (i as f32 / 4096.0) - 0.5).collect();
        let orig = buf.clone();
        e.process_f32(&mut buf, 2, 44_100);
        assert_eq!(buf, orig);
    }

    #[test]
    fn disabled_is_identity() {
        let shared = Shared::new();
        let mut bands = [Band::default(); MAX_BANDS];
        bands[0].gain_db = 12.0;
        shared.set(Params { enabled: false, preamp_db: 6.0, bands });
        let mut e = Engine::new(shared);
        let mut buf = vec![0.25f32; 1024];
        e.process_f32(&mut buf, 2, 48_000);
        assert!(buf.iter().all(|s| *s == 0.25));
    }

    #[test]
    fn peaking_gain_at_center() {
        let mut bands = [Band::default(); MAX_BANDS];
        bands[0] = Band { kind: BandKind::Peaking, freq_hz: 1000.0, gain_db: 6.0, q: 1.0 };
        let mut e = engine_with(bands, 0.0);
        let rms = sine_rms(&mut e, 1000.0, 0.25);
        let expected = 0.25 / std::f64::consts::SQRT_2 * 10f64.powf(6.0 / 20.0);
        assert!((rms / expected - 1.0).abs() < 0.03, "rms={rms} expected={expected}");
        // Jauh dari pusat: hampir tidak berubah.
        let mut e2 = engine_with(bands, 0.0);
        let rms_far = sine_rms(&mut e2, 60.0, 0.25);
        let flat = 0.25 / std::f64::consts::SQRT_2;
        assert!((rms_far / flat - 1.0).abs() < 0.05, "rms_far={rms_far}");
    }

    #[test]
    fn low_shelf_boosts_bass_not_treble() {
        let mut bands = [Band::default(); MAX_BANDS];
        bands[0] = Band { kind: BandKind::LowShelf, freq_hz: 100.0, gain_db: 8.0, q: 0.707 };
        let mut e = engine_with(bands, 0.0);
        let bass = sine_rms(&mut e, 40.0, 0.2);
        let flat = 0.2 / std::f64::consts::SQRT_2;
        assert!(bass / flat > 2.0, "bass ratio {}", bass / flat);
        let mut e2 = engine_with(bands, 0.0);
        let treble = sine_rms(&mut e2, 8000.0, 0.2);
        assert!((treble / flat - 1.0).abs() < 0.05, "treble ratio {}", treble / flat);
    }

    #[test]
    fn preamp_scales() {
        let mut e = engine_with([Band::default(); MAX_BANDS], -6.0);
        let rms = sine_rms(&mut e, 1000.0, 0.5);
        let expected = 0.5 / std::f64::consts::SQRT_2 * 10f64.powf(-6.0 / 20.0);
        assert!((rms / expected - 1.0).abs() < 0.02, "rms={rms} expected={expected}");
    }

    #[test]
    fn impulse_decays_and_stays_finite() {
        let mut bands = [Band::default(); MAX_BANDS];
        for (i, b) in bands.iter_mut().enumerate() {
            *b = Band {
                kind: BandKind::Peaking,
                freq_hz: 31.0 * 2f32.powi(i as i32),
                gain_db: if i % 2 == 0 { 12.0 } else { -12.0 },
                q: 4.0,
            };
        }
        let mut e = engine_with(bands, 0.0);
        let mut buf = vec![0.0f32; 96_000];
        buf[0] = 0.9;
        e.process_f32(&mut buf, 1, 48_000);
        assert!(buf.iter().all(|s| s.is_finite() && s.abs() <= 1.0));
        let tail_max = buf[90_000..].iter().fold(0.0f32, |m, s| m.max(s.abs()));
        assert!(tail_max < 1e-3, "tail_max={tail_max}");
    }

    /// Reproduksi kasus Surat: preset HD 600 (gain resample 10 band),
    /// preamp efektif -9 dB (preset -3, headroom limiter+bass), stereo
    /// 44.1 kHz, 10 detik, chunk pola AAC 1024 frame. Output harus
    /// tetap terdengar (RMS jauh dari nol), finite, dan tidak meluruh
    /// jadi senyap setelah beberapa detik.
    #[test]
    fn long_run_hd600_preset_stays_audible() {
        let gains = [4.0f32, 2.5, 1.0, 1.0, 0.5, 1.0, 1.5, 2.0, 1.0, 1.0];
        let freqs = [31.0f32, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0];
        let mut bands = [Band::default(); MAX_BANDS];
        for i in 0..MAX_BANDS {
            bands[i] = Band {
                kind: if i == 0 { BandKind::LowShelf } else if i == 9 { BandKind::HighShelf } else { BandKind::Peaking },
                freq_hz: freqs[i], gain_db: gains[i], q: 1.41,
            };
        }
        let shared = Shared::new();
        shared.set(Params { enabled: true, preamp_db: -9.0, bands });
        let mut e = Engine::new(shared);
        let total_frames = 44_100 * 10;
        let mut rms_per_sec = Vec::new();
        let mut done = 0usize;
        let mut acc = 0.0f64;
        let mut acc_n = 0usize;
        while done < total_frames {
            let n = 1024.min(total_frames - done);
            let mut buf = vec![0.0f32; n * 2];
            for f in 0..n {
                let t = (done + f) as f64 / 44_100.0;
                let v = 0.3 * (2.0 * std::f64::consts::PI * 220.0 * t).sin()
                    + 0.2 * (2.0 * std::f64::consts::PI * 880.0 * t).sin();
                buf[f * 2] = v as f32;
                buf[f * 2 + 1] = v as f32;
            }
            e.process_f32(&mut buf, 2, 44_100);
            assert!(buf.iter().all(|s| s.is_finite()));
            for s in &buf { acc += (*s as f64).powi(2); acc_n += 1; }
            done += n;
            if done % 44_100 < 1024 && acc_n > 0 {
                rms_per_sec.push((acc / acc_n as f64).sqrt());
                acc = 0.0; acc_n = 0;
            }
        }
        assert!(rms_per_sec.len() >= 9, "detik terukur: {}", rms_per_sec.len());
        for (i, rms) in rms_per_sec.iter().enumerate() {
            assert!(*rms > 0.02, "detik {i} RMS meluruh: {rms}");
        }
    }

    #[test]
    fn stereo_channels_independent() {
        let mut bands = [Band::default(); MAX_BANDS];
        bands[0] = Band { kind: BandKind::Peaking, freq_hz: 1000.0, gain_db: 6.0, q: 1.0 };
        let mut e = engine_with(bands, 0.0);
        // Kiri sine, kanan diam: kanan harus tetap diam.
        let mut buf = vec![0.0f32; 8192];
        for i in 0..4096 {
            buf[i * 2] = 0.25 * (2.0 * std::f64::consts::PI * 1000.0 * i as f64 / 48_000.0).sin() as f32;
        }
        e.process_f32(&mut buf, 2, 48_000);
        assert!(buf.iter().skip(1).step_by(2).all(|s| *s == 0.0));
    }
}
