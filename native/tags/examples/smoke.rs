// Uji cepat jalur baca/tulis lofty di mesin pengembang (bukan bagian APK).
use std::fs;

fn main() {
    let dir = std::env::temp_dir().join("mplayer-tags-smoke");
    let _ = fs::create_dir_all(&dir);
    let src = std::path::Path::new("/tmp/loftytest/assets/issue_87_duplicate_id3v2.mp3");
    let dst = dir.join("test.mp3");
    fs::copy(src, &dst).unwrap();
    let path = dst.to_str().unwrap().to_string();

    println!("probe  -> {:?}", mplayer_tags::probe_format(&path));
    println!("before -> {}", mplayer_tags::read_tags(&path).unwrap());

    let cover: Vec<u8> = fs::read("/tmp/loftytest/assets/flac_with_id3v2.flac").unwrap()[0..0].to_vec();
    let _ = cover;
    let fields = mplayer_tags::Fields {
        title: Some("Judul Uji".into()),
        artist: Some("Artis Uji".into()),
        album: Some("Album Uji".into()),
        year: Some("2026".into()),
        track: Some("7".into()),
        lyrics: Some("[00:01.00]baris uji".into()),
    };
    let png = make_png();
    println!("write  -> {:?}", mplayer_tags::write_tags(&path, &fields, Some(&png), Some("image/png"), false));
    println!("after  -> {}", mplayer_tags::read_tags(&path).unwrap());
    println!("cover  -> {:?}", mplayer_tags::read_cover(&path).map(|c| c.map(|b| b.len())));

    // Field yang tidak dikirim (None) harus utuh.
    let only_title = mplayer_tags::Fields { title: Some("Judul Baru".into()), ..Default::default() };
    println!("patch  -> {:?}", mplayer_tags::write_tags(&path, &only_title, None, None, false));
    println!("final  -> {}", mplayer_tags::read_tags(&path).unwrap());

    // Opus: Vorbis comment, jalur tag yang berbeda dari ID3.
    let opus = dir.join("test.opus");
    fs::copy("/tmp/loftytest/assets/issue_499.opus", &opus).unwrap();
    let op = opus.to_str().unwrap().to_string();
    println!("opus probe -> {:?}", mplayer_tags::probe_format(&op));
    let f2 = mplayer_tags::Fields { title: Some("Opus Uji".into()), lyrics: Some("lirik opus".into()), ..Default::default() };
    println!("opus write -> {:?}", mplayer_tags::write_tags(&op, &f2, None, None, false));
    println!("opus after -> {}", mplayer_tags::read_tags(&op).unwrap());
}

fn make_png() -> Vec<u8> {
    // PNG 1x1 transparan, cukup untuk menguji jalur sampul.
    vec![0x89,0x50,0x4E,0x47,0x0D,0x0A,0x1A,0x0A,0x00,0x00,0x00,0x0D,0x49,0x48,0x44,0x52,
         0x00,0x00,0x00,0x01,0x00,0x00,0x00,0x01,0x08,0x06,0x00,0x00,0x00,0x1F,0x15,0xC4,
         0x89,0x00,0x00,0x00,0x0A,0x49,0x44,0x41,0x54,0x78,0x9C,0x63,0x00,0x01,0x00,0x00,
         0x05,0x00,0x01,0x0D,0x0A,0x2D,0xB4,0x00,0x00,0x00,0x00,0x49,0x45,0x4E,0x44,0xAE,
         0x42,0x60,0x82]
}
