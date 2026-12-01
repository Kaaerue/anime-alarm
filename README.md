# Anime Alarm Custom (Native Android `AlarmManager` + Web)

Aplikasi alarm anime kustom dengan dukungan **`AlarmManager.setAlarmClock()` native Android**, sehingga alarm tetap berbunyi tepat waktu, menyalakan layar terkunci (*lockscreen*), dan menampilkan karakter/suara kustom meskipun aplikasi ditutup total dari *Recent Apps* maupun setelah HP di-restart.

## Fitur Utama
- **Native `AlarmManager` + Foreground Service:** Menembus Doze Mode Android, memakai saluran audio *Alarm* (`USAGE_ALARM`), serta otomatis menjadwalkan ulang alarm saat HP restart (`BOOT_COMPLETED`).
- **Lockscreen Full-Screen Ringing UI:** Layar penuh native menampilkan foto karakter bulat, nama karakter, jam, label, dialog karakter, tombol **Snooze 5 Menit**, dan **Matikan Alarm**.
- **Audio & Avatar Kustom:** File MP3/WAV/OGG dan gambar karakter disimpan langsung ke penyimpanan internal aplikasi Android.

## Cara Update & Build APK di GitHub Actions
1. Ekstrak seluruh isi `anime-alarm-fixed.zip` menimpa folder proyekmu.
2. Push ke branch `main`:
   ```bash
   git add . && git commit -m "Fix syntax errors and update GitHub Actions workflow" && git push -u origin main
   ```
3. Buka tab **Actions** di GitHub dan unduh artifact **`Anime-Alarm-Native-Debug-APK`**.
