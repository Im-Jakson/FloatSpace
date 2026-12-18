# FloatSpace

Buka aplikasi favoritmu dalam jendela mengambang di Android. Balas chat sambil lihat peta, atau nonton video sambil cek pesan, tanpa pindah-pindah layar.

> **Status: beta uji coba (0.3.0-beta.1).** Dibuat untuk mengecek apakah jendela mengambang jalan di berbagai HP. Belum untuk rilis umum.

## Fitur

- Menu: **Menu Utama**, **Aplikasi**, dan **Setelan**.
- Daftar aplikasi dengan pencarian, favorit, dan riwayat terakhir.
- Buka aplikasi dalam jendela berukuran tertentu (kecil, sedang, besar) lewat API resmi Android.
- **Bubble** bulat atau kotak di tepi layar sebagai pintasan 4 aplikasi terakhir. Bisa digeser dan menempel ke tepi.
- Setelan: wallpaper (warna polos, galeri, atau wallpaper HP), transparansi kartu, bentuk dan ukuran bubble.
- Setup bertahap dengan status langsung: izin tampil di atas aplikasi lain, notifikasi, baterai, dan mode jendela bebas.

## Batasan yang perlu diketahui

FloatSpace memakai API resmi Android, jadi hasilnya bergantung pada HP dan aplikasi tujuan:

- Jendela baru benar-benar mengambang kalau HP mendukung **jendela mode bebas (freeform)**. Di banyak HP fitur ini harus dinyalakan lewat Opsi pengembang (lihat Setelan, lalu Setup, langkah 4).
- Beberapa aplikasi menolak dibuka dalam jendela kecil dan tetap tampil layar penuh.
- Bubble di versi ini adalah pintasan pembuka aplikasi, bukan kontainer jendela.

Karena itu versi beta ini dibagikan dulu ke beberapa orang. Kalau sudah terbukti jalan di beberapa HP, baru dirilis.

## Coba versi beta

1. Buka halaman **Releases** di repo ini dan unduh APK terbaru.
2. Izinkan pemasangan dari sumber ini lalu pasang.
3. Ikuti Setelan, lalu Setup di dalam aplikasi.
4. Laporkan hasilnya lewat **Issues** (pilih *Laporan beta*). Panduan lengkap ada di [docs/BETA_TESTING.md](docs/BETA_TESTING.md).

Catatan: APK beta ditandatangani dengan kunci debug yang bisa berbeda tiap build. Kalau gagal memperbarui, hapus versi lama dulu lalu pasang ulang.

## Build sendiri

Butuh JDK 17 dan Gradle 8.13 (atau pakai GitHub Actions di repo ini).

```
gradle assembleDebug
```

APK ada di `app/build/outputs/apk/debug/`. Setiap push ke `main` juga membuat pre-release otomatis lewat workflow `Android build`.

## Struktur proyek

```
app/src/main/java/com/floatspace/app/
  MainActivity.kt   pintu masuk
  App.kt            navigasi dan susunan layar
  data/             pengaturan, daftar aplikasi, diagnostik perangkat
  launch/           pembuka jendela (ActivityOptions)
  overlay/          layanan bubble
  ui/               tema dan semua layar
docs/               dokumentasi
```

## Dokumentasi

Lihat [docs/README.md](docs/README.md).

Created by: Jakson & Claude
