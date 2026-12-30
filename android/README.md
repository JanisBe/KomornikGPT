# Komornik na Androida

Projekt Kotlin i Jetpack Compose. APK obsługuje grupy i zaproszenia, wydatki z podziałem kwot, rozliczenia
wielowalutowe, własne wydatki, eksport XLSX oraz profil. Logowanie hasłem i odzyskiwanie konta korzystają z API Spring
Boot. Google i logowanie kluczem dostępu korzystają z Android Credential Manager. GitHub i Facebook korzystają z
przeglądarki
systemowej. Zobacz [plan migracji](PLAN.md).

## Budowanie

GitHub Actions używa numeru uruchomienia workflow Android jako numeru PATCH. Wydanie `android-N`
ma wersję `0.3.N` i kod `N + 2`. Lokalnie bez `KOMORNIK_ANDROID_VERSION_CODE` powstaje wersja `0.3.0` z kodem 2.

Otwórz katalog `android/` w Android Studio lub użyj Gradle Wrappera. Potrzebujesz JDK 21 lub nowszego, Android SDK 37 i
urządzenia lub emulatora z API 26 lub nowszym.

```powershell
cd android
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug :app:bundleRelease
```

Plik instalacyjny znajdziesz w `app/build/outputs/apk/debug/app-debug.apk`. Na urządzeniu podłączonym przez ADB możesz
też uruchomić zadanie Gradle `:app:installDebug`. Pakiet do dystrybucji powstaje w `app/build/outputs/bundle/release/`.

## Połączenie z backendem

Domyślny adres to `https://komornik.uno`. Aby połączyć standardowy emulator z lokalnym backendem uruchomionym na porcie
8080, użyj:

```powershell
.\gradlew.bat :app:installDebug "-PkomornikDebugUrl=http://10.0.2.2:8080"
```

Adres jest ustawiany podczas budowania. Wariant release korzysta z produkcyjnego HTTPS. Dla HTTPS token odświeżania
sesji jest szyfrowany kluczem z Android Keystore. W wariancie z lokalnym serwerem HTTP sesja pozostaje w pamięci
procesu.

## Logowanie kluczem dostępu

Na Androidzie 9 i nowszym przycisk klucza otwiera systemowy wybór poświadczeń. Weryfikacja użytkownika
może użyć biometrii lub blokady ekranu. Rejestracja klucza z profilu i opcja zapasowa logowania otwierają
przeglądarkę. Przy lokalnym HTTP dostępne jest logowanie e-mailem.

Przed testem natywnym wdroż backend na domenie HTTPS odpowiadającej WEBAUTHN_RP_ID.
ANDROID_APP_LINKS_RELEASE_SHA256 określa zaufane certyfikaty podpisujące wydanie. Backend publikuje dla nich
relację delegate_permission/common.get_login_creds i dodaje odpowiadające im originy Androida do WebAuthn.
Dla osobnej domeny testowej ustaw ANDROID_APP_LINKS_DEBUG_SHA256 i ANDROID_PASSKEYS_ENABLE_DEBUG=true.
Nie włączaj certyfikatów debug w produkcji. Sprawdź logowanie istniejącym kluczem, anulowanie okna systemowego
i powrót do logowania w przeglądarce przy braku klucza.

## Logowanie przez Google

Przycisk Google otwiera systemowy wybór konta przez Android Credential Manager. Spring Boot wydaje jednorazowe wyzwanie,
weryfikuje podpis i odbiorcę tokenu Google, a następnie zakłada sesję aplikacji. Natywne logowanie obsługuje
zweryfikowane adresy Gmail i Google Workspace, które można bezpiecznie dopasować do istniejących kont po e-mailu.

1. W projekcie Google Cloud zarejestruj klienta OAuth typu **Android** dla każdej dystrybuowanej kombinacji
   identyfikatora pakietu i odcisku **SHA-1** certyfikatu podpisującego. Pakiet release to
   `com.janis.komornikgpt.android`, a debug to
   `com.janis.komornikgpt.android.debug`. Dla Google Play użyj certyfikatu **App signing**.
2. W tym samym projekcie użyj klienta OAuth typu **Web application**, który jest skonfigurowany w Spring Boot przez
   `GOOGLE_CLIENT_ID`. Backend przekazuje publiczny identyfikator klienta APK podczas rozpoczynania logowania.
3. Wdróż backend przed publikacją nowej wersji APK. Sprawdź logowanie na urządzeniu z usługami Google Play, używając
   podpisanego wariantu aplikacji i serwera HTTPS.

## Wdrożenie logowania przeglądarkowego i linków

1. Wdróż bieżącą wersję Spring Boot razem z Angular SPA na tym samym originie co API. Zawiera ona stronę `/mobile-auth`
   i obsługę jednorazowego kodu sesji. Kod ważny przez dwie minuty przechowuje bieżąca instancja Spring Boot.
2. Przekaż serwerowi `ANDROID_APP_LINKS_RELEASE_SHA256` z odciskiem SHA-256 certyfikatu podpisującego APK. W przypadku
   Google Play użyj odcisku certyfikatu **App signing**, a dla osobnego pakietu debug ustaw
   `ANDROID_APP_LINKS_DEBUG_SHA256`. Zadanie `:app:signingReport` pokazuje odcisk lokalnego wariantu debug. Dla jednego
   wariantu można podać kilka odcisków oddzielonych przecinkiem.
3. Sprawdź `https://komornik.uno/.well-known/assetlinks.json`, a na urządzeniu otwieranie linków do grup, linków e-mail
   i powrót z logowania.
4. Kończąc testy logowania, sprawdź GitHub, Facebook oraz rejestrację i logowanie kluczem w przeglądarce
   Androida. Przy dodawaniu klucza przeglądarka potrzebuje aktywnej sesji tego samego konta co APK.

## Podpis pakietu release

Ustaw zmienne środowiskowe `KOMORNIK_ANDROID_KEYSTORE`,
`KOMORNIK_ANDROID_STORE_PASSWORD`, `KOMORNIK_ANDROID_KEY_ALIAS` i
`KOMORNIK_ANDROID_KEY_PASSWORD`, następnie uruchom `:app:bundleRelease`. Bez danych podpisu Gradle generuje AAB do
weryfikacji kompilacji, a APK debug można zainstalować bezpośrednio. Workflow Android w GitHub Actions buduje oba pliki
i zapisuje je jako artefakty.

Po udanym buildzie domyślnej gałęzi workflow podpisuje APK i publikuje je
w wydaniu `android-<numer uruchomienia>`. Używa sekretów
`ANDROID_RELEASE_KEYSTORE_BASE64` (plik PKCS#12 zakodowany w Base64) i
`ANDROID_RELEASE_KEYSTORE_PASSWORD`. Alias klucza to `komornikgpt`.
Kolejne wydania muszą używać tego samego klucza, żeby Android mógł
zainstalować aktualizację na istniejącej aplikacji.

Wersja release przy uruchomieniu sprawdza aktualizacje w GitHub Releases. Porównuje tag `android-N`
z zainstalowanym `versionCode` (w CI równym `N + 2`). „Odrzuć” zamyka powiadomienie do kolejnego
uruchomienia, a „Odrzuć tę wersję” zapamiętuje pominięcie konkretnego wydania. „Aktualizuj” pobiera
APK i otwiera instalator Androida. Przy pierwszej aktualizacji Android może poprosić o zgodę na
instalowanie aplikacji z tego źródła. Wariant debug pomija sprawdzanie wydań.

[Link z webaplikacji](https://github.com/JanisBe/KomornikGPT/releases/latest/download/komornikgpt.apk)
prowadzi do pliku `komornikgpt.apk` w wydaniu oznaczonym jako Latest.
Przy ręcznej publikacji wydania bez APK pozostaw dotychczasowe wydanie Latest.
