# DroidDirStat

A disk usage analyzer for Android in the spirit of WinDirStat, and the little brother of
[TuxDirStat](https://github.com/Gubir34/TuxDirStat): a folder list sorted by size, a list of file
types and a shaded (cushion) treemap where every file is a box. The multithreaded scanner reads a
whole phone in seconds.

*Türkçe özet [aşağıda](#türkçe).*

<p>
<img src="docs/screenshots/main.png" alt="Treemap and folder list" width="200">
<img src="docs/screenshots/types.png" alt="File types, JPEG files lit up" width="200">
<img src="docs/screenshots/cleanup.png" alt="Cleanup suggestions" width="200">
<img src="docs/screenshots/folder-tr.png" alt="Color by age, Turkish interface" width="200">
</p>

## Features

- **Treemap, folder list and type list** that stay in sync. Tap a box to select a file,
  double-tap to open its folder, long-press for actions. Same squarified cushion treemap and the
  same colors as TuxDirStat.
- **Types**: every extension with its size, share and file count; tap one to light up its files in
  the treemap.
- **Color by age**: see at a glance which data you have not touched in years.
- **Cleanup suggestions** made for phones: media in the gallery trash (`.trashed-*`), thumbnail
  caches, unfinished downloads, APK installers, empty folders, log files, and for review: old
  downloads, WhatsApp / Telegram media, leftover cache folders and very large videos.
- **Duplicate files**: compares sizes, then the first 64 KB, then whole files. Hard links are not
  counted, and you are warned before deleting every copy.
- **Largest files** anywhere below the current folder.
- **Search** by name, size, age or type, with the same syntax as TuxDirStat:
  `*.mp4 >100M older:1y`, `type:video`, `ext:apk`, `path:whatsapp`, `is:dir`.
- Open, share and delete files; deleted media is removed from the gallery database too.
- Size on disk or apparent size, internal storage and SD cards / USB drives.
- English and Turkish, Material You colors, light and dark theme, phones and tablets (side by side in
  landscape).
- **No internet permission.** Nothing ever leaves the phone.

## Permissions

To read every folder DroidDirStat asks for *All files access* (`MANAGE_EXTERNAL_STORAGE`) on
Android 11 and later, and for the storage permission on older versions. Android does not let any app
look inside the folders of other apps (`Android/data`, `Android/obb`); those are shown as unreadable.

## Build

Needs JDK 17+ and the Android SDK (platform 35).

```sh
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit and screenshot tests (Robolectric)
./gradlew recordRoborazziDebug   # redraws docs/screenshots
```

Every push builds a debug APK in GitHub Actions (*Actions → Android → Artifacts*).

## Code

| Path                    | What                                                                     |
|-------------------------|--------------------------------------------------------------------------|
| `scan/Scanner.kt`       | fork/join scanner over `lstat(2)`; no symlinks, stays on one file system  |
| `scan/FileTypes.kt`     | extension table, categories, TuxDirStat palette                          |
| `treemap/Treemap.kt`    | squarified layout and cushion shading, ported from TuxDirStat            |
| `tools/`                | cleanup suggestions, duplicates, search                                  |
| `ui/`                   | Jetpack Compose interface                                                |

## License

GPL-3.0-or-later, see [LICENSE](LICENSE).

## Türkçe

DroidDirStat, Android için WinDirStat tarzı bir disk kullanım analizcisidir ve
[TuxDirStat](https://github.com/Gubir34/TuxDirStat)'ın Android kardeşidir: boyuta göre sıralı
klasörler, dosya türleri listesi ve her dosyanın bir kutu olduğu gölgeli treemap.

- Treemap'te bir kutuya **dokun** seç, **çift dokun** klasörüne gir, **uzun bas** işlemleri gör.
- **Temizlik önerileri**: galeri çöpündeki medya, küçük resim önbellekleri, yarım indirmeler, APK
  dosyaları, boş klasörler, günlükler; ayrıca gözden geçirmen için eski indirmeler, WhatsApp /
  Telegram medyası, artık önbellek klasörleri ve büyük videolar.
- **Yinelenen dosyalar**, **en büyük dosyalar**, **yaşa göre renklendirme** ve TuxDirStat ile aynı
  sözdizimiyle **arama** (`*.mp4 >100M older:1y`).
- Türkçe ve İngilizce arayüz. **İnternet izni yok**, hiçbir veri telefondan çıkmaz.

Android 11 ve sonrasında tüm klasörleri okuyabilmek için *Tüm dosyalara erişim* izni ister.
`Android/data` ve `Android/obb` içindeki uygulama klasörlerini Android hiçbir uygulamaya açmaz.
