# RustySound

> **Yerel müziğin, kendi düzenin.**  
> **Your music, organized your way.**

RustySound is an Android music player for listening to audio stored on your device. It scans a folder you select, groups tracks by folder, and lets you create playlists that stay on your device.

RustySound, cihazında bulunan müzikleri dinlemek için geliştirilmiş bir Android müzik çalardır. Seçtiğin klasörü tarar, şarkıları klasörlerine göre gruplar ve cihazında saklanan çalma listeleri oluşturmanı sağlar.

---

## Türkçe

### Özellikler

- **Çevrimdışı dinleme:** Seçtiğin yerel müzik klasöründeki dosyaları çalar; müzik akışı veya hesap gerekmez.
- **Klasör ve albüm görünümü:** Müzik klasörlerini tarar, şarkıları klasör adına göre albüm olarak listeler.
- **Kişisel çalma listeleri:** Liste oluşturabilir, şarkı ekleyebilir ve listeleri silebilirsin. Listeler uygulama verilerinde yerel olarak saklanır.
- **Arama:** Müzik kitaplığındaki şarkıları ada göre bul.
- **Arka planda çalma:** Bildirim ve medya kontrolleriyle çalmaya devam eder.
- **Kapak görselleri:** Ses dosyasına gömülü albüm kapağını gösterir.
- **RustySound logosu:** Neon nota simgesi uygulama ikonu ve mini oynatıcıda kullanılır.

### Gereksinimler

- Android 8.0 (API 26) veya üzeri
- Android Studio ve JDK 17
- Android SDK Platform 35

### Android Studio ile derleme

1. Bu depoyu klonla ve Android Studio ile proje klasörünü aç.
2. Gradle eşitlemesinin tamamlanmasını bekle.
3. **Build → Build Bundle(s) / APK(s) → Build APK(s)** seç.
4. Debug APK: `app/build/outputs/apk/debug/app-debug.apk`

Terminalden derlemek için proje kökünde:

```bash
gradle assembleDebug
```

### Kullanım

Uygulamayı aç, **Klasör seç** ile müziklerinin bulunduğu klasörü seç ve Android'in klasör erişim ekranında erişim izni ver. Ardından ana sayfa ve albümlerden şarkılarını dinleyebilir, **Çalma Listeleri** sekmesinden kendi listelerini oluşturabilirsin.

### Teknik bilgiler

- Kotlin
- Jetpack Compose ve Material 3
- AndroidX Media3 ExoPlayer ve MediaSession
- Storage Access Framework (kullanıcının seçtiği klasör için kalıcı erişim)

## English

### Features

- **Offline playback:** Plays audio files from a local folder you choose. No streaming service or account is required.
- **Folder and album views:** Scans music folders and groups tracks by their containing folder.
- **Custom playlists:** Create playlists, add tracks, and delete playlists. Playlist data is stored locally in app preferences.
- **Search:** Find tracks in your library by title.
- **Background playback:** Keeps playing with notification and media controls.
- **Embedded artwork:** Displays cover art embedded in audio files.
- **RustySound branding:** The neon music-note icon is used for the app launcher and mini player.

### Requirements

- Android 8.0 (API 26) or later
- Android Studio and JDK 17
- Android SDK Platform 35

### Build with Android Studio

1. Clone this repository and open the project folder in Android Studio.
2. Wait for Gradle sync to finish.
3. Select **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`

To build from a terminal at the project root:

```bash
gradle assembleDebug
```

### Getting started

Launch the app, choose **Select folder**, and grant access to the folder containing your music when Android prompts you. Browse the home and album views, then create your own collections from the **Playlists** tab.

### Tech stack

- Kotlin
- Jetpack Compose and Material 3
- AndroidX Media3 ExoPlayer and MediaSession
- Storage Access Framework (persisted access to the folder selected by the user)

---

## Project layout

```
app/src/main/
├── java/com/rustysound/
│   ├── Library.kt
│   ├── MainActivity.kt
│   └── PlayerService.kt
├── res/drawable-nodpi/rustysound_icon.png
└── AndroidManifest.xml
```

## License

No license has been added yet. All rights reserved by default unless a license file is included.
