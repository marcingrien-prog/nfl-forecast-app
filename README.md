# NFL Forecast Lab for Android

Prywatna aplikacja Android wyświetlająca prognozy NFL. Przy otwarciu pobiera publiczne wyniki z nflverse i prognozy z [nfl-forecast-feed](https://github.com/marcingrien-prog/nfl-forecast-feed). Ostatni plik prognoz pozostaje dostępny offline. Aplikacja nie wysyła danych użytkownika, nie pokazuje kursów ani zakładów.

Ekran główny pokazuje nadchodzące mecze sezonu regularnego i, gdy źródło publikuje konkretne pary, play-offów. Dotknięcie spotkania otwiera szczegóły: szanse obu drużyn, średnie prognozowanych punktów, osobne zakresy 80%, porównanie z bazowym Elo i opisowe profile zagrywek dostępnych przed prognozą. Ekran nazywa rundy play-offów i opisuje użyty tam model punktów. Logotypy drużyn są pobierane z ESPN CDN i zapisywane prywatnie na urządzeniu po pierwszym pobraniu. Bez wcześniejszego pobrania offline wyświetla się skrót drużyny. Logotypy nie są częścią danych na licencji nflverse.

Od wersji 0.2.2 szczegóły meczu pokazują osobno szanse według Elo i modelu sytuacyjnego oraz ich wagę w prognozie końcowej, jeśli te pola są obecne w feedzie. Starsze zapisane prognozy nadal otwierają się bez tych dodatkowych danych.

W zakładce Actions uruchom ręcznie `Build Android APK` tylko do testów. Po udanej kompilacji pobierz artefakt `nfl-forecast-lab-debug-apk`. To wersja podpisana kluczem debug runnera; kolejne kompilacje mogą mieć inny klucz, więc instalacja nowej wersji może wymagać odinstalowania poprzedniej. Do zwykłych aktualizacji używaj podpisanego wydania. Aplikacja wymaga Androida 8.0 lub nowszego.

## Wydania z trwałym podpisem

Workflow `Build signed private release` buduje APK tylko po ręcznym uruchomieniu. Używa dwóch sekretów prywatnego repozytorium: `NFL_KEYSTORE_B64` (plik JKS zakodowany w Base64) i `NFL_SIGNING_PASSWORD`. Klucz wewnątrz JKS ma alias `nflforecast`, a hasło klucza jest takie samo jak hasło magazynu. Workflow numeruje kolejne wydania przez `versionCode`, korzystając z numeru uruchomienia, oraz sprawdza certyfikat podpisu. Plik JKS i hasło nie mogą trafić do Git; potrzebna jest też niezależna kopia zapasowa, ponieważ utrata klucza uniemożliwi zwykłą aktualizację aplikacji. [Zasady podpisywania Androida](https://developer.android.com/studio/publish/app-signing).

Źródło danych: nflverse i Lee Sharpe, [CC BY 4.0](https://github.com/nflverse/nflverse-data/blob/main/LICENSE.md). Prognozy i wskaźniki wyliczono z danych źródłowych. Kod aplikacji pozostaje w tym prywatnym repozytorium, a publicznie dostępny jest tylko feed prognoz i jego kod przeliczania.

