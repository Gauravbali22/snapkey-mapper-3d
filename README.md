<p align="center"><img src="immagini/icona.png" width="120" alt="Icona dell'app"></p>

# SnapKey Mapper, versione modificata

Il tasto laterale del telefono apre quello che vuoi: pressione singola, doppia, tripla o lunga. Oppure fa uscire dalla fotocamera un'isola con le tue app e scorciatoie. Interfaccia in vetro smerigliato, tema giorno e notte automatico, aggiornamenti dall'app.

**[Scarica l'app](../../raw/main/SnapKey-Mapper-3D.apk)** (versione 2.0.0, 2,1 MB, Android 11 o successivo)

<p align="center"><img src="immagini/schermate.jpg" width="900" alt="Schermate: principale, isola, tema notte, impostazioni"></p>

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

Dalla 2.0 l'app cerca da sola le versioni nuove, una volta al giorno, e con il Wi-Fi le scarica in anticipo. Per installarle basta un tocco su **Aggiornamenti**. La prima volta Android chiede di consentire all'app di installare aggiornamenti. Dopo ogni aggiornamento l'app si riapre e Android chiede di nuovo l'accesso ai log: scegli Consenti.

Puoi spegnere la ricerca in Impostazioni, **Aggiornamento automatico**, e scaricare a mano dal link qui sopra: porta sempre all'ultima versione. Le novità sono in [NOVITA.md](NOVITA.md). Le versioni nuove si installano sopra la precedente e tengono le scorciatoie.

**Internet serve per due cose:** parlare con il Debug wireless di questo stesso telefono durante la configurazione, e leggere da questa pagina GitHub se c'è una versione nuova. L'app non manda dati tuoi, ma come per ogni sito GitHub vede l'indirizzo IP di chi scarica. Prima di installare controlla impronta e firma del file.

## L'isola

Sceglila per una pressione, per esempio la lunga: dalla fotocamera esce un'isola nera con al massimo 8 app o scorciatoie. Le scegli, le togli e le riordini nella pagina **Isola**. Funziona anche a telefono bloccato: torcia, suoni e musica partono subito, le app chiedono prima di sbloccare.

Da Android 16 puoi scegliere al suo posto la **capsula del telefono** (Live Alerts su OxygenOS e ColorOS 16). La disegna il sistema, quindi con i suoi limiti: al massimo 3 pulsanti, va prima consentita nelle impostazioni delle notifiche e si apre toccandola. Se il telefono non la mostra, si apre l'isola dell'app.

## Cosa cambia rispetto all'originale

- **Isola** con app e scorciatoie che esce dalla fotocamera, e da Android 16 la capsula del telefono.
- **Aggiornamenti dall'app** e copia delle impostazioni in un file.
- **Quale tasto usare:** Plus Key (Snap Key), volume su, volume giù o un altro tasto. La stessa pagina mostra dal vivo se il telefono segnala la pressione e quanto dura.
- **Pressione lunga** mentre tieni premuto, non al rilascio, con la durata scelta da te.
- Se Android non dà i log, l'app lo dice e propone come rimediare, invece di sembrare in ascolto.
- "Il tuo tasto non compare?" salva solo righe che possono funzionare, anche senza orari.
- Pressioni riconosciute correttamente anche su Android 11 e 12.
- La torcia segue lo stato reale, i link rispettano "Sblocca prima di aprire".
- Meno batteria: l'app chiede al telefono solo le righe di sistema.
- Interfaccia ridisegnata, elenco delle app più veloce.

## Origine e licenze

Basata su [SnapKey Mapper](https://github.com/Damien-llado/snapkey-mapper) di Damien-llado, licenza MIT (vedi [LICENSE](LICENSE)). Questa versione non è fatta né approvata dall'autore originale: per i problemi di questa versione non scrivere a lui.

Per la configurazione dal telefono include [libadb-android](https://github.com/MuntashirAkon/libadb-android) (Apache-2.0), [Conscrypt](https://github.com/google/conscrypt) (Apache-2.0), [sun-security-android](https://github.com/MuntashirAkon/sun-security-android) (GPL-2.0 con eccezione Classpath) e parti di [Bouncy Castle](https://www.bouncycastle.org) (licenza MIT). Loghi delle app da Simple Icons (CC0), icone da Lucide (ISC).

Testo della licenza delle icone Lucide: [licenses/Lucide-ISC.txt](licenses/Lucide-ISC.txt). Sfondo, telefono e icona dell'app sono disegnati dal codice.
