# AnchoFilms

Sunucu yok, API key yok, "lütfen giriş yapın" yok. Evet, 2027 yılında gerçekten kendi kendine yeten bir film uygulaması.

- **Tamamen bağımsız** — `movies.db` dosyasını at, çalışsın
- **Kırık link derdi minimum** — ölü linki otomatik yenilemeye çalışır
- **Yerleşik oynatıcı** — Media3 / ExoPlayer, yerel HLS proxy, altyazı, DLNA TV'ye yansıtma

## Kurulum

1. `movies.db` dosyasını şuraya bırak:
   ```
   app/src/main/assets/movies.db
   ```
2. `Build.bat` çalıştır (JDK 17 + Android SDK API 35 + Gradle 8.11.1).

Çıktı: `app/build/outputs/apk/release/app-release.apk`
