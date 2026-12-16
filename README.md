# NFL Forecast Lab for Android

Prywatna aplikacja Android wyświetlająca prognozy NFL. Przy otwarciu pobiera publiczne wyniki z nflverse i prognozy z [nfl-forecast-feed](https://github.com/marcingrien-prog/nfl-forecast-feed). Ostatni plik prognoz pozostaje dostępny offline. Aplikacja nie wysyła danych użytkownika, nie pokazuje kursów ani zakładów.

W zakładce Actions uruchom `Build Android APK` lub wypchnij zmianę na `main`. Po udanej kompilacji pobierz artefakt `nfl-forecast-lab-debug-apk`. To wersja testowa podpisana kluczem debug runnera; kolejne kompilacje mogą mieć inny klucz, więc aktualizacja zainstalowanej paczki może wymagać odinstalowania poprzedniej. Przed codziennym użyciem potrzebny będzie trwały prywatny klucz podpisu wydania, przechowywany jako sekret repozytorium lub poza nim.

Źródło danych: nflverse i Lee Sharpe, [CC BY 4.0](https://github.com/nflverse/nflverse-data/blob/main/LICENSE.md). Prognozy i wskaźniki wyliczono z danych źródłowych. Kod aplikacji pozostaje w tym prywatnym repozytorium, a publicznie dostępny jest tylko feed prognoz i jego kod przeliczania.
