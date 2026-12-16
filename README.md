# MyTV

App personale per **Android TV / Fire TV** che riproduce canali IPTV gratuiti da una playlist M3U, con un comportamento da TV tradizionale: all'avvio parte direttamente l'ultimo canale visto (o il canale 1).

> L'app è solo un player: non include canali. Usa playlist e stream legittimamente gratuiti.

## Funzionalità

- **Avvio diretto** sull'ultimo canale visto, senza Home.
- **Lista canali** laterale con numero, logo e programma in onda.
- **Guida programmi (EPG)** XMLTV da `iptv-epg.org`: titolo, orario, barra di avanzamento, descrizione e programma successivo.
- **Riproduzione** HLS e DASH (Media3/ExoPlayer), con user-agent per canale (es. Rai).
- **Affidabilità:** riconnessione automatica con backoff, controllo blocchi (20 s), ripartenza al ritorno della rete.
- **Playlist** aggiornata ogni 30 minuti, con avviso dei canali nuovi o rimossi.
- **Schermo sempre acceso** durante la riproduzione (niente screensaver); il canale si ferma quando l'app va in background.
- Radio escluse (gruppo "Radio" della playlist).

## Telecomando

| Tasto | Azione |
|---|---|
| Su / Giù (o CH+ / CH-) | Sfoglia i canali nell'overlay (non cambia canale) |
| OK | Con anteprima: guarda il canale mostrato. Altrimenti: apre la lista canali |
| Sinistra / Menu | Apre la lista canali |
| Indietro | Chiude lista o overlay; a schermo pulito esce dall'app |

I suggerimenti dei tasti compaiono in fondo all'overlay. Le Impostazioni (URL playlist) si aprono dal pulsante nella lista canali.

## Playlist predefinita

`https://raw.githubusercontent.com/maginetweb-arch/TVITALIA/refs/heads/main/iptvit.m3u`

Modificabile da **Impostazioni**. Molti stream sono pensati per essere visti solo in Italia.

## Requisiti di build

- JDK 17 (`C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot`)
- Android SDK in `C:\Android\sdk` (compileSdk 34, minSdk 28)
- Nessun Android Studio: si usa il Gradle wrapper (8.5) da riga di comando.

I percorsi sono impostati negli script; `local.properties` contiene `sdk.dir`.

## Build

Da PowerShell, nella cartella del progetto:

```powershell
.\build-apk.ps1            # debug  -> apk\MyTV.apk (circa 39 MB)
.\build-apk.ps1 -Test      # test unitari + debug
.\build-apk-release.ps1    # release ottimizzata (R8 + shrink) -> apk\MyTV-release.apk (circa 4 MB)
```

Gli script avviano il wrapper con `java.exe` direttamente, perché `gradlew.bat` si rompe con spazi in `JAVA_HOME`.
La release è firmata con la chiave di debug e ha lo stesso package (`com.mytv`): si installa sopra il debug senza disinstallare.

## Installazione sulla TV

Abilita il debug ADB sulla Fire TV, poi:

```powershell
adb connect <IP-della-TV>:5555
adb install -r apk\MyTV.apk
```

Il launcher della Fire TV mette in cache le icone: se logo o banner non si aggiornano, disinstalla e reinstalla (o riavvia la TV).

## Struttura

```
app/src/main/java/com/mytv/
  MainActivity.kt          # avvio, scelta del canale iniziale
  data/
    M3uParser.kt           # parsing #EXTINF, tvg-id, user-agent
    PlaylistRepository.kt  # download, cache, filtro radio
    PlaylistDiff.kt        # confronto playlist (nuovi/rimossi)
    Epg.kt, EpgRepository.kt  # guida XMLTV, abbinamento canali, cache
    Prefs.kt               # SharedPreferences (URL, ultimo canale)
  ui/
    MainViewModel.kt       # stato, refresh periodico
    PlayerScreen.kt        # player, overlay, lista canali, riconnessione
    SettingsScreen.kt, Theme.kt
app/src/test/              # test del parser M3U, EPG e diff playlist
```

## Stack

Kotlin 1.9, Jetpack Compose (BOM 2024.02), Media3 1.2.1 (ExoPlayer HLS/DASH), OkHttp 4.12, Coil 2.5, Coroutines.

## Note

- La guida programmi copre circa 50 canali su 86 della playlist predefinita; gli altri mostrano solo il nome.
- I link Rai contengono un token a scadenza: a ogni riconnessione il link viene richiesto di nuovo.
