# Arsitektur

FloatSpace ditulis dari nol dengan Kotlin dan Jetpack Compose, memakai API resmi Android.

## Alur utama

1. `MainActivity` memasang `FloatSpaceApp` (`App.kt`).
2. `FloatSpaceApp` memegang `Prefs`, daftar aplikasi, hasil diagnostik, dan layar aktif.
3. Mengetuk aplikasi memanggil `FloatLauncher.launch`, yang meminta Android membuka aplikasi dengan `ActivityOptions.setLaunchBounds`.
4. Kalau bubble aktif, `BubbleService` menampilkan pintasan aplikasi terakhir lewat overlay (`TYPE_APPLICATION_OVERLAY`).

## Paket

| Paket | Isi |
| --- | --- |
| `data` | `Prefs` (pengaturan), `Apps` (daftar aplikasi), `Diagnostics` (cek kemampuan HP) |
| `launch` | `FloatLauncher` (pembuka jendela) |
| `overlay` | `BubbleService` (bubble bulat atau kotak, foreground service) |
| `ui` | tema, komponen, dan layar: Home, Apps, Settings, Wallpaper, Bubble, Setup |

## Wallpaper

- Warna polos: digambar langsung oleh Compose.
- Galeri: gambar dipilih lewat `OpenDocument`, izin baca dipertahankan, lalu dimuat dengan sampling.
- Wallpaper HP: jendela diberi flag `FLAG_SHOW_WALLPAPER` (tema aktivitas dibuat transparan).

## Batas platform

- Jendela mengambang sungguhan bergantung pada dukungan freeform di HP dan izin aplikasi tujuan.
- Bubble di versi ini hanya pintasan pembuka aplikasi. Menanam aplikasi lain di dalam bubble tidak didukung API publik untuk aplikasi biasa.
- Overlay butuh izin tampil di atas aplikasi lain; foreground service butuh notifikasi.

Created by: Jakson & Claude
