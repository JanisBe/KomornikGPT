# Plan implementacji KomornikGPT na Androida

APK korzysta z istniejących kont i danych Spring Boot. Dla każdej funkcji porównujemy wynik na Androidzie i w Angularze
na tych samych danych testowych.

| Etap                              | Zakres                                                                                                                                               | Kryterium odbioru                                                                                                          |
|-----------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------|
| 1. Sesja i lista grup             | Logowanie, ciasteczka, odnowienie tokenu, lista własnych grup i wylogowanie. Wdrożone.                                                               | Test na emulatorze przechodzi od logowania przez odnowienie tokenu do wylogowania.                                         |
| 2. Szczegóły grupy                | Członkowie, waluty, historia wydatków, płatnik i status rozliczenia. Wdrożone.                                                                       | APK pokazuje te same kwoty i daty co web. Działają powrót, odświeżanie i ponowienie po błędzie odczytu.                    |
| 3. Zapisy wydatków                | Dodawanie, edycja, usuwanie, kategoria, płatnik, waluta i podział kwot. Zaimplementowane.                                                            | Zapis z APK jest widoczny w webie. Podział zachowuje sumę także przy reszcie jednego grosza. Błąd API zachowuje formularz. |
| 4. Rozliczenia i grupy            | Podgląd, przeliczenie i zatwierdzenie rozliczeń, tworzenie i edycja grup, zaproszenia i usuwanie. Zaimplementowane.                                  | Rozliczenia wielowalutowe są zgodne z webem.                                                                               |
| 5. Moje wydatki, profil i eksport | Historia płatnika, XLSX, udostępnianie, zmiana profilu i hasła. Zaimplementowane.                                                                    | Zawartość arkusza odpowiada widocznym danym. Zmiany profilu pojawiają się w webie.                                         |
| 6. Konto i linki                  | Sesja chroniona przez Keystore, rejestracja i odzyskiwanie hasła, App Links, podgląd grup, OAuth oraz klucze dostępu przez przeglądarkę. Kod gotowy. | Pełne testy App Links oraz logowania zewnętrznego po skonfigurowaniu podpisu i wdrożeniu serwera.                          |
| 7. Dystrybucja                    | Build Gradle, CI i opcjonalny podpis release. Pliki debug APK i release AAB z lokalnej kompilacji.                                                   | Podpisany build przetestowany na fizycznym urządzeniu i udostępniony na ścieżce wewnętrznej Google Play.                   |

Kwoty na APK używają `BigDecimal`, a wyniki rozliczeń i przeliczania kursów pochodzą z backendu. Konfigurację App Links,
podpisu i wdrożenia opisuje
[README](README.md).

## Weryfikacja przed dystrybucją

- Lokalny Spring Boot z PostgreSQL i skrzynką testową obsłużył grupy, wydatki, rozliczenia, odczyt przez link, zapis
  profilu oraz rejestrację, reset hasła i ustawienie hasła z zaproszenia. Test usuwania grupy obejmuje grupę zawierającą
  wydatki i podziały.
- Na emulatorze sprawdzono logowanie, formularze grupy i wydatku, rozliczenie, historię własnych wydatków, arkusz XLSX,
  profil, wylogowanie i podgląd grupy z linku. Testy jednostkowe obejmują podział kilku groszy i brak ujemnych udziałów
  oraz wymianę jednorazowego kodu sesji.
- Odbiór środowiska docelowego obejmuje weryfikację domeny HTTPS, każdy produkcyjny przepływ OAuth, utworzenie i użycie
  klucza dostępu w systemowej przeglądarce, przywrócenie sesji po zamknięciu procesu oraz podpisany AAB w wewnętrznej
  dystrybucji Google Play.
