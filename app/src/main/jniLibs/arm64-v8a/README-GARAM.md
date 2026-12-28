# libgaram_engine.so — asal-usul

Engine audio Rust "Garam" (Symphonia decode + DSP + AAudio + USB DAC UAC2),
diambil apa adanya dari APK Garam Player 16.136 (`id.sky70.garamplayer`,
`Musik_Player_16.136_26_g44r.apk`) kiriman Surat pada 27 Desember 2026.
Itu karya Fer Do versi sebelum restore ingatan; source Rust-nya hilang dan
tidak ada di GitHub, jadi biner ini di-commit ke repo Mplayer agar tidak
hilang lagi. SHA-256: b23f659f5e0d31d6fd2614116c67ef5bdb4ede43e84701a3ec9d1f8a5c3fe05b

Bridge JNI wajib bernama persis `id.sky70.garamplayer.RustEngine`
(simbol `Java_id_sky70_garamplayer_RustEngine_*`), lihat
`app/src/main/java/id/sky70/garamplayer/RustEngine.kt`.
Aset `app/src/main/assets/autoeq_index.txt` awalnya dari APK yang sama
(734 preset), lalu diperbarui 27 Desember 2026 dari repo AutoEQ
https://github.com/jaakkopasanen/AutoEq (commit
7ae0f56d53074872b028649617a22bbb4232feb7, lisensi MIT, Copyright (c)
2018-2022 Jaakko Pasanen): 736 preset FixedBandEQ oratory1990
(over-ear/in-ear/earbud), format nama + preamp + 10 gain band yang sama.
734 preset lama identik, 2 preset baru (Apple AirPods 1st generation,
Sony XEA20 Xperia Ear Duo).
