# FHhiver
Menedżer plików i archiwów na Androida 10 i nowszego: 7z, ZIP, RAR, TAR i ponad 50 innych formatów, wygląd Liquid Glass.

**Budowanie:** `ANDROID_HOME=… gradle assembleRelease`. Podpis: zmienne `FHHIVER_KEY` (plik PKCS12, alias `fhhiver`) i `FHHIVER_PASS`. Klucza nie wrzucaj do repozytorium.
**Silnik:** `native/build.sh` buduje 7-Zip ZS z łatką `native/7zip.patch`. Licencja LGPL i ograniczenie unRAR: `native/LICENCJA-7zip.txt`.
**Test na telefonie (wersja debug):** `adb shell am broadcast -n app.fhhiver/.Proba`, wynik: `adb logcat -s Proba`.

Czcionki Figtree i Bricolage Grotesque: SIL OFL 1.1. Ikony Lucide: ISC.
