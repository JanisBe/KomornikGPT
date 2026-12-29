# Zgodność Androida i Angulara

Porównuj te same konta, uprawnienia, grupy i waluty w obu klientach na serwerze testowym. Wykonaj zmianę na jednym
urządzeniu, odśwież drugi klient i sprawdź stan. Powtórz w odwrotnym kierunku. Poniższe punkty są scenariuszami regresji
do wykonania przed publikacją.

| Obszar        | Próba                                                                                      | Oczekiwany wynik                                                                                                    |
|---------------|--------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------|
| Sesja         | Zaloguj się, zmień orientację, przejdź do profilu i wyloguj się                            | Powrót do logowania. Kolejne konto nie widzi danych poprzedniego                                                    |
| Pulpit        | Dwie grupy i dwie waluty, przelewy w obie strony                                           | Zgodne saldo, znaki przelewów i linki do wydatków. PLN dopiero na żądanie                                           |
| Grupy         | Przypnij, zmień ikonę i kolor, przenieś do archiwum                                        | Drugi klient pokazuje preferencje tego użytkownika, saldo pozostaje bez zmian                                       |
| Listy         | Wyszukaj tekst bez polskich znaków, wybierz uczestnika, kategorię, walutę i daty graniczne | Zgodne identyfikatory, kwoty i kolejność w grupie oraz w Moich wydatkach                                            |
| Formularz     | Wpisz „Pizza 45 zł wczoraj”, wznów szkic, zduplikuj wydatek                                | Przed zapisem można zmienić każdą wartość. Ostrzeżenie o duplikacie można anulować                                  |
| Kategorie     | Ustaw regułę, wyłącz automatyczny wybór, zapomnij historię                                 | Ustawienia są wspólne dla konta. Literówka daje tylko sugestię                                                      |
| Notatki       | Dodaj zdjęcie, PDF, komentarz. Spróbuj dodać plik ponad 8 MiB                              | Drugi klient pobiera poprawny plik. Błąd przy tworzeniu z pierwszym załącznikiem nie pozostawia częściowego wydatku |
| Historia      | Zmień wydatek, cofnij, pobierz starsze wpisy. Powtórz po zmianie przez inną osobę          | Zgodny stan przed i po. Serwer odrzuca niedozwolone cofnięcia                                                       |
| Analizy       | Porównaj miesiące, grupy, płatników, kategorie oraz saldo po rozliczeniu                   | Kwoty zgodne do grosza w obrębie jednej waluty                                                                      |
| Udostępnianie | Zeskanuj QR drugą kamerą, otwórz link w przeglądarce bez sesji                             | Dostęp tylko do podglądu grupy z włączonym linkiem                                                                  |

## Różnice platform

- Na karcie Dodaj można wpisać nazwę grupy przed opisem lub wybrać ją ręcznie. Formularz wewnątrz grupy zachowuje tę
  grupę. Parser działa lokalnie i ma osobne testy.
- Szkice, ostatnie kategorie i dane podpowiedzi offline są lokalne dla urządzenia i konta. Szkic nie zawiera pliku. Po
  24 godzinach podpowiedzi offline wygasają.
- Rejestracja klucza dostępu nadal korzysta z przeglądarki. Aparat, systemowy wybór dokumentu, udostępnianie arkuszy i
  aktualizacje APK korzystają z funkcji Androida.
- Zmieniając API, porównaj DTO Springa, modele Angulara oraz dekodowanie danych w Androidzie. Uruchom w katalogu android
  polecenie `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease`.

## Integracja z lokalnym serwerem

Test BackendIntegration tworzy i usuwa grupę, zmienia regułę oraz ustawienie automatycznych kategorii na koncie z V1000.
Używaj osobnej, jednorazowej bazy z migracjami lokalnymi. W profilu local ustaw `--spring.docker.compose.enabled=false`,
adres nasłuchu 127.0.0.1, port 18756 i dane źródła testowego. Sprawdź adres bazy w logu Flyway przed uruchomieniem. Dla
maili użyj lokalnego MailDev.

Z katalogu android z uruchomionym emulatorem wykonaj w PowerShell

```powershell
adb reverse tcp:18756 tcp:18756
try {
    .\gradlew.bat "-PkomornikDebugUrl=http://127.0.0.1:18756" installDebug installDebugAndroidTest
    if ($LASTEXITCODE) { throw "Nie udało się zainstalować APK" }
    $result = adb shell am instrument -w com.janis.komornikgpt.android.debug.test/com.janis.komornikgpt.android.BackendIntegration
    if (($result -join ' ') -notmatch 'BackendIntegration OK') { throw ($result -join " ") }
    $result
} finally {
    adb reverse --remove tcp:18756
}
```

Test korzysta z rzeczywistych klas Kotlin, sesji HTTP i bazy. Obejmuje również transakcję tworzenia wydatku z błędnym
plikiem, pobranie danych załącznika, odtworzenie notatki po cofnięciu usunięcia i częściowe aktualizacje ustawień
kategorii. Nie steruje interfejsem Compose.
