# Arsitektur

FloatSpace ditulis dari nol dengan Kotlin dan Jetpack Compose, memakai API resmi Android.

## Alur utama

1. `MainActivity` memasang `FloatSpaceApp` (`App.kt`).
2. `FloatSpaceApp` memegang `Prefs`, daftar aplikasi, hasil diagnostik, dan layar aktif.
3. Mengetuk aplikasi (atau ikon di sidebar) memanggil `FloatService.open`. Kalau Shizuku siap, `am start --windowingMode 5` membuka aplikasi sebagai jendela freeform, lalu `am task resize` mengatur posisi dan ukurannya.
4. `FloatService` menggambar overlay (`TYPE_APPLICATION_OVERLAY`): sidebar, bar jendela, pegangan ukuran, dan bubble untuk jendela yang diminimalkan (dipindah ke luar layar).
5. Kalau Shizuku belum siap, `FloatLauncher` dipakai sebagai cadangan (`ActivityOptions.setLaunchBounds`), yang di banyak HP tetap layar penuh.

## Paket

| Paket | Isi |
| --- | --- |
| `data` | `Prefs` (pengaturan), `Apps` (daftar aplikasi), `Diagnostics` (cek kemampuan HP), `Shizu` (perintah shell lewat Shizuku) dan `FloatLog` |
| `launch` | `FloatLauncher` (pembuka jendela) |
| `overlay` | `FloatService` (sidebar, bar jendela, bubble; foreground service) |
| `ui` | tema, komponen, dan layar: Home, Apps, Settings, Wallpaper, Sidebar, Bubble, Setup |

## Wallpaper

- Warna polos: digambar langsung oleh Compose.
- Galeri: gambar dipilih lewat `ACTION_PICK` (membuka galeri), disalin ke penyimpanan aplikasi, lalu dimuat dengan sampling.

## Batas platform

- Jendela mengambang sungguhan butuh Shizuku (izin shell) dan dukungan freeform di HP. Mode jendela dicek dari `dumpsys activity recents`; kalau bukan freeform, FloatSpace memberi tahu.
- Minimalkan = memindahkan jendela ke luar layar. Menutup = `am force-stop` aplikasinya.
- Perintah `am` bisa berbeda antar versi Android, jadi hasil tiap perintah dicatat di Log (Setup).
- Overlay butuh izin tampil di atas aplikasi lain; foreground service butuh notifikasi.

## Referensi

Mi-Freeform (GPL-3.0) dipakai hanya sebagai referensi cara kerja dari sisi pengguna. Tidak ada kode yang disalin; FloatSpace ditulis sendiri dan memakai Shizuku-API (Apache-2.0).

Created by: Jakson & Claude
