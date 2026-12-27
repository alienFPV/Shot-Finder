# ShotFinder 0.3 (etap 3: podpowiedzi kadru)
Aparat na Androida, który sam znajduje dobry kadr w tym, co widzi, i prowadzi do niego ramką oraz zoomem. Wszystko liczy się w telefonie, bez internetu.

Android 10 lub nowszy. Ramka podąża za sceną dzięki żyroskopowi.

## Jak używać
1. Skieruj tylny aparat na scenę i chwilę nie ruszaj telefonem albo dotknij **✦ Znajdź kadr**.
2. Idź za strzałką, aż kropka znajdzie się w kółku na środku. Zoom ustawi się sam.
3. Ramka zielenieje i telefon wibruje: zrób zdjęcie.

„Inny kadr” pokazuje kolejną propozycję, „Auto” włącza i wyłącza samoczynne szukanie, „Obiekty” pokazuje wykryte przedmioty.

## Jak to działa
- `framing/ShotComposer.kt`: zasady kompozycji (trójpodział, horyzont, główny motyw, spokojne brzegi) wybierają kandydatów.
- `analysis/AestheticModel.kt`: sieć NIMA ocenia do 24 kadrów i rozstrzyga między nimi.
- `framing/ViewGeometry.kt`: zamienia kadr na kierunek w przestrzeni i podpowiedzi ruchu.

Ramka śledzi obrót telefonu, a nie chodzenie. Przy bliskich przedmiotach po zmianie miejsca wyszukaj kadr ponownie.

## APK bez instalowania czegokolwiek (GitHub)
1. Wgraj ZAWARTOŚĆ tego folderu (razem z `.github`) do głównego katalogu repozytorium.
2. Zakładka Actions → APK → poczekaj na zielony wynik.
3. Pobierz `ShotFinder.apk` z Releases i zainstaluj na telefonie.

## Android Studio
Open → ten folder → Sync → Run (telefon z włączonym debugowaniem USB).

Uwaga: APK z GitHuba ma za każdym razem nowy klucz debug, więc przed instalacją nowszej wersji odinstaluj starą.

## Model
`app/src/main/assets/aesthetic.tflite` powstał z wag MobileNet z projektu [idealo/image-quality-assessment](https://github.com/idealo/image-quality-assessment) (Copyright 2018 idealo internet GmbH, licencja Apache 2.0). Zmiany: konwersja do TensorFlow Lite (float16), wyjściem jest średnia ocena zamiast rozkładu ocen. Tekst licencji: `LICENSE-idealo.txt`.
