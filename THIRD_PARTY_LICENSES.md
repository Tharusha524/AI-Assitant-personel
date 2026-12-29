# LifePilot — Third-Party Licences

Audited 2026-12-26 against `gradle/libs.versions.toml`. No GPL, AGPL or commercial-only code is used.

## Shipped in the app

| Library | Version | Licence |
|---|---|---|
| Kotlin standard library | 2.2.21 | Apache 2.0 |
| kotlinx.coroutines | 1.10.2 | Apache 2.0 |
| kotlinx.serialization | 1.9.0 | Apache 2.0 |
| AndroidX Core, Core Splashscreen | 1.17.0, 1.0.1 | Apache 2.0 |
| AndroidX Activity Compose | 1.11.0 | Apache 2.0 |
| AndroidX Lifecycle | 2.9.4 | Apache 2.0 |
| AndroidX Navigation Compose | 2.9.5 | Apache 2.0 |
| Jetpack Compose (BOM) incl. Material 3, adaptive navigation suite, Material icons | 2025.09.01 | Apache 2.0 |
| AndroidX Room | 2.7.2 | Apache 2.0 |
| AndroidX DataStore | 1.1.7 | Apache 2.0 |
| Dagger / Hilt | 2.57.2 | Apache 2.0 |
| AndroidX Hilt Navigation Compose | 1.2.0 | Apache 2.0 |
| javax.inject | 1 | Apache 2.0 |
| AndroidX Biometric | 1.1.0 | Apache 2.0 |
| Jetpack Glance (app widgets) | 1.1.1 | Apache 2.0 |
| llama.cpp and ggml (native AI engine, built from source) | tag b13721 | MIT |
| whisper.cpp (speech recognition, built from source) | commit c331e9c | MIT |
| PdfBox-Android (PDF text, `com.tom-roush:pdfbox-android`) | 2.0.27.0 | Apache 2.0 |

llama.cpp and whisper.cpp are git submodules in `third_party/`. Their MIT licence notices (`third_party/llama.cpp/LICENSE`, `third_party/whisper.cpp/LICENSE`) must be shown in the app's open-source notices.

## Text shown from the internet

When the user turns on online answers, short parts of Wikipedia articles are shown. The text is by Wikipedia's authors under CC BY-SA 4.0 (https://creativecommons.org/licenses/by-sa/4.0/). Each answer names the article and links to it, where the authors are listed. No Wikipedia text is shipped in the app.

## Build and test only (not shipped)

| Tool | Licence |
|---|---|
| Gradle and Gradle wrapper | Apache 2.0 |
| Android Gradle Plugin | Apache 2.0 |
| KSP | Apache 2.0 |
| JUnit 4 | EPL 1.0 (test only) |
| AndroidX Test | Apache 2.0 |

The app shows these notices in More, About, Open-source notices (`feature/settings/src/main/res/raw/feature_settings_notices.txt`). Update that file when a library is added.
