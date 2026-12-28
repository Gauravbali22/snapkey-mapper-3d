<p align="center"><img src="immagini/icona.png" width="120" alt="Icona dell'app"></p>

# SnapKey Mapper, versione modificata

Il tasto laterale del telefono apre quello che vuoi: pressione singola, doppia, tripla o lunga. Interfaccia in vetro smerigliato, tema giorno e notte automatico, bolle "Snap Island" e correzioni.

**[Scarica l'app](../../raw/main/SnapKey-Mapper-3D.apk)** (versione 1.4.0, 2,1 MB, Android 11 o successivo)

<p align="center"><img src="immagini/schermate.jpg" width="900" alt="Schermate: principale, Snap Island, scelta del tasto, notte"></p>

## Installazione

Tutto dal telefono, senza computer né cavo.

1. Se hai l'app originale, disinstallala: ha una firma diversa. Le versioni precedenti scaricate da qui si aggiornano e basta.
2. Scarica [SnapKey-Mapper-3D.apk](../../raw/main/SnapKey-Mapper-3D.apk) e aprilo.
3. Apri l'app e segui i passaggi: ti porta lei alla schermata giusta ogni volta.

Il passaggio più lungo si fa una volta sola: l'app si dà il permesso di leggere i log tramite il **Debug wireless** del telefono. Serve essere connessi a una rete Wi-Fi, attivare le Opzioni sviluppatore e scrivere in una notifica il codice di 6 cifre che mostra Android. Poi puoi disattivare il Debug wireless.

**OnePlus e OPPO:** il sistema blocca il permesso finché non attivi un interruttore nascosto, che compare solo con il telefono in inglese. L'app te lo chiede al momento giusto:

1. Metti il telefono in inglese (Lingua e regione).
2. Nelle Impostazioni cerca `Disable` e attiva **Disable system optimisation** (o **Disable permission monitoring**), poi **Turn on anyway**.
3. Torna nell'app e completa l'accoppiamento. Dopo puoi rimettere l'italiano.

Se dice ancora "rifiutato", riavvia il telefono lasciando l'interruttore attivo e ripeti l'accoppiamento.

Quando Android chiede l'accesso ai log, scegli Consenti. Dopo un riavvio del telefono apri di nuovo l'app e scegli ancora Consenti: lo richiede Android 13 e successivi.

<details><summary>Altro metodo: da un computer</summary>

```bash
adb shell pm grant io.github.damienllado.snapkeymapper android.permission.READ_LOGS
```

</details>

## Aggiornamenti

Il link qui sopra porta sempre all'ultima versione, elencata in [NOVITA.md](NOVITA.md). Le versioni nuove si installano sopra la precedente e tengono le scorciatoie.

L'app chiede il permesso Internet solo per parlare con il Debug wireless di questo stesso telefono. Non invia niente a nessuno e non controlla da sola gli aggiornamenti.

## Cosa cambia rispetto all'originale

- **Snap Island:** premendo il tasto escono da 3 a 8 bolle, ognuna con un'app o una scorciatoia a scelta.
- **Quale tasto usare:** Plus Key (Snap Key), volume su, volume giù o un altro tasto. La stessa schermata mostra dal vivo se il telefono segnala la pressione e quanto dura.
- **Pressione lunga** mentre tieni premuto, non al rilascio, con la durata scelta da te.
- Se Android non dà i log, l'app lo dice e propone come rimediare, invece di sembrare in ascolto.
- "Trova il tuo tasto" salva solo righe che possono funzionare, e funziona anche con righe senza orari.
- Pressioni riconosciute correttamente anche su Android 11 e 12.
- La torcia segue lo stato reale, i link rispettano "Sblocca prima di aprire".
- Azioni nuove: Non disturbare e mostra il volume.
- Interfaccia ridisegnata in vetro smerigliato, elenco delle app più veloce.

## Origine e licenze

Basata su [SnapKey Mapper](https://github.com/Damien-llado/snapkey-mapper) di Damien-llado, licenza MIT (vedi [LICENSE](LICENSE)). Questa versione non è fatta né approvata dall'autore originale: per i problemi di questa versione non scrivere a lui.

Per la configurazione dal telefono include [libadb-android](https://github.com/MuntashirAkon/libadb-android) (Apache-2.0), [Conscrypt](https://github.com/google/conscrypt) (Apache-2.0), [sun-security-android](https://github.com/MuntashirAkon/sun-security-android) (GPL-2.0 con eccezione Classpath) e parti di [Bouncy Castle](https://www.bouncycastle.org) (licenza MIT). Loghi delle app da Simple Icons (CC0), icone da Lucide (ISC).

Testo della licenza delle icone Lucide: [licenses/Lucide-ISC.txt](licenses/Lucide-ISC.txt). Sfondo, telefono e icona dell'app sono disegnati dal codice.
