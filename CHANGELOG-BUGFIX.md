# Perbaikan bug

Seleksi & hapus
- Klik kanan setelah block-select tidak lagi menciutkan seleksi jadi 1 file (hapus/copy/move/kompres dari menu kini memakai semua file terpilih).

File operations
- Rename / folder baru / file baru: validasi nama, tolak nama yang sudah ada (sebelumnya rename menimpa file), ada pesan gagal.
- Move/copy folder ke dalam dirinya sendiri diblok.
- Cut+Paste di folder yang sama tidak lagi mengganti nama file jadi `_copy_`.
- KEEP_BOTH/Restore: nama unik "nama - Copy (2)", folder bertitik (v1.2) tidak terpotong.
- Cancel kini benar-benar menghentikan operasi; item yang sudah diproses tetap tercatat (undo, Recycle Bin) dan UI di-refresh.
- Hapus permanen Recycle Bin tidak lagi di main thread; Empty Bin juga membersihkan sisa file tak tercatat.
- Undo rename/move/hapus tidak menimpa file yang ada dan memberi pesan bila gagal.
- Share mendukung banyak file; folder diberi pesan jelas.

Izin & jaringan
- Tambah izin INTERNET (fitur Network Server/unduh sebelumnya selalu gagal); unduhan cek status HTTP, ikut redirect, tidak menimpa file, memakai file .part.
- Izin runtime penyimpanan untuk Android 8-10; daftar file di-refresh saat kembali dari Settings; Settings tidak dibuka ulang saat rotasi; file VIEW tidak dibuka ulang saat rotasi.
- FileProvider mencakup SD card, cache, dan files dir (membuka/membagikan file dari SD card & dari aplikasi lain).

Arsip
- Zip korup tidak lagi dianggap "butuh password"; ZIP terenkripsi terdeteksi lewat zip4j dan meminta password; password RAR dan ZIP (ekstrak satu file) kini dipakai.
- Perbaikan zip-slip (cek path per segmen), ekstrak ke folder unik (tidak menimpa/merge), `.tar.gz` -> folder tanpa `.tar`, folder hasil ekstraksi gagal dibersihkan.
- Compress tidak menimpa ZIP/file yang ada; ZIP setengah jadi dihapus saat gagal/dibatalkan.

Lainnya
- Editor teks: Save nonaktif saat loading, gagal baca tidak lagi menimpa file jadi kosong, batas 2 MB, tulis balik ke file asli untuk file dari aplikasi lain.
- Navigasi naik folder & breadcrumb di SD card benar (sebelumnya lompat ke Home).
- Preview xlsx: kolom sesuai posisi sel, sheet pertama dari workbook.xml, streaming (tanpa OOM). CSV: parser dengan quote/multiline, deteksi delimiter.
- Audio: error `MediaPlayer` ditangani (tidak crash). Thumbnail: OOM ditangkap.
- Sorting: atribut file dibaca sekali, urutan nama alami (file2 sebelum file10).
- Cache file eksternal dibersihkan setelah 24 jam; flag loading tidak macet saat dibatalkan.

Build/CI
- Workflow: keystore kosong tidak lagi merusak build, versi Gradle dipin (8.9). build.gradle.kts mengabaikan keystore 0 byte.
- Struktur folder `winfilemanager/com/firdian/winfilemanager` dirapikan (package tidak berubah).

Drag & drop
- Drag & drop (dan seleksi blok) lewat layar sentuh dihapus; hanya mouse.
- Saat menyeret dengan mouse dan sesaat setelah drop (600 ms), navigasi/pembukaan folder diblok, sehingga drop ke folder tidak lagi membuka isi folder.

Drag & drop (permintaan fitur)
- Drag & drop lewat layar sentuh dihapus (sentuhan kembali murni scroll/tap). Seleksi blok dan drag file kini khusus mouse.
- Mouse: saat menyeret file lalu menahan kursor ~0,7 detik di atas folder (di daftar maupun di sidebar), folder dibuka otomatis; file bisa dijatuhkan di dalamnya.
- Dilepas di area kosong = file dipindahkan ke folder yang sedang terbuka (tidak berbuat apa-apa jika file sudah ada di folder itu).
