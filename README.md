# Veyra

**Symulator bankowości mobilnej na Androida**

Veyra pozwala zarządzać wirtualnymi środkami w złotych, euro i dolarach amerykańskich. Możesz otwierać rachunki, przenosić środki między własnymi kontami i sprawdzać, jak wymiana walut zmienia saldo.

Projekt jest rozwijany w Android Studio.

## Funkcje

- **Pulpit i rachunki** — podgląd salda, tworzenie i nazywanie rachunków w PLN, EUR i USD oraz przenoszenie środków między nimi.
- **Wygląd portfela** — przewijane rachunki z historią operacji i trzy motywy aplikacji dostępne w ustawieniach: Laguna, Irys i Bursztyn.
- **Wymiana walut** — podgląd wyceny przed potwierdzeniem wymiany między wybranymi rachunkami.
- **Kursy i portfel** — kursy referencyjne NBP, wykres historyczny wybranej pary walut i zestawienie udziałów walut w portfelu.
- **Historia operacji** — wspólna lista przeniesień i wymian z wyszukiwaniem oraz filtrami według daty, typu operacji, waluty i rachunku.
- **Logowanie** — rejestracja i logowanie za pomocą adresu e-mail i hasła oraz PIN wybierany przy rejestracji i przypisany do urządzenia.

## Konto demonstracyjne

Konto z przykładowymi rachunkami jest dostępne w środowisku deweloperskim VeyraBackend.

- **E-mail** `test@demo.example.com`
- **Hasło** `test`
- **PIN demonstracyjny** `1234` (po pierwszym logowaniu hasłem na tym telefonie)

## Specyfikacja

| Obszar               | Szczegóły                                |
| -------------------- | ---------------------------------------- |
| Platforma            | Android 8.0 lub nowszy                   |
| Interfejs            | Kotlin, Jetpack Compose, Material 3      |
| Komunikacja          | REST API V2, Retrofit i OkHttp           |
| Historia operacji    | Stronicowanie przez Paging 3             |
| Przechowywanie sesji | Szyfrowanie z kluczem w Android Keystore |
| Źródło kursów        | Tabela A Narodowego Banku Polskiego      |

Aplikacja korzysta z osobnego projektu `VeyraBackend`. Katalog `backend/` zawiera prototyp serwera z pierwszego etapu projektu.
