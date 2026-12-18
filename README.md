# FloatSpace

Buka aplikasi favoritmu dalam jendela mengambang di Android. Balas chat sambil lihat peta, atau nonton video sambil cek pesan, tanpa pindah-pindah layar.

> **Status: beta uji coba (0.4.0-beta.1).** Dibuat untuk mengecek apakah jendela mengambang jalan di berbagai HP. Belum untuk rilis umum.

## Fitur

- Menu: **Menu Utama**, **Aplikasi**, dan **Setelan**.
- **Sidebar** di tepi layar berisi aplikasi pilihan. Ketuk aplikasi untuk membuka jendela mengambang.
- Bar jendela untuk menggeser, **minimalkan**, dan **tutup**, plus pegangan untuk mengubah ukuran.
- **Bubble** muncul saat jendela diminimalkan (bulat atau kotak). Ketuk untuk membuka lagi, seret ke tombol × untuk menutup.
- Daftar aplikasi dengan pencarian, favorit, dan riwayat terakhir.
- Setelan: wallpaper (warna polos atau dari galeri), transparansi kartu, sidebar, bentuk dan ukuran bubble.
- Setup bertahap dengan status langsung: izin tampil di atas aplikasi lain, notifikasi, baterai, Shizuku, dan mode jendela bebas.

## Batasan yang perlu diketahui

- Jendela mengambang sungguhan butuh **Shizuku** aktif (debugging nirkabel, diulang tiap HP restart) dan dukungan **jendela mode bebas (freeform)** di HP. Lihat Setelan, lalu Setup.
- Beberapa aplikasi menolak dibuka dalam jendela kecil dan tetap tampil layar penuh.
- Menutup jendela dari FloatSpace menghentikan paksa aplikasinya.
- Tanpa Shizuku, aplikasi dibuka lewat cara lama (API resmi) dan di banyak HP tetap layar penuh.

Karena itu versi beta ini dibagikan dulu ke beberapa orang. Kalau sudah terbukti jalan di beberapa HP, baru dirilis.

## Coba versi beta

1. Buka halaman **Releases** di repo ini dan unduh APK terbaru.
2. Izinkan pemasangan dari sumber ini lalu pasang.
3. Ikuti Setelan, lalu Setup di dalam aplikasi.
4. Laporkan hasilnya lewat **Issues** (pilih *Laporan beta*). Panduan lengkap ada di [docs/BETA_TESTING.md](docs/BETA_TESTING.md).

Catatan: mulai 0.4.0 APK beta memakai tanda tangan tetap, jadi update bisa langsung menimpa. Kalau yang terpasang masih 0.3.0, hapus dulu satu kali.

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
