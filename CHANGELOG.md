# Catatan perubahan

## 0.9.9-beta.1
- Jendela yang diminimalkan lalu dibuka tidak lagi hitam: permukaan gambar disambungkan ulang ke layar virtual setelah dipulihkan, dan juga kalau sistem membuat ulang permukaannya.
- Dock sama besar di potret dan landscape (panjang dock dihitung dari sisi panjang layar, dibatasi tinggi layar saat itu).
- Penyebab FloatSpace mati dari recents ternyata aplikasi Brevent (pid pengirim force-stop = brevent_server), bukan ColorOS.

## 0.9.8-beta.1
- Log diagnostik: pid proses aplikasi dan pid server, kepentingan proses saat berhenti, dan identitas proses pengirim force-stop (dibaca dari /proc). Tanpa perubahan perilaku.

## 0.9.7-beta.1
- Penjaga dihidupkan lagi sebagai percobaan: menunggu 25 detik setelah aplikasi mati, lalu mengirim satu siaran BOOT_COMPLETED ke penerima aplikasi (bukan menghidupkan layanan langsung). Maksimal 2 percobaan, lalu istirahat 10 menit.

## 0.9.6-beta.1
- Penjaga shell dimatikan: log membuktikan tiap penghidupan dari shell (siaran maupun layanan) dimatikan sistem sekitar 6 detik kemudian. Skrip lama dihentikan saat aplikasi mulai.
- Pilihan Mode layar dihapus.

## 0.9.5-beta.1
- Penjaga mencoba dua cara menghidupkan lagi secara bergantian (siaran ke aplikasi, dan perintah layanan) dan mencatat cara mana yang dipakai, supaya kelihatan mana yang tidak dimatikan sistem.

## 0.9.4-beta.1
- Penjaga di luar proses (skrip lewat Shizuku) dihidupkan lagi, tapi dengan pengaman: kalau setelah 3 kali dihidupkan sistem tetap mematikan aplikasi, penjaga berhenti 10 menit supaya tidak jadi loop.
- Penjaga dicek sungguhan: skrip dipastikan ada, hasil perintah diperiksa, tidak berjalan ganda, dan statusnya masuk log.
- FloatService tidak lagi mematikan penjaga saat sidebar aktif. Penjaga hanya berhenti kalau sidebar dimatikan.
- Saat dihapus dari recents: penjaga dipastikan hidup dan satu alarm sekali pakai dipasang.
- Sambungan ke server Shizuku dicoba tersambung lagi tiap pemeriksaan berkala.

## 0.9.3-beta.1
- FloatSpace muncul lagi di recents.
- Penjaga yang menghidupkan paksa dihentikan: itu yang memicu ColorOS menghentikan paksa FloatSpace berulang kali. Setup menyarankan mengunci kartu FloatSpace di recents.
- Ubah ukuran jendela hanya lewat pegangan di sudut kanan bawah. Area tepi tidak lagi bisa dipakai.
- Tombol baru di toolbar untuk menyembunyikan atau menampilkan pegangan ukuran (tersembunyi = tidak bisa diubah ukurannya).
- Setelan baru Mode layar: Standar atau Ala Mi-Freeform (uji), untuk mencoba memperbaiki jendela kosong di pemilih file.

## 0.9.2-beta.1
- Perbaikan pembacaan layar: aktivitas aplikasi lain (misalnya Recents) tidak lagi salah dianggap tampil di jendela.
- Log mencatat kenapa proses FloatSpace berhenti sebelumnya, dan isi layar jendela saat aplikasi lain muncul di dalamnya.

## 0.9.1-beta.1
- Dipelajari dari Mi-Freeform: perubahan arah, tugas yang pindah layar, dan tugas yang selesai dipantau lewat pendengar tugas sistem (ITaskStackListener) di server, bukan dicek berkala.
- Aplikasi yang muncul di layar utama setelah jendela disentuh (pemilih file dll) dikembalikan ke jendela lewat pemindahan tugas.
- Jendela tertutup sendiri kalau aplikasinya selesai dari dalam.
- FloatSpace tidak lagi muncul di daftar recents, jadi tidak bisa tergeser dari sana.

## 0.9.0-beta.1
- Mesin jendela pindah ke server Shizuku di luar aplikasi: layar virtual dan aplikasi di dalamnya tetap hidup walau FloatSpace dihapus dari recents, dan jendelanya muncul lagi saat FloatSpace hidup kembali.
- Penjaga bisa menghidupkan lagi FloatSpace (sebelumnya ditolak sistem).
- Jendela mengikuti arah aplikasi: landscape saat aplikasi landscape, potret saat potret.
- Urutan menu Setelan: Setup, Bubble, Sidebar, Keyboard, Wallpaper, Tentang.

## 0.8.0-beta.1
- Aplikasi yang berubah dari potret ke landscape di dalam jendela otomatis ikut, tanpa hilang.
- Menu Transparansi dan Bahasa dihapus, tampilan garis sidebar disederhanakan, teks dipersingkat.
- Notifikasi hanya 'FloatSpace Aktif'.

## 0.7.6-beta.1
- Penarikan aplikasi ke jendela tidak lagi menekan tombol kembali di layar utama.

## 0.7.5-beta.1
- Garis bubble dibuat lebih pudar dan tipis.
- Aplikasi yang dibuka dari dalam jendela (misalnya pemilih file dari WhatsApp) ditarik masuk ke jendela yang sama.
- Pemulihan setelah dihapus dari recents dirampingkan agar tidak restart berulang; aplikasi diminta tetap boleh jalan di latar.

## 0.7.4-beta.1
- Menutup jendela tidak lagi mematikan aplikasi: musik, siaran, dan layanan latar belakang tetap berjalan, seperti Mi-Freeform. Kalau aplikasi sempat muncul penuh di layar utama setelah ditutup, otomatis kembali ke layar awal.
- Aplikasi sekarang melihat layar seukuran layar HP (kerapatan sama), jendela hanya menampilkannya lebih kecil. Tata letak, resolusi siaran atau rekam layar, dan cara kerja aplikasi tidak ikut mengecil.
- Aplikasi dibuka seperti 0.6.0 (tanpa tugas baru), jadi tidak ada lagi dua WhatsApp di recents. Hanya kalau gagal tampil, dicoba sebagai tugas baru.
- Penjaga tidak lagi menghidupkan ulang tanpa henti kalau sistem terus mematikan FloatSpace (jeda panjang setelah 3 kali berturut-turut).

## 0.7.3-beta.1
- YouTube dan aplikasi dengan tanda $ pada nama aktivitasnya kini bisa dibuka (nama aktivitas sebelumnya terpotong oleh shell).
- Penjaga lewat Shizuku: kalau FloatSpace digeser dari recents dan dimatikan paksa, sidebar dan Aksesibilitas dihidupkan lagi dalam beberapa detik. Berhenti sendiri saat sidebar dimatikan.
- Menutup jendela: aplikasi dimatikan lebih dulu, baru layar virtual dilepas, jadi aplikasi (misalnya pemutar musik) tidak lompat terbuka di layar utama.
- Tampilan pilihan Keyboard dan Tentang dibuat seragam dengan kartu pilihan.

## 0.7.2-beta.1
- Aksesibilitas menyala lagi otomatis (lewat Shizuku) kalau sistem mematikannya, dicek tiap 15 detik selama sidebar aktif. Layanan juga tidak lagi bisa crash saat dihentikan, dan crash dicatat ke Setup > Log.
- YouTube dan aplikasi lain yang tidak mau pindah ke jendela: dicek 2 detik setelah dibuka, kalau belum tampil di layar virtual dimulai ulang dari nol.
- Keyboard: pilihan di Setelan, di dalam jendela atau di luar jendela.
- Dock bisa diatur: ukuran tombol, lebar, dan panjang maksimal; kalau aplikasi lebih banyak dari panjang dock, bisa digulir.
- Warna garis bubble lebih pekat dan lebih tebal.
- Semua teks dirapikan: lebih pendek dan seragam.

## 0.7.1-beta.1
- Perbaikan utama: semua aplikasi hitam di 0.7.0 karena opsi peluncuran tidak dikenal Android. Sekarang memakai flag numerik, dan kalau gagal diulang dengan perintah polos.
- Menu keyboard dihapus; keyboard otomatis tampil di dalam jendela.
- Dock kembali satu kolom yang bisa digulir, muncul di tengah layar (tegak maupun landscape).
- Bubble menempel rapat ke tepi kiri maupun kanan.
- Layar virtual tidak lagi mencoba mode aman (ditolak sistem).

## 0.7.0-beta.1
- Tutup jendela tanpa kedipan hitam: aplikasi baru dimatikan setelah animasi selesai dan layar virtual dilepas.
- Bubble tidak lagi menumpuk: tiap bubble dapat slot kosong, bergeser otomatis kalau dijatuhkan di atas bubble lain, dan tidak menutupi garis sidebar.
- Warna garis bubble bisa dipilih: putih, hitam, biru, merah, hijau.
- Dock menyesuaikan layar: ukuran tombol dan jumlah kolom otomatis supaya semua aplikasi dan tombol + terlihat tanpa terpotong (terutama saat landscape).
- Garis sidebar bisa diatur panjang dan lebarnya (Setelan > Sidebar).
- Menu "Ukuran jendela awal" dihapus; jendela selalu mulai dalam ukuran kecil.
- Keyboard: tampil di dalam jendela (bisa dimatikan di Setelan). Aplikasi dibuka sebagai tugas baru di layar virtual, dan layar virtual diminta aman agar aplikasi yang tadinya hitam (YouTube, TikTok) bisa tampil. Kalau masih hitam, kirim log dari Setup > Log.
- Kode jendela sistem lama dibersihkan.


## 0.6.0-beta.1
- Setup: langkah baru Aksesibilitas (menggantikan langkah mode jendela bebas yang tidak lagi dipakai). Layanan ringan, tidak membaca layar; menjaga sidebar tetap hidup saat FloatSpace dihapus dari recents dan memunculkannya lagi saat pindah aplikasi atau game.
- Menu Utama: semua aplikasi sidebar tampil (bukan hanya 4) dalam grid, plus tombol Tambah. Daftar aplikasi dipindah dari Setelan > Sidebar.
- Sidebar baru: dock ramping satu kolom tombol bulat; tahan ikon untuk melihat nama. Kotak aneh di belakang panel saat transparan sudah dihapus (bayangan ditiadakan).
- Jendela di HP landscape lebih besar.

## 0.5.3-beta.1
- Mode landscape: jendela jauh lebih besar (hampir setinggi layar) dan lebar minimal agar toolbar (termasuk tombol putar) tidak terpotong.
- Kotak di sekitar pegangan resize dihapus total (bayangan jendela ditiadakan).
- Sidebar tetap hidup saat FloatSpace dihapus dari recents: dihidupkan lagi otomatis, juga setelah HP restart atau aplikasi diperbarui.
- Transparansi menu samping jadi slider 15-100%, berlaku untuk tab, kartu, dan tombol bulat.

## 0.5.2-beta.1
- Game yang mewajibkan layar mendatar dibuka di jendela mendatar (16:9) walau HP tegak; aplikasi biasa tetap tegak. Tombol putar di toolbar untuk menukar bentuk jendela.
- Saat HP diputar, jendela menjaga bentuknya dan menyesuaikan ukuran (tidak lagi dipaksa melebar).
- Menu Sidebar pindah ke Setelan.
- Pegangan resize lebih bersih (kotak gelap di sekitarnya dihapus).
- Tentang: tulisan kredit dan tautan GitHub dihapus.

## 0.5.1-beta.1
- Layar diputar (landscape/portrait): jendela, sidebar, dan bubble menyesuaikan ukuran layar, layar virtual ikut di-resize.
- Resize langsung: pegangan sudut kanan bawah kini terlihat, plus tepi kanan dan tepi bawah bisa ditarik.
- Menu "Mode jendela" dihapus; jendela selalu memakai kontainer.
- Menu Utama: kartu "Terakhir dipakai" dihapus, Sidebar naik; tambah pengaturan transparansi menu samping.
- Animasi ringan: jendela muncul/tutup/minimalkan, bubble muncul dengan efek pantul.

## 0.5.0-beta.1
- Mode jendela baru "Kontainer": aplikasi berjalan di layar virtual (Shizuku) dan digambar FloatSpace sendiri di jendela bersudut bulat, tanpa tombol sistem (back, minimal, kotak, silang). Handle untuk memindah, toolbar (kembali, minimalkan, layar penuh, tutup), pegangan ubah ukuran, bubble saat diminimalkan, tarik bubble ke X untuk menutup.
- Mode lama tetap ada sebagai "Sistem (jendela paksa)"; pilih di Setelan > Mode jendela. Tidak ada pindah otomatis: kalau kontainer gagal, tampil pesan dan Log di Setup.
- Sidebar gaya Game Space: tab di tepi layar yang membuka kartu gelap dengan tombol aplikasi bulat.
- Daftar aplikasi lebih ringan: ikon dirender sekali di latar belakang sebagai bitmap, tidak lagi membuat View per baris.

## 0.4.1-beta.1
- Perbaikan utama: perintah Shizuku gagal dengan "process hasn't exited", sehingga jendela tidak terdeteksi.
- Sidebar dipindah ke Menu Utama (aktif/mati, posisi, ukuran). Menu Sidebar di Setelan dihapus.
- Tab Aplikasi: filter Favorit diganti Sidebar; ketuk bintang untuk menaruh aplikasi di sidebar.
- Sidebar gaya baru: handle dengan area sentuh lebar, bisa digeser ke atas atau bawah, panel menempel di tepi dengan ikon dan nama, ukuran kecil/sedang/besar.
- Jendela gaya Samsung: handle pil di atas jendela (geser untuk memindah, ketuk untuk toolbar minimalkan, layar penuh, tutup).
- Jendela yang diminimalkan atau ditutup lewat tombol sistem dipantau: bubble muncul saat diminimalkan, overlay hilang saat ditutup.

## 0.4.0-beta.1
- Jendela mengambang sungguhan lewat Shizuku: aplikasi dibuka dalam mode freeform, posisi dan ukuran diatur FloatSpace.
- Sidebar di tepi layar (kiri atau kanan) berisi aplikasi pilihan. Ketuk aplikasi untuk membuka jendela mengambang.
- Bar jendela: geser, minimalkan, dan tutup. Pegangan di pojok kanan bawah untuk mengubah ukuran.
- Bubble kini muncul saat jendela diminimalkan. Ketuk untuk membuka lagi, seret ke tombol × untuk menutup aplikasinya.
- Setup: status baterai bisa ditandai manual (untuk realme/Oppo), langkah Shizuku, dan log untuk melaporkan masalah.
- Wallpaper: pilihan wallpaper HP dihapus; pilih dari galeri kini langsung membuka galeri.
- Tentang: tautan GitHub dan Saweria.
- APK memakai tanda tangan tetap, jadi update tidak perlu hapus aplikasi lama (satu kali hapus dari 0.3.0).
- Workflow tidak membuat rilis otomatis lagi. APK ada di Actions; rilis dibuat manual.

## 0.3.0-beta.1
- Desain baru: Menu Utama, Aplikasi, dan Setelan dengan gaya transparan.
- Setelan berisi Wallpaper, Setup, Bubble, ukuran jendela awal, transparansi, bahasa, dan Tentang.
- Bubble bulat atau kotak (bisa digeser, menempel ke tepi layar) sebagai pintasan aplikasi terakhir.
- Setup bertahap dengan status langsung dan langkah rinci.
- Kode dirapikan ke beberapa paket (data, launch, overlay, ui).
- Workflow membuat pre-release APK otomatis dari branch `main`.

## 0.2.0-preview
- Pratinjau awal: daftar aplikasi, favorit, riwayat, dan diagnostik perangkat.
