# ShotFinder 0.2 (etap 2: wykrywanie i śledzenie obiektów)
Shot Finder to aplikacja typu frame tyle że na Android

Aparat CameraX, zapis do Pictures/ShotFinder, lampa, zoom, przedni/tylny aparat. Obiekty: ML Kit + EfficientDet-Lite0. Podpowiedzi kadrów jeszcze nie ma.
Android 10 lub nowszy.

## APK bez instalowania czegokolwiek (GitHub)
1. Utwórz repozytorium i wgraj ZAWARTOŚĆ tego folderu (razem z `.github`) do jego głównego katalogu.
2. Zakładka Actions → APK → poczekaj na zielony wynik.
3. Pobierz artefakt ShotFinder-debug, rozpakuj, zainstaluj `app-debug.apk` na telefonie.

## Android Studio
Open → ten folder → Sync → Run (telefon z włączonym debugowaniem USB).

Uwaga: APK z GitHuba ma za każdym razem nowy klucz debug, więc przed instalacją nowszej wersji odinstaluj starą.
