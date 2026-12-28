<p align="center"><img src="immagini/icona.png" width="120" alt="Icona di SnapKey Mapper 3D"></p>

# SnapKey Mapper 3D

Il tasto laterale del telefono apre quello che vuoi: pressione singola, doppia, tripla o lunga. Versione modificata, con interfaccia 3D animata, tema giorno e notte automatico e correzioni.

**[Scarica l'app](../../raw/main/SnapKey-Mapper-3D.apk)** (versione 1.1.0, 3,2 MB, Android 11 o successivo)

<p align="center"><img src="immagini/schermate.jpg" width="900" alt="Schermate: in ascolto, log negati, fermo, notte"></p>

## Installazione

1. Se hai l'app originale o una versione con un'altra firma, disinstallala: Android non accetta l'aggiornamento tra firme diverse.
2. Scarica [SnapKey-Mapper-3D.apk](../../raw/main/SnapKey-Mapper-3D.apk) e aprilo.
3. Una volta sola, con il telefono collegato al computer e il debug USB attivo:

   ```bash
   adb shell pm grant io.github.damienllado.snapkeymapper android.permission.READ_LOGS
   ```

4. Apri l'app, completa i passaggi e, quando Android chiede l'accesso ai log, scegli Consenti.

Dopo un riavvio del telefono apri di nuovo l'app e scegli Consenti: lo richiede Android 13 e successivi.

## Aggiornamenti

Il link qui sopra porta sempre all'ultima versione, elencata in [NOVITA.md](NOVITA.md). Le versioni nuove si installano sopra la precedente e tengono le scorciatoie. L'app non usa Internet, quindi non controlla da sola se ce n'è una nuova.

## Cosa cambia rispetto all'originale

- Se Android non dà i log, l'app lo dice e propone come rimediare, invece di sembrare in ascolto.
- "Trova il tuo tasto" salva solo righe che possono funzionare, e funziona anche con righe senza orari.
- Pressioni riconosciute correttamente anche su Android 11 e 12.
- Pulsante per avviare e fermare l'ascolto, interruttore per invertire singola e lunga.
- La torcia segue lo stato reale, i link rispettano "Sblocca prima di aprire".
- Azioni nuove: Non disturbare e mostra il volume.
- Interfaccia ridisegnata, tema giorno e notte, elenco delle app più veloce.

## Origine e licenze

Basata su [SnapKey Mapper](https://github.com/Damien-llado/snapkey-mapper) di Damien-llado, licenza MIT (vedi [LICENSE](LICENSE)). Questa versione non è fatta né approvata dall'autore originale: per i problemi di questa versione non scrivere a lui.

Il carattere Fredoka è sotto licenza SIL OFL ([testo](licenses/Fredoka-OFL.txt)). Personaggio e paesaggio sono generati dal codice in `tools/scena3d`.
