# FinManager

> **A Desktop Explorer–inspired Android file manager** built for tablets, touchscreens, and desktop environments (Samsung DeX, ChromeOS, and Android 14+ freeform windows) with full keyboard and mouse support.

---

## Download

Get the latest **FinManager** APK using the links below:

- **Stable Release (Latest APK):** [Download FinManager APK (GitHub Releases)](https://github.com/firdiannugraha-source/File-manager/releases/latest)
- **Latest CI Build:** [Download `FinManager-APK` Artifact (GitHub Actions)](https://github.com/firdiannugraha-source/File-manager/actions/workflows/build.yml)
- **Landing Page / GitHub Pages:** [View FinManager Showcase](https://firdiannugraha-source.github.io/File-manager/)
- **Source Code:** [github.com/firdiannugraha-source/File-manager](https://github.com/firdiannugraha-source/File-manager)

### Installation
1. Download the `.apk` from **Releases**, or extract the **`FinManager-APK`** artifact from the **Actions** tab.
2. Open the APK on your Android device (allow *Install from unknown sources* if prompted).
3. On first launch, grant full storage access (*All files access* on Android 11+ or storage permissions on Android 8–10) so FinManager can manage internal storage and SD cards.

---

## Google Drive Storage Access (Limited to 100 Users)

Built-in **Google Drive** integration uses Google Drive REST API v3 in OAuth **Testing mode**, which limits access to **100 registered Gmail accounts**.

- **To activate Google Drive storage on your account**, please email **[firdiannugraha@gmail.com](mailto:firdiannugraha@gmail.com)** with your **Gmail address** to be added as an authorized test user.
- *(Ingin mengaktifkan fitur penyimpanan **Google Drive** di FinManager? Silakan hubungi **[firdiannugraha@gmail.com](mailto:firdiannugraha@gmail.com)** dengan menyertakan alamat Gmail kamu untuk didaftarkan. Kuota terbatas hanya untuk **100 pengguna** pertama.)*

---

## Overview

**FinManager** (`com.firdian.winfilemanager`) brings a familiar **Desktop Explorer** workflow to Android using **Jetpack Compose** and **Material 3**. It features multi-tab browsing, dual-panel split pane, rich built-in file previews, multi-format archive compression and extraction, cross-window/cross-app drag and drop, and comprehensive desktop-style keyboard shortcuts.

---

## Screenshots

| Home & Quick Access | Details View & PDF Preview Pane |
| :---: | :---: |
| ![FinManager Home](https://raw.githubusercontent.com/firdiannugraha-source/File-manager/main/docs/screenshots/home.jpg) | ![FinManager PDF Preview](https://raw.githubusercontent.com/firdiannugraha-source/File-manager/main/docs/screenshots/preview-pdf.jpg) |

| Action Menu & Utilities | Multi-Window Drag & Drop |
| :---: | :---: |
| ![FinManager Action Menu](https://raw.githubusercontent.com/firdiannugraha-source/File-manager/main/docs/screenshots/%E2%80%8Baction-menu.jpg) | ![FinManager Multi-Window Drag and Drop](https://raw.githubusercontent.com/firdiannugraha-source/File-manager/main/docs/screenshots/%E2%80%8Bdrag-drop-split.jpg) |

| Cross-App Drag & Drop (WhatsApp) |
| :---: |
| ![FinManager Cross-App Drag and Drop](https://raw.githubusercontent.com/firdiannugraha-source/File-manager/main/docs/screenshots/%E2%80%8Bdrag-drop-app.jpg) |

---

## Key Features

### Desktop Explorer–Style Interface & Navigation
- **Full Multi-Tab Browsing:** Open multiple folders in tabs, duplicate tabs, close other/right tabs, and reopen recently closed tabs (`Ctrl+Shift+T`).
- **Split Pane (Dual Panel):** View two directories side by side for faster copying and moving.
- **Multi-Window & Desktop Ready:** Resizeable window with `PROPERTY_SUPPORTS_MULTI_INSTANCE_SYSTEM_UI` (*New window*) and a `900×640dp` default layout tuned for Samsung DeX, ChromeOS, and Android 14+ desktop mode.
- **Collapsible Sidebar & Breadcrumbs:** Quick Access / Pinned folders, Recent folders & files, Drives, Network servers, Google Drive, and accurate SD card breadcrumb navigation.
- **Light & Dark Themes:** Desktop-inspired palette featuring `#0067C0` (WinBlue) in light mode and `#60CDFF` in dark mode.

### 8 View Modes & Organization
- **8 View Modes:** *Extra large icons*, *Large icons*, *Medium icons*, *Small icons*, *List*, *Details*, *Tiles*, and *Content*.
- **Smart Sorting (7 Criteria):** Name (A–Z / Z–A) with **natural sort** (`file2` before `file10`), Size, Date modified, and File type.
- **Grouping & Folder Placement:** *Group by* (None, Name, Type, Date modified, Size) and folder ordering (*Folders first*, *Files first*, or *Mixed*).
- **Custom Color Tags:** Tag important files/folders and filter tagged items quickly.
- **Hidden Items Toggle:** Quickly show or hide dotfiles and hidden directories.

### Safe & Complete File Operations
- **Core Operations & History:** *Copy*, *Cut*, *Paste*, *Undo/Redo*, multi-file *Share*, and a Desktop-style *Command Bar*.
- **Built-In Recycle Bin:** Deleted items move safely to `.FinManagerRecycleBin` with full *Restore* and *Empty Bin* support.
- **Batch Rename & Folder Tools:** Rename multiple files at once, create a *New folder from selection*, and *Flatten folders*.
- **Conflict & Validation Safeguards:** Prevents duplicate names on rename, blocks moving/copying a folder into itself, and provides conflict dialogs (*Replace*, *Skip*, or *Keep Both* with smart numbering).
- **Cancellable Background Tasks:** Long operations run off the main thread with a live progress dialog that stops immediately on cancel while preserving completed records.
- **Mouse-First Drag & Drop & Cross-App Sharing:** Touch stays dedicated to scrolling and tapping; block-select and drag & drop work exclusively with a mouse—including `~0.7s` hover-to-open folders, multi-window drags between two FinManager instances, and dragging files directly into other apps like WhatsApp.

### Multi-Format Archive Support
- **Compression:** Create `.zip` and `.7z` archives directly from selected items (cleans up partial files on failure or cancel).
- **Extraction:** Extract `.zip`, `.rar`, `.7z`, `.tar`, `.gz`, and `.tgz` with **Smart Extract**.
- **Security & Encryption:** Automatic detection for password-protected ZIP/RAR archives (`zip4j` & `junrar`) plus canonical path validation to prevent *zip-slip* attacks.

### Rich Preview & Built-In Text Editor
- **Documents & Data:** Preview **PDF**, **Office XLSX** (memory-efficient streaming reader), **CSV** (quote/multiline parser with delimiter detection), **EPUB**, **Markdown**, and fonts.
- **Media & Graphics:** Image thumbnails, **SVG** rendering (`androidsvg`), and built-in **audio** playback (`MediaPlayer` with error handling).
- **Technical Inspection:** View **APK** details (version, package info) and inspect archive contents without extracting.
- **Syntax Highlighting:** Code coloring for Kotlin, Java, JS/TS, Python, Go, Rust, PHP, SQL, XML/HTML, CSS, YAML, TOML, Gradle, and more.
- **Built-In Text Editor:** Edit and save text files up to **2 MB**, with *Save* safely disabled while loading so files are never overwritten with empty content.

### Productivity Utilities
- **Command Palette (`Ctrl+Shift+P`):** Search and execute app commands from the keyboard.
- **Storage Analysis & Duplicate Finder:** Visualize storage usage, calculate folder sizes, and detect duplicate file groups.
- **Checksum / Hash:** Compute **MD5** and **SHA** hashes.
- **Network Servers & HTTP Downloads:** Add network servers and download files over HTTP with redirect handling, status validation, and `.part` temporary files.
- **Android System Integration:** Appears in *"Open with"* for files/folders from external apps, pins folder shortcuts to the home screen, and sets images as wallpaper or lock screen.

---

## Keyboard Shortcuts

| Action | Default Shortcut |
| :--- | :--- |
| Copy | `Ctrl + C` |
| Cut | `Ctrl + X` |
| Paste | `Ctrl + V` |
| Select all | `Ctrl + A` |
| Move to Recycle Bin | `Delete` |
| Rename | `F2` |
| Properties | `Alt + Enter` |
| Refresh | `F5` |
| Undo | `Ctrl + Z` |
| Redo | `Ctrl + Y` |
| Find | `Ctrl + F` |
| Go to path | `Ctrl + L` |
| Command palette | `Ctrl + Shift + P` |
| Copy path | `Ctrl + Shift + C` |
| New folder from selection | `Ctrl + Shift + N` |
| Smart extract | `Ctrl + Shift + E` |
| Toggle preview pane | `Space` |
| New tab | `Ctrl + T` |
| Close tab | `Ctrl + W` |
| Reopen closed tab | `Ctrl + Shift + T` |
| New window | `Ctrl + N` |
| Back | `Alt + Left` |
| Forward | `Alt + Right` |
| Up one folder | `Alt + Up` |
| Settings | `Ctrl + ,` |

---

## Requirements & Core Libraries

- **Minimum SDK:** Android 8.0 Oreo (API 26)
- **Target / Compile SDK:** Android 14 (API 34)
- **Language & UI:** Kotlin, Jetpack Compose (`compose-bom:2024.06.00`), Material 3, Material Icons Extended
- **Archive & Graphics Libraries:**
  - `net.lingala.zip4j:zip4j:2.11.5` (ZIP & password encryption)
  - `org.apache.commons:commons-compress:1.26.2` & `org.tukaani:xz:1.9` (7z, TAR, GZ)
  - `com.github.junrar:junrar:7.5.5` (RAR)
  - `com.caverock:androidsvg-aar:1.4` (SVG rendering)
- **Key Permissions (`AndroidManifest.xml`):**
  - `MANAGE_EXTERNAL_STORAGE` (Android 11+) / `READ_EXTERNAL_STORAGE` & `WRITE_EXTERNAL_STORAGE` (Android 8–10)
  - `INTERNET` (Network servers & HTTP downloads)
  - `SET_WALLPAPER` (set wallpaper / lock screen)
  - `REQUEST_INSTALL_PACKAGES` (APK installation)

---

## Building from Source

**Prerequisites:** JDK 17 and Gradle 8.9 (or latest Android Studio).

```bash
git clone https://github.com/firdiannugraha-source/File-manager.git
cd File-manager
gradle assembleRelease
```

The built APK will be located at:
`app/build/outputs/apk/release/app-release.apk`

### Automated Builds via GitHub Actions
This repository includes `.github/workflows/build.yml`, which automatically builds the APK on every push to `main`/`master` or via manual trigger (`workflow_dispatch`). Version numbers (`versionCode` & `versionName = "1.0.<run>"`) increment automatically using `GITHUB_RUN_NUMBER`.

To optionally sign your APK with a personal keystore, add these GitHub Repository Secrets:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

---

## Project Structure

```text
.
├── .github/workflows/build.yml          # CI/CD Android APK workflow
├── app/
│   ├── build.gradle.kts                 # SDK config, signing & dependencies
│   └── src/main/
│       ├── AndroidManifest.xml          # Permissions, queries, FileProvider & multi-instance
│       ├── java/com/firdian/winfilemanager/
│       │   ├── MainActivity.kt          # Core FinManager UI & file management logic
│       │   ├── GoogleDriveExplorer.kt   # Inline Google Drive REST API v3 explorer
│       │   └── ui/theme/Theme.kt        # Desktop-inspired Light/Dark themes
│       └── res/                         # App icons, strings, QR donate & file_paths
├── docs/screenshots/                    # Real device screenshots
├── CHANGELOG.md                  # Bugfix & feature changelog
├── index.html                           # GitHub Pages landing page
└── README.md                            # Repository documentation
```

---

## Recent Bugfixes

Highlights from [CHANGELOG.md](CHANGELOG.md) *(otomatis diperbarui oleh GitHub Actions)*:

<!-- CHANGELOG:START -->
- **v1.1.7:** Wi-Fi File Server Lokal (`WifiFileServer.kt`), FTP / FTPS Client (`FtpExplorer.kt`), Batch Rename Lanjutan (`BatchRenameAdvanced.kt`), PDF Viewer Multi-Halaman (`PdfViewerDialog.kt`), Shizuku Explorer (`ShizukuHelper.kt`).
- **v1.1.6:** Inline SMB2 / SMB3 Network Share Explorer (`SmbExplorer.kt`), Mendukung SMB2 & SMB3 secara bawaan (`jcifs-ng:2.1.10`) ditambah opsi toggle kompatibilitas SMBv1 untuk router USB / NAS lama., Input fleksibel IP/Host (`192.168.1.x`) maupun path UNC (`\\PC\Share`) dengan *auto-share discovery* saat kolom Share Name dikosongkan (otomatis menyaring `IPC$`, printer, & *named pipe*)., Mendukung mode *Guest* maupun *Username + Password + Domain* dengan enkripsi kredensial **AES-256-GCM via Android Keystore** dan tombol *Tes Koneksi*., Manajemen file lengkap: browse (*List*/*Grid*), breadcrumb interaktif, filter cepat, buat folder, *rename*, hapus, upload dari penyimpanan lokal, download dengan *progress bar*, serta baca & edit file teks/kode langsung di server SMB., Opsi **HTTP / File URL** lama tetap dipertahankan lewat tab/chip pilihan protokol di dialog *Tambah Server Jaringan*., Enhanced Code & Text Preview + Built-in Code Viewer/Editor (`CodeTextPreview.kt`), *Theme-aware syntax highlighting* otomatis untuk Dark/Light Mode (Kotlin, Java, Python, JS/TS, JSON dengan auto *pretty-print*, Markdown *Rendered/Raw*, XML/HTML, YAML, TOML/INI/`.env`, SQL, Shell/Dockerfile, dan `.log` dengan highlighting `ERROR`/`WARN`/`INFO`)., Render per-baris berbasis `LazyColumn` agar nomor baris tetap sejajar 100% saat *Word Wrap* aktif dan tetap mulus untuk file panjang., Mode terpisah **Preview (Read-Only)** & **Edit** agar keyboard tablet tidak menutupi layar saat membaca file, dilengkapi *unsaved changes guard*, **Find & Replace**, ukuran font (`A-`/`A+`), toggle *Word Wrap* & *Line Numbers*, *Copy to Clipboard*, *Quick Coding Bar* (`Tab`, `{}`, `()`, `[]`, `""`, `->`), dan *Status Bar* (`Ln`, `Col`, jumlah baris, ukuran, UTF-8)., Tetap mendukung tulis-balik (`ContentResolver`) untuk file eksternal dari aplikasi lain., Lokalisasi 4 Bahasa & Perbaikan Build.
- **v1.1.5:** Multi-Bahasa Menyeluruh (ID / EN / 日本語 / 中文), Fix ImageViewer Loading Terus-menerus, Cache Thumbnail (RAM + Disk), Info Penyimpanan & Tombol Eject, Kartu About & Report Bug.
- **v1.1.4:** Fix Dark Mode Font Global, Fix Auto-Update Version Sync, Changelog Otomatis.
- **v1.1.3:** Perbaikan Dark Mode Sidebar, Auto-Updater.
<!-- CHANGELOG:END -->


---

Created by **firdian nugraha** (`com.firdian.winfilemanager`).
