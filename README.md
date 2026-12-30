# NFL Forecast Lab for Android

Aplikacja na Androida wyświetlająca prognozy NFL. Przy otwarciu pobiera publiczne wyniki z nflverse i prognozy z [nfl-forecast-feed](https://github.com/marcingrien-prog/nfl-forecast-feed). Ostatni plik prognoz pozostaje dostępny offline. Aplikacja nie wysyła danych użytkownika, nie pokazuje kursów ani zakładów.

Ekran główny pokazuje nadchodzące mecze sezonu regularnego i, gdy źródło publikuje konkretne pary, play-offów. Dotknięcie spotkania otwiera szczegóły: szanse obu drużyn, średnie prognozowanych punktów, osobne zakresy 80%, porównanie z bazowym Elo i opisowe profile zagrywek dostępnych przed prognozą. Ekran nazywa rundy play-offów i opisuje użyty tam model punktów. Logotypy drużyn są pobierane z ESPN CDN i zapisywane prywatnie na urządzeniu po pierwszym pobraniu. Bez wcześniejszego pobrania offline wyświetla się skrót drużyny. Logotypy nie są częścią danych na licencji nflverse.

Od wersji 0.2.2 szczegóły meczu pokazują osobno szanse według Elo i modelu sytuacyjnego oraz ich wagę w prognozie końcowej, jeśli te pola są obecne w feedzie. Starsze zapisane prognozy nadal otwierają się bez tych dodatkowych danych.

## Instalacja na telefonie

Po pierwszej udanej publikacji pobierz [podpisany APK](https://github.com/marcingrien-prog/nfl-forecast-app/releases/latest/download/nfl-forecast-lab.apk) z [GitHub Releases](https://github.com/marcingrien-prog/nfl-forecast-app/releases). Wymagany jest Android 8 lub nowszy. Jeśli masz wcześniejsze podpisane wydanie, zainstaluj aktualizację bez odinstalowywania aplikacji. Jeśli Android odrzuci aktualizację, sprawdź wersję i podpis przed usunięciem jakichkolwiek danych.

Plik `SHA256SUMS.txt` przy wydaniu służy do sprawdzenia pobranego pliku. Workflow `Build Android APK` przygotowuje wyłącznie wersję testową z osobnym podpisem.

## Wersja 0.13.0

- **Mecze** otwierają terminarz nadchodzących spotkań. Zobacz liczbę meczów w kolejce i w poszczególnych dniach. Kafelek dnia filtruje listę, a „Cała” przywraca widok kolejki. Strzałki zmieniają kolejkę w zakresie dostępnym w źródle. Zakończone mecze znajdziesz w Wynikach.
- Dni i godziny odpowiadają strefie Europe/Warsaw, również na przełomie roku. Jeżeli źródło podaje tylko datę, aplikacja zachowuje ją bez dopisywania godziny.
- Wybierz parę drużyn, żeby przejść do widoku z zawodnikami. Przesuwaj palcem między meczami z wybranego okresu. Wstecz lub zakładka Mecze przywracają miejsce na liście. Powiadomienia nadal otwierają wskazane spotkanie.
- **Karty i ranking** zawierają pełny przegląd prognoz z filtrami dla danej kolejki. Spotkania bez prognozy pokazują parę, termin i dostępne informacje o stadionie. Po publikacji zgodnej prognozy odblokują się typ i analiza.

## Wersja 0.12.0

- Każdy z 32 klubów ma dwie ilustracje zawodnika w kasku i koszulce drużyny. Goście stoją po lewej w jasnym stroju, gospodarze po prawej w klubowych barwach. Wizerunki są umowne i dostępne offline. Nie przedstawiają potwierdzonych składów ani wariantu stroju wybranego na dany dzień.
- **Wyniki** pokazują ostatni mecz oraz listę wyników według dni. Wybierz spotkanie, aby przejrzeć akcje.
- **Trafność** prezentuje skuteczność dla wybranego źródła i sezonu, rozliczone typy oraz liczbę oczekujących. Dotknij „Jak liczymy trafność?”, aby sprawdzić, skąd pochodzą dane.
- **Info** pokazuje dostępność prognoz, aktualnych raportów obu ekip i pełnych głosowań SPLOT. Kreska oznacza, że w tej kategorii nie ma spotkań do policzenia. Terminarz, Strefa kolejki i play-offy używają tej samej typografii i kolorystyki.
- Testy obejmują 64 różne warianty zawodników, historyczne skróty klubów i nawigację między wszystkimi zakładkami.

## Wersja 0.11.0

- **Mecze** otwierają się na najbliższej prognozie. Przeciągnij w bok albo użyj strzałek. Numer kolejki i licznik otwierają terminarz z rankingiem, filtrami i wyborem kart lub listy. Strefa oraz drabinka play-off pozostają dostępne.
- **Analiza meczu** rozdziela szanse zwycięstwa, zaokrąglone średnie punktów i ostateczny typ. SPLOT może wskazać inny zespół niż procentowy faworyt. Mapa porównuje akcje ofensywy z akcjami dopuszczonymi przez obronę przeciwnika w tej samej sytuacji. Odsetki dotyczą udanych zagrań, także w ostatnich 20 jardach. Ilu rywali wyprzedzi drużyna po zwycięstwie lub porażce, pokazuje uproszczona symulacja rozstawienia z wyników sprzed kolejki.
- **Detektor porażek** wyświetla osobno modelowe ryzyko przegranej i poziom alarmu. Każdy warunek to jeden punkt, a potwierdzone osłabienie według istniejącej reguły składu to dwa. Poziomy od 0, 1, 2 i 4 punktów są eksperymentalne. Nie zmieniają typów ani skuteczności. W wierszach można rozwinąć przesłanki. Brak danych nie jest potwierdzeniem pełnego składu. Zgodność par SPLOT liczymy tylko z dostępnych, zakończonych wcześniejszych kolejek, począwszy od 15. kolejki 2026.
- **10 000 symulacji** losuje zwycięzcę według wyświetlanych szans, a następnie historyczny wynik z wygraną tej samej strony. Wagi zależą od odległości od prognozowanej sumy i różnicy punktów. Dogrywka pochodzi z wylosowanego spotkania. Remisy są pominięte. Warianty bez QB, dwóch graczy linii lub dwóch obrońców uwzględniają wyłącznie dodatkowy wpływ największej absencji po każdej stronie. Nie modyfikują zapisanego typu.
- **Podobne mecze** porównują maksymalnie 80 wcześniejszych rozstrzygniętych spotkań sezonu regularnego. W archiwum faworyta wyznacza osobne Elo, aktualizowane po całej kolejce. Analiza historyczna alarmów dotyczy tylko trzech warunków. Są nimi przewaga rywala w formie skorygowanej o oczekiwania Elo o minimum jedną wygraną na pięć spotkań, minimum trzy dni mniej na odpoczynek lub ostatnia kolejka. To opis historyczny, który nie sprawdza jeszcze całego detektora.
- **Przed meczem** pokazuje czas do rozpoczęcia i informacje o składach. Możesz włączyć powiadomienia dla jednego lub kilku spotkań. Android sprawdza raporty w tle przez ostatnie 48 godzin. Potrzebuje internetu, może opóźniać sprawdzanie i po ponownym uruchomieniu telefonu wznawia obserwację po otwarciu aplikacji. Stan obserwacji jest lokalny.
- **Wyniki** otwierają oś zmian wyniku i strat piłki. Aplikacja sprawdza zgodność ostatniego zdarzenia z wynikiem końcowym. Porównanie korzysta z ostatniego zapisanego typu na telefonie albo datowanej prognozy z archiwum publicznego. Bez wcześniejszego zapisu nie przypisuje historycznego alarmu.

Dodatkowe dane [studia meczowego](https://github.com/marcingrien-prog/nfl-forecast-feed/blob/main/nfl_forecast/studio.py) są odświeżane niezależnie od modelu. Historia spotkań i zagrań pochodzi z [nflverse](https://github.com/nflverse/nflverse-data) (CC BY 4.0). Prognoza dla okolicy stadionu na otwartym powietrzu pochodzi z [Open-Meteo](https://open-meteo.com/) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)). Wybieramy najbliższą godzinę, zaokrąglamy wartości i pomijamy odczyty starsze niż doba lub z innego terminu. Urządzenie pobiera wspólny pakiet danych i nie udostępnia lokalizacji.

## Wersja 0.10.0

- W zakładce **Mecze → Strefa** mecz tygodnia ma najmniejszą różnicę szans wśród dostępnych prognoz. Radar pokazuje rozbieżności między modelem a SPLOT, zmianę typu wskutek korekty, przeciwny wybór modeli lub szanse faworyta do 55%. To kryteria przeglądu, bez dodatkowego szacowania ryzyka.
- **Strefa → Play-off** prowadzi przez 13 własnych wyborów. Rozstawienie opiera się na odsetku zwycięstw w sezonie regularnym. Czterech liderów dywizji wyprzedza pozostałe drużyny, remis liczy się za pół wygranej, a przy równym bilansie decyduje skrót klubu. To uproszczona symulacja. Oficjalne pary są w terminarzu. W kolejnej rundzie najlepszy zespół konferencji gra z najniżej rozstawionym zwycięzcą. Zmiana wyboru usuwa zależne pary. Typy gracza pozostają na telefonie i nie wpływają na model ani trafność.
- Szczegóły meczu pokazują oświetlenie w barwach gospodarza, nazwę stadionu z terminarza i krótkie zderzenie kasków. Ustawienie systemowe wyłączające animacje jest respektowane. Tła to ilustracje.
- **Dlaczego taki typ?** porównuje modele i głosy. **Historia szans** pokazuje zmiany bazowego prawdopodobieństwa dla gospodarza przed korektami i głosowaniem. Łączy archiwum z maksymalnie 48 lokalnymi pomiarami dla tego samego terminu. Importowane prognozy korzystają tylko z własnej historii. Wykres powstaje po pierwszej zmianie widocznej z dokładnością do 0,1 punktu procentowego. Jeśli telefon zapisał wpływ korekt, ich wynik pokazuje się osobno.

Dane startowe po 16. kolejce 2026 pochodzą z [nflverse](https://github.com/nflverse/nfldata/blob/master/data/games.csv). Aplikacja odświeża terminarz i projekcję przy pobieraniu wyników.

## Wersja 0.9.10

Terminarz domyślnie pokazuje duże karty z kaskami i procentami. W zakładce Info wybierz „Widok meczów”, żeby przełączyć widok na listę kompaktową. Aplikacja pamięta wybór. W Info znajdziesz również liczbę dostępnych prognoz, kompletnych raportów obu drużyn i pełnych głosowań SPLOT. Braki można odfiltrować. Terminarz i wyniki używają czasu polskiego. Przy potwierdzonej zmianie godziny starszy typ znika do czasu aktualizacji prognozy. Dane wstępne są oznaczane.

Generator [Weekly SPLOT ballots](.github/workflows/seven.yml) uruchamia się przy upublicznieniu projektu, według harmonogramu i na żądanie. Po udanym obliczeniu zapisuje do repozytorium głosy i [pakiet dla Androida](seven/ballots/mobile) o nazwie `RRRR_KK.json`. Obliczenia i wydanie APK przebiegają niezależnie. Wersja instalacyjna zawiera najnowszy pakiet dostępny w momencie pobrania kodu do budowania. Jeśli głosy pojawią się później, pobierz plik JSON dla właściwej kolejki. W aplikacji od 0.9.9 wybierz „Informacje” i „Wczytaj prognozę lub pakiet SPLOT”.

Aplikacja sprawdza zgodność drużyn, kolejki i godziny rozpoczęcia. Import pomija rozpoczęte spotkania i nie zmienia historii. Bez głosów aplikacja korzysta z podstawowego modelu. Po przejściu ze starszej wersji wczytaj ponownie potrzebny pakiet, bo poprzedni indeks głosów nie zawierał godzin.

Testy logiki wykonuje `gradle :app:testReleaseUnitTest`. Generator sprawdza się przez `python -B seven/test_weekly.py`. Przed wydaniem sprawdź oba widoki na 320 i 411 dp, większą czcionkę, import, utratę sieci i przejście przez godzinę rozpoczęcia.

## Wydania z trwałym podpisem

[Build signed Android release](.github/workflows/build-release.yml) działa na `main` w oryginalnym repozytorium. Startuje po zmianie widoczności na publiczną, po zmianie znacznika wersji w `.github/version-*` lub ręcznie z zakładki Actions. Przy kolejnych wydaniach zmień domyślne `versionName` w `app/build.gradle.kts` i dodaj pasujący znacznik. Kod wersji Androida to numer uruchomienia powiększony o 28, czyli numer ostatniego prywatnego wydania.

Testy i kompilacja odbywają się bez danych podpisu. Dopiero krok podpisujący używa sekretów GitHub Actions `NFL_KEYSTORE_B64` oraz `NFL_SIGNING_PASSWORD`. Alias w magazynie JKS to `nflforecast`. Hasło klucza jest takie samo jak hasło magazynu. Klucz i hasło przechowuj poza repozytorium wraz z bezpieczną kopią zapasową.

Przed publikacją proces sprawdza identyfikator aplikacji, wersję, podpis oraz zgodność certyfikatu z wydaniem 0.9.8. Osobne zadanie sprawdza sumę kontrolną i publikuje APK i plik z sumą SHA-256 w GitHub Releases wyłącznie dla publicznego repozytorium. Więcej informacji zawierają [zasady podpisywania Androida](https://developer.android.com/studio/publish/app-signing).

Źródło danych: nflverse i Lee Sharpe, [CC BY 4.0](https://github.com/nflverse/nflverse-data/blob/main/LICENSE.md). Prognozy i wskaźniki wyliczono z danych źródłowych.

## Cztery sygnały informacyjne SPLOT

W terminarzu opcjonalna etykieta pokazuje podział czterech sygnałów SPLOT. W szczegółach widać wskazania bilansu punktów, wszystkich akcji, gry podaniowej oraz serii i reakcji rywala. Zgodność jest niezależna od sekcji porównującej Elo z modelem sytuacyjnym. Nie zmienia prognozy. Dane starsze, niepełne, z obcym kodem drużyny i mecze play-off nie pokazują panelu.

Przed wydaniem sprawdź wersję z generatorem splot_signals_v1 w nfl-forecast-feed. Importowany JSON musi pasować do swojej migawki. Nie przenoś samych sygnałów między różnymi wersjami danych. Test podziału głosów w tests/SplitTest.java można uruchomić zwykłym JDK razem z SignalSplit.java. Na Androidzie sprawdź terminarz, szczegóły, wersję offline i przejście ze starszego pliku.

## Wersja 0.4.0

Terminarz i ranking używają tych samych prawdopodobieństw. Od 80% model wyróżnia spotkanie REG poza ostatnią kolejką. Procenty dotyczą wyłącznie modelu. Historia w Reliability.java pochodzi z rekonstrukcji do W14 2026. Przy aktualizacji danych uruchom prywatny generator v22/export_reliability.py. Statystyki oficjalnego źródła nie rozliczają siedmiu głosów.

Poniżej 65% w REG o typie decydują minimum cztery z siedmiu głosów. Opcjonalny obiekt splot_seven_v1 zawiera game_id i kody drużyn pod kluczami v1, v4, v5, v6, v7, v8, v12. Brak lub błąd oznacza powrót do typu modelu. Głosy nie zawierają dziennika użytkownika. Przy kolejnych aktualizacjach tej samej kolejki aplikacja zachowuje zgodne głosy.

Pierwsza prognoza z domyślnego źródła pobrana przed kickoffem jest zapisywana lokalnie w private_predictions_v1. W18 2026 dla grupy od 65% zawiera też próbny wynik modelu z badania 52. Wpisy nie są wysyłane. Automatyczna kopia zapasowa Android jest wyłączona.
