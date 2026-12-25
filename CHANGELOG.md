# Changelog — FinManager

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
