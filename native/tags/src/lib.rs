//! Baca/tulis tag dan sampul lewat lofty untuk Mplayer.
//!
//! Ini pelengkap jaudiotagger (jalur utama aplikasi) dan TagLib: dipakai
//! hanya untuk format yang tidak ditangani keduanya, mis. APE, WavPack,
//! AIFF, DSF, Musepack, Speex, dan AAC ADTS.
//!
//! Aturan keamanan yang sama dengan batas JNI DSP: tidak ada JNIEnv yang
//! disimpan, tidak ada referensi global, setiap entry point dibungkus
//! catch_unwind, dan semua berkas dibuka lewat jalur yang diberikan Kotlin
//! (selalu salinan sementara, bukan berkas asli pengguna).

use lofty::config::WriteOptions;
use lofty::file::{FileType, TaggedFile, TaggedFileExt};
use lofty::picture::{MimeType, Picture, PictureType};
use lofty::probe::Probe;
use lofty::tag::{Accessor, ItemKey, Tag, TagExt};
use lofty::tag::items::Timestamp;

mod jni;

/// Field teks yang bisa dibaca/ditulis. `None` di sisi Kotlin berarti
/// "jangan sentuh field ini", jadi penulisan bersifat tambal, bukan ganti.
#[derive(Default)]
pub struct Fields {
    pub title: Option<String>,
    pub artist: Option<String>,
    pub album: Option<String>,
    pub year: Option<String>,
    pub track: Option<String>,
    pub lyrics: Option<String>,
}

fn open(path: &str) -> Result<TaggedFile, String> {
    let probe = Probe::open(path).map_err(|e| format!("tidak bisa membuka berkas: {e}"))?;
    probe.read().map_err(|e| format!("tag tidak bisa dibaca: {e}"))
}

fn first_tag(tagged: &TaggedFile) -> Option<&Tag> {
    tagged.primary_tag().or_else(|| tagged.first_tag())
}

/// Tag untuk ditulis: pakai tag yang sudah ada, atau buat baru sesuai
/// jenis tag bawaan berkas supaya tidak menulis format tag yang salah.
fn tag_for_write(tagged: &mut TaggedFile) -> Result<&mut Tag, String> {
    if tagged.primary_tag_mut().is_none() {
        let ty = tagged.primary_tag_type();
        tagged.insert_tag(Tag::new(ty));
    }
    tagged
        .primary_tag_mut()
        .ok_or_else(|| String::from("berkas tidak punya tempat tag yang bisa ditulis"))
}

fn tag_type_of(file_type: FileType) -> &'static str {
    match file_type {
        FileType::Aac => "aac",
        FileType::Aiff => "aiff",
        FileType::Ape => "ape",
        FileType::Flac => "flac",
        FileType::Mpeg => "mp3",
        FileType::Mp4 => "mp4",
        FileType::Mpc => "mpc",
        FileType::Opus => "opus",
        FileType::Vorbis => "ogg",
        FileType::Dsf => "dsf",
        FileType::Dff => "dff",
        FileType::Speex => "speex",
        FileType::Wav => "wav",
        FileType::WavPack => "wv",
        FileType::Custom(_) => "lain",
        _ => "lain",
    }
}

fn year_of(tag: &Tag) -> Option<String> {
    if let Some(t) = tag.get_string(ItemKey::Year) {
        let digits: String = t.chars().take_while(|c| c.is_ascii_digit()).collect();
        if !digits.is_empty() {
            return Some(digits);
        }
    }
    tag.get_string(ItemKey::RecordingDate)
        .map(|t| t.chars().take_while(|c| c.is_ascii_digit()).collect::<String>())
        .filter(|s| !s.is_empty())
}

fn lyrics_of(tag: &Tag) -> Option<String> {
    tag.get_string(ItemKey::Lyrics)
        .or_else(|| tag.get_string(ItemKey::UnsyncLyrics))
        .map(|s| s.to_string())
        .filter(|s| !s.trim().is_empty())
}

fn year_timestamp(year: u16) -> Timestamp {
    Timestamp {
        year,
        month: None,
        day: None,
        hour: None,
        minute: None,
        second: None,
    }
}

fn apply_fields(tag: &mut Tag, f: &Fields) {
    if let Some(v) = &f.title {
        tag.set_title(v.clone());
    }
    if let Some(v) = &f.artist {
        tag.set_artist(v.clone());
    }
    if let Some(v) = &f.album {
        tag.set_album(v.clone());
    }
    if let Some(v) = &f.year {
        match v.trim().parse::<u16>() {
            Ok(y) if y > 0 => tag.set_date(year_timestamp(y)),
            _ => {
                tag.remove_date();
            }
        }
    }
    if let Some(v) = &f.track {
        match v.trim().parse::<u32>() {
            Ok(n) if n > 0 => tag.set_track(n),
            _ => {
                tag.remove_track();
            }
        }
    }
    if let Some(v) = &f.lyrics {
        if v.trim().is_empty() {
            tag.remove_key(ItemKey::Lyrics);
            tag.remove_key(ItemKey::UnsyncLyrics);
        } else {
            // ID3 pakai USLT, Vorbis/APE pakai LYRICS; lofty memetakan
            // keduanya, jadi dua-duanya diisi agar terbaca di semua pemutar.
            tag.insert_text(ItemKey::Lyrics, v.clone());
            tag.insert_text(ItemKey::UnsyncLyrics, v.clone());
        }
    }
}

fn mime_of(data: &[u8], hint: Option<&str>) -> MimeType {
    if let Some(h) = hint {
        if !h.is_empty() {
            return MimeType::from_str(h);
        }
    }
    if data.len() > 3 && data[0] == 0x89 && data[1] == b'P' {
        MimeType::Png
    } else {
        MimeType::Jpeg
    }
}

/// Baca tag + ringkasan sampul sebagai JSON.
pub fn read_tags(path: &str) -> Result<String, String> {
    let tagged = open(path)?;
    let tag = first_tag(&tagged);
    let cover = tag.and_then(|t| t.pictures().first());
    let obj = serde_json::json!({
        "format": tag_type_of(tagged.file_type()),
        "title": tag.and_then(|t| t.title()).map(|v| v.to_string()),
        "artist": tag.and_then(|t| t.artist()).map(|v| v.to_string()),
        "album": tag.and_then(|t| t.album()).map(|v| v.to_string()),
        "year": tag.and_then(year_of),
        "track": tag.and_then(|t| t.track()).map(|v| v.to_string()),
        "lyrics": tag.and_then(lyrics_of),
        "coverMime": cover.and_then(|p| p.mime_type()).map(|m| m.as_str().to_string()),
        "coverSize": cover.map(|p| p.data().len()).unwrap_or(0),
    });
    Ok(obj.to_string())
}

/// Sampul depan (atau sampul pertama) sebagai byte mentah.
pub fn read_cover(path: &str) -> Result<Option<Vec<u8>>, String> {
    let tagged = open(path)?;
    let tag = match first_tag(&tagged) {
        Some(t) => t,
        None => return Ok(None),
    };
    let pic = tag
        .get_picture_type(PictureType::CoverFront)
        .or_else(|| tag.pictures().first());
    Ok(pic.map(|p| p.data().to_vec()))
}

/// Tulis field dan/atau sampul. `None` = field tidak disentuh.
pub fn write_tags(
    path: &str,
    fields: &Fields,
    cover: Option<&[u8]>,
    cover_mime: Option<&str>,
    drop_cover: bool,
) -> Result<(), String> {
    let mut tagged = open(path)?;
    {
        let tag = tag_for_write(&mut tagged)?;
        apply_fields(tag, fields);
        if drop_cover {
            tag.remove_picture_type(PictureType::CoverFront);
        }
        if let Some(bytes) = cover {
            if !bytes.is_empty() {
                let pic = Picture::unchecked(bytes.to_vec())
                    .pic_type(PictureType::CoverFront)
                    .mime_type(mime_of(bytes, cover_mime))
                    .build();
                // Ganti sampul depan saja, sampul lain (belakang, artis)
                // dibiarkan apa adanya.
                tag.remove_picture_type(PictureType::CoverFront);
                tag.push_picture(pic);
            }
        }
    }
    let tag = tag_for_write(&mut tagged)?;
    tag.save_to_path(path, WriteOptions::default())
        .map_err(|e| format!("gagal menulis tag: {e}"))?;
    Ok(())
}

/// Format yang lofty kenali dari isi berkasnya (bukan dari ekstensi).
pub fn probe_format(path: &str) -> Result<String, String> {
    let tagged = open(path)?;
    Ok(tag_type_of(tagged.file_type()).to_string())
}
