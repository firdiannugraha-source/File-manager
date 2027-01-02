# Changelog — FinManager

## v1.1.7
- **Wi-Fi File Server Lokal (`WifiFileServer.kt`):** Transfer file HP ↔ PC langsung lewat browser tanpa kabel (port default `8080`, deteksi otomatis IPv4 Wi-Fi/Hotspot), dilengkapi web UI responsif (Light/Dark), upload multipart streaming, download streaming, buat folder, hapus, mode *Read-Only*, proteksi password opsional (*HTTP Basic Auth*), dan validasi path kanonis.
- **FTP / FTPS Client (`FtpExplorer.kt`):** Jelajahi server FTP dan FTPS (TLS) langsung dari aplikasi (`commons-net:3.11.1`) dengan *Passive Mode*, tombol *Tes Koneksi*, enkripsi kredensial **AES-256-GCM via Android Keystore**, download ke folder lokal, upload file lokal, buat folder, ganti nama, dan hapus.
- **Batch Rename Lanjutan (`BatchRenameAdvanced.kt`):** Mendukung template (`{name}`, `{n}`, `{nn}`, `{nnn}`, `{date}`), *Prefix/Suffix*, *Find & Replace* (biasa, *case-sensitive*, dan **Regex**), ubah huruf (*Asli / kecil / BESAR / Title Case*), ganti ekstensi, *Start / Step / Padding*, pratinjau langsung dengan penanda konflik, *two-pass rename* aman, sinkronisasi tag, dan **Undo (`Ctrl+Z`)**.
- **PDF Viewer Multi-Halaman (`PdfViewerDialog.kt`):** Pembuka PDF bawaan berbasis `PdfRenderer` + `LruCache` dengan navigasi halaman (Awal/Sebelumnya/Berikutnya/Terakhir & loncat halaman), *pinch-zoom/pan* (`1×–4×`), *double-tap zoom*, cetak (**PrintManager**), bagikan, *Open with...*, dan deteksi PDF berpassword.
- **Shizuku Explorer (`ShizukuHelper.kt`):** Integrasi penuh Shizuku (`dev.rikka.shizuku:api/provider:13.1.5`) untuk mengakses `Android/data` & `Android/obb` di Android 11–16 (termasuk Samsung One UI / Galaxy S23 yang memblokir SAF)—lengkap dengan deteksi status live, permintaan izin, buka sementara, salin keluar, impor masuk, buat folder, dan hapus dengan pengaman folder sistem utama.

## v1.1.6
- **Inline SMB2 / SMB3 Network Share Explorer (`SmbExplorer.kt`):** Akses *Shared Folder* Windows, macOS, Samba, maupun NAS langsung di panel utama FinManager melalui menu **Network (+)** di sidebar (selaras dengan `GoogleDriveExplorerPane`).
  - Mendukung SMB2 & SMB3 secara bawaan (`jcifs-ng:2.1.10`) ditambah opsi toggle kompatibilitas SMBv1 untuk router USB / NAS lama.
  - Input fleksibel IP/Host (`192.168.1.x`) maupun path UNC (`\\PC\Share`) dengan *auto-share discovery* saat kolom Share Name dikosongkan (otomatis menyaring `IPC$`, printer, & *named pipe*).
  - Mendukung mode *Guest* maupun *Username + Password + Domain* dengan enkripsi kredensial **AES-256-GCM via Android Keystore** dan tombol *Tes Koneksi*.
  - Manajemen file lengkap: browse (*List*/*Grid*), breadcrumb interaktif, filter cepat, buat folder, *rename*, hapus, upload dari penyimpanan lokal, download dengan *progress bar*, serta baca & edit file teks/kode langsung di server SMB.
  - Opsi **HTTP / File URL** lama tetap dipertahankan lewat tab/chip pilihan protokol di dialog *Tambah Server Jaringan*.
- **Enhanced Code & Text Preview + Built-in Code Viewer/Editor (`CodeTextPreview.kt`):**
  - *Theme-aware syntax highlighting* otomatis untuk Dark/Light Mode (Kotlin, Java, Python, JS/TS, JSON dengan auto *pretty-print*, Markdown *Rendered/Raw*, XML/HTML, YAML, TOML/INI/`.env`, SQL, Shell/Dockerfile, dan `.log` dengan highlighting `ERROR`/`WARN`/`INFO`).
  - Render per-baris berbasis `LazyColumn` agar nomor baris tetap sejajar 100% saat *Word Wrap* aktif dan tetap mulus untuk file panjang.
  - Mode terpisah **Preview (Read-Only)** & **Edit** agar keyboard tablet tidak menutupi layar saat membaca file, dilengkapi *unsaved changes guard*, **Find & Replace**, ukuran font (`A-`/`A+`), toggle *Word Wrap* & *Line Numbers*, *Copy to Clipboard*, *Quick Coding Bar* (`Tab`, `{}`, `()`, `[]`, `""`, `->`), dan *Status Bar* (`Ln`, `Col`, jumlah baris, ukuran, UTF-8).
  - Tetap mendukung tulis-balik (`ContentResolver`) untuk file eksternal dari aplikasi lain.
- **Lokalisasi 4 Bahasa & Perbaikan Build:** Menambahkan terjemahan lengkap **ID / EN / 日本語 / 中文** di `AppStrings.kt` untuk fitur SMB & Code Editor, serta menambahkan aturan *keep/dontwarn* di `proguard-rules.pro` dan `packaging.resources.excludes` di `app/build.gradle.kts` (sudah lolos `:app:assembleDebug` & uji perangkat tablet).

## v1.1.5
- **Multi-Bahasa Menyeluruh (ID / EN / 日本語 / 中文):** Menambahkan pilihan bahasa di **Pengaturan** (`Auto / System`, `Indonesia`, `English`, `日本語`, `中文`) yang langsung diterapkan tanpa restart aplikasi—mencakup sidebar, tab, command bar, halaman *This device*, *Quick access*, *Recycle Bin*, *Pengaturan*, daftar pintasan keyboard, `Group by` / `Folder order`, *Command Palette*, menu klik kanan, dialog *Donasi QRIS*, *Google Drive Explorer*, dan popup *Auto-Update*.
- **Fix ImageViewer Loading Terus-menerus:** Memperbaiki bug gambar tidak mau terbuka (*spinner* berputar terus) dengan `ImageDecoder.ALLOCATOR_SOFTWARE`, state loading eksplisit, serta tampilan fallback dengan info format file dan tombol *Buka di Aplikasi Lain*.
- **Cache Thumbnail (RAM + Disk):** Menambahkan `ThumbnailCache` (16 MB RAM `LruCache` + 60 MB cache disk JPEG di `cacheDir/thumbs/`) agar scrolling galeri dan folder berat jauh lebih mulus.
- **Info Penyimpanan & Tombol Eject:** Menambahkan badge `INTERNAL` / `USB / SD` dan tombol *Eject* di halaman *This device*.
- **Kartu About & Report Bug:** Menambahkan tombol pintas *GitHub*, *Changelog*, dan *Report Bug* di dalam *Pengaturan*.

## v1.1.4
- **Fix Dark Mode Font Global:** Memperbaiki seluruh warna teks & ikon yang sebelumnya tetap hitam saat Dark Mode (sidebar, header, tab, dialog, dan panel utama) lewat `LocalContentColor` di `WinFileManagerTheme`.
- **Fix Auto-Update Version Sync:** Menyelaraskan `versionName` APK dengan tag rilis GitHub (mis. `v1.1.4` → `1.1.4`) agar notifikasi pembaruan tidak muncul ulang setelah aplikasi sudah diperbarui.
- **Changelog Otomatis:** Menambahkan ringkasan perubahan otomatis di halaman GitHub Releases maupun di dalam popup pembaruan aplikasi.

## v1.1.3
- **Perbaikan Dark Mode Sidebar:** Memperbaiki keterbacaan teks di panel kiri saat mode gelap.
- **Auto-Updater:** Menambahkan pengecek & popup pembaruan otomatis dari GitHub Releases + tombol *Cek Pembaruan* di Settings.

## v1.1.2
- **Sidebar Baru:** `Quick access` (ikon bintang kuning, tanpa label *Pinned*), `Recycle Bin` di dalam Quick access, logo vektor resmi **Google Drive**, menu **This device** dengan halaman **Devices and drives** & bar sisa storage, serta **Network**.
- **Donate QRIS:** Menambahkan tombol `Donate` dengan dialog QRIS dan fitur *Simpan QR*.

## v1.1.0
- **Google Drive Inline Explorer:** Akses Google Drive langsung di panel kanan aplikasi (REST API v3).
- **Perbaikan USB OTG, Drag & Drop, & Mouse:** Deteksi USB OTG otomatis, drag & drop lintas aplikasi ke WhatsApp/Chrome, dan perbaikan klik kanan/tahan mouse.
