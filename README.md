# NFL Forecast Lab for Android

Prywatna aplikacja Android wyświetlająca prognozy NFL. Przy otwarciu pobiera publiczne wyniki z nflverse i prognozy z [nfl-forecast-feed](https://github.com/marcingrien-prog/nfl-forecast-feed). Ostatni plik prognoz pozostaje dostępny offline. Aplikacja nie wysyła danych użytkownika, nie pokazuje kursów ani zakładów.

Ekran główny pokazuje nadchodzące mecze sezonu regularnego i, gdy źródło publikuje konkretne pary, play-offów. Dotknięcie spotkania otwiera szczegóły: szanse obu drużyn, średnie prognozowanych punktów, osobne zakresy 80%, porównanie z bazowym Elo i opisowe profile zagrywek dostępnych przed prognozą. Ekran nazywa rundy play-offów i opisuje użyty tam model punktów. Logotypy drużyn są pobierane z ESPN CDN i zapisywane prywatnie na urządzeniu po pierwszym pobraniu. Bez wcześniejszego pobrania offline wyświetla się skrót drużyny. Logotypy nie są częścią danych na licencji nflverse.

Od wersji 0.2.2 szczegóły meczu pokazują osobno szanse według Elo i modelu sytuacyjnego oraz ich wagę w prognozie końcowej, jeśli te pola są obecne w feedzie. Starsze zapisane prognozy nadal otwierają się bez tych dodatkowych danych.

W zakładce Actions uruchom ręcznie `Build Android APK` tylko do testów. Po udanej kompilacji pobierz artefakt `nfl-forecast-lab-debug-apk`. To wersja podpisana kluczem debug runnera; kolejne kompilacje mogą mieć inny klucz, więc instalacja nowej wersji może wymagać odinstalowania poprzedniej. Do zwykłych aktualizacji używaj podpisanego wydania. Aplikacja wymaga Androida 8.0 lub nowszego.

## Wersja 0.9.9

Widok listy i karty z kaskami przełącza się obok numeru kolejki. Aplikacja pamięta wybór. Podsumowanie wskazuje liczbę dostępnych prognoz, kompletnych raportów obu stron i pełnych głosowań dla kwalifikujących się meczów. Braki można odfiltrować. Terminarz i wyniki używają czasu polskiego. Przy potwierdzonej zmianie godziny starszy typ znika do czasu aktualizacji prognozy. Dane wstępne są oznaczane.

Po udanym obliczeniu generator zapisuje w prywatnym repozytorium dodatkowy plik `seven/ballots/mobile/RRRR_KK.json`. Nie przenoś go do publicznego repozytorium. Najnowszy pakiet trafia do kolejnego prywatnego wydania. Do już zainstalowanej wersji 0.9.9 można go dodać w sekcji Informacje, wybierając „Wczytaj prognozę lub pakiet SPLOT”. Pakiet obejmuje godziny i głosy, a prognozy nadal są pobierane online. Wymagamy zgodnego meczu, kolejki i terminu. Nie wczytujemy zakończonych głosowań ani nie zmieniamy historycznych typów. Brak pliku oznacza użycie zwykłego modelu. Po przejściu z wcześniejszej wersji bezpiecznie wczytaj ponownie potrzebny pakiet, bo stary indeks głosów nie zawierał godzin.

Testy logiki wykonuje `gradle :app:testReleaseUnitTest`. Generator sprawdza się przez `python -B seven/test_weekly.py`. Przed wydaniem sprawdź oba widoki na 320 i 411 dp, większą czcionkę, import, utratę sieci i przejście przez godzinę rozpoczęcia.

## Wydania z trwałym podpisem

Workflow `Build signed private release` buduje APK ręcznie lub po zmianie znacznika wersji na głównej gałęzi. Używa dwóch sekretów prywatnego repozytorium: `NFL_KEYSTORE_B64` (plik JKS zakodowany w Base64) i `NFL_SIGNING_PASSWORD`. Klucz wewnątrz JKS ma alias `nflforecast`, a hasło klucza jest takie samo jak hasło magazynu. Workflow numeruje kolejne wydania przez `versionCode`, korzystając z numeru uruchomienia, oraz sprawdza certyfikat podpisu. Plik JKS i hasło nie mogą trafić do Git; potrzebna jest też niezależna kopia zapasowa, ponieważ utrata klucza uniemożliwi zwykłą aktualizację aplikacji. [Zasady podpisywania Androida](https://developer.android.com/studio/publish/app-signing).

Źródło danych: nflverse i Lee Sharpe, [CC BY 4.0](https://github.com/nflverse/nflverse-data/blob/main/LICENSE.md). Prognozy i wskaźniki wyliczono z danych źródłowych. Kod aplikacji pozostaje w tym prywatnym repozytorium, a publicznie dostępny jest tylko feed prognoz i jego kod przeliczania.

## Cztery sygnały informacyjne SPLOT

W terminarzu opcjonalna etykieta pokazuje podział czterech sygnałów SPLOT. W szczegółach widać wskazania bilansu punktów, wszystkich akcji, gry podaniowej oraz serii i reakcji rywala. Zgodność jest niezależna od sekcji porównującej Elo z modelem sytuacyjnym. Nie zmienia prognozy. Dane starsze, niepełne, z obcym kodem drużyny i mecze play-off nie pokazują panelu.

Przed wydaniem sprawdź wersję z generatorem splot_signals_v1 w nfl-forecast-feed. Importowany JSON musi pasować do swojej migawki. Nie przenoś samych sygnałów między różnymi wersjami danych. Test podziału głosów w tests/SplitTest.java można uruchomić zwykłym JDK razem z SignalSplit.java. Na Androidzie sprawdź terminarz, szczegóły, wersję offline i przejście ze starszego pliku.

## Wersja 0.4.0

Terminarz i ranking używają tych samych prawdopodobieństw. Od 80% model wyróżnia spotkanie REG poza ostatnią kolejką. Procenty dotyczą wyłącznie modelu. Historia w Reliability.java pochodzi z rekonstrukcji do W14 2026. Przy aktualizacji danych uruchom prywatny generator v22/export_reliability.py. Statystyki oficjalnego źródła nie rozliczają siedmiu głosów.

Poniżej 65% w REG o typie decydują minimum cztery z siedmiu głosów. Opcjonalny obiekt splot_seven_v1 zawiera game_id i kody drużyn pod kluczami v1, v4, v5, v6, v7, v8, v12. Brak lub błąd oznacza powrót do typu modelu. Pakiet W15 jest w zasobach. Dla kolejnych tygodni w prywatnym laboratorium po wygenerowaniu siedmiu tabel należy uruchomić research/splot/export_seven.py z wejściowym i wyjściowym plikiem prognoz JSON. Wczytanie gotowego pliku w sekcji informacji zachowuje głosy także po odświeżeniu tej samej kolejki. Nie wstawiaj do feedu danych prywatnych.

Pierwsza prognoza z domyślnego źródła pobrana przed kickoffem jest zapisywana lokalnie w private_predictions_v1. W18 2026 dla grupy od 65% zawiera też próbny wynik modelu z badania 52. Wpisy nie są wysyłane. Automatyczna kopia zapasowa Android jest wyłączona.
