<!-- Generado desde i18n/ayuda/it.md: editá la plantilla y corré i18n/generar_ayuda.py. -->
# Guida di Check GNC

Check GNC è un'app gratuita per Android pensata per le auto a metano. Con un adattatore OBD-II Bluetooth cancella da sola il guasto del metano (di solito P0171, miscela troppo povera) prima che si accenda la spia Check Engine. Se compare un altro guasto, non cancella nulla e avvisa con la voce e con una notifica.

**Importante:** l'app non sostituisce la taratura dell'impianto. Con un impianto ben tarato questo guasto dovrebbe essere raro. Se compare spesso (l'app avvisa se viene cancellato 4 volte o più in una settimana) o anche a benzina, fallo controllare. Quando cancella, annota nella cronologia la correzione della miscela che la centralina cercava di applicare, in marcia e al momento della cancellazione. Se l'impianto non segue quel segnale, a gas non corregge nulla: il valore indica che vede la miscela povera, non quanto gas manca. Gli impianti a iniezione sequenziale (5ª generazione) di norma lo seguono: in quel caso, una correzione lunga molto positiva solo a gas indica di solito che l'impianto va controllato o tarato.

## Cosa serve

- Un telefono con Android 8 o più recente.
- Un adattatore **ELM327 Bluetooth classico**, di quelli economici. Di solito si chiama OBDII, OBD2 o V-LINK. Gli adattatori **Bluetooth LE (BLE) o Wi-Fi non funzionano**.

## Installare

1. Scarica [check-gnc.apk](https://github.com/gabriel-tandil/check-gnc/releases/latest/download/check-gnc.apk).
2. Apri il file. Android avvisa che l'app è di origine sconosciuta, perché non viene dal Play Store: consenti l'installazione di app da quella fonte (il browser o il gestore di file).
3. Le nuove versioni si installano allo stesso modo, sopra la precedente, senza perdere le impostazioni.

## La prima volta

1. Collega l'adattatore alla presa OBD dell'auto, sotto il volante, e gira la chiave sul quadro.
2. Nelle impostazioni Bluetooth del telefono, associa l'adattatore (PIN abituale: 1234 o 0000).
3. Apri Check GNC e accetta i permessi richiesti. Se ne manca qualcuno, compare la scheda **Mancano dei permessi**.
4. In **Adattatore OBD**, scegli l'adattatore. Se non è nell'elenco, tocca **Aggiorna elenco**.
5. In **Avvia con l'auto (il suo Bluetooth)**, scegli il Bluetooth dell'auto (quello della radio o del vivavoce). Così l'app parte da sola ogni volta che il telefono si collega all'auto, e si ferma quando scendi.
6. Tocca **Controlla ora**. In alto, la scheda di stato mostra se il Bluetooth dell'auto e l'adattatore sono collegati.
7. Quando compare il codice causato dal metano, tocca **È del metano**. Da lì in poi si cancella da solo. Si può anche scrivere a mano in **Codici del metano (cancellati da soli)**.

## Tutti i giorni

Non serve aprire l'app. Mentre il telefono è collegato all'auto:

- Controlla ogni pochi minuti. Se ci sono solo codici del metano, li cancella e verifica che la spia Check Engine sia spenta.
- Se compare un altro guasto, **non cancella nulla**, perché la cancellazione elimina tutti i codici insieme e l'avviso andrebbe perso. Avvisa con la voce e con una notifica. Se sai già cos'è, sullo schermo c'è **Cancella tutto comunque…**.
- In **Avvisi durante il viaggio** ci sono il promemoria dei fari in strada e l'avviso di motore caldo. C'è anche il **Promemoria cintura**, spento all'inizio, per le auto che non avvisano della cintura.
- Alla fine di ogni viaggio di almeno 3 minuti, aggiunge a **Cronologia** un riepilogo: durata, temperatura massima e correzione della miscela. Serve almeno un avviso di viaggio attivo.
- Con **Annota** (in alto sullo schermo) lasci una nota con l'ora di qualcosa che l'app non può sapere da sola. Con un tocco: **Passato a benzina**, **Passato a gas**, **Manca potenza**. Puoi anche scrivere altro, per esempio quanta acqua hai aggiunto. Se stai guidando, fallo fare a un passeggero.

### Auto che cancellano solo a motore spento

Alcune auto non permettono di cancellare i codici a motore acceso. L'app se ne accorge da sola, lo avvisa e lo mostra in **Codici del metano (cancellati da soli)** ("Quest'auto cancella solo a motore spento"). In queste auto, quando l'app te lo chiede, all'arrivo spegni il motore e **lascia il quadro acceso per qualche secondo**, finché la voce non dice che puoi spegnerlo.

## Impostazioni

- **Background e avvisi**: "Avvia da sola all'accensione del telefono" e "Controlla sempre, anche fuori dall'auto".
- **Codici del metano (cancellati da soli)**: i codici che si cancellano da soli e "Cancella i codici in sospeso solo a inizio viaggio" (attivo: cancella al massimo una volta per viaggio).
- **Impostazioni**: lingua e unità.
- **Attiva** (in alto, in Stato): spegnila se non vuoi che l'app si avvii né controlli. **Cancellare da sola i guasti del metano** (in Codici del metano (cancellati da soli)): se spento, legge soltanto e non cancella nulla; utile prima della revisione o per andare in officina.
- Alcuni telefoni (Xiaomi, Samsung, Huawei e altri) chiudono le app che lavorano in background. Se l'app smette di partire da sola, toglila dall'ottimizzazione della batteria nelle impostazioni del telefono.

## Problemi frequenti

- **"Adattatore non trovato (auto spenta o lontana?)"**: controlla che l'adattatore sia collegato, con il quadro acceso, e associato al telefono.
- **"L'adattatore non risponde: si collega via Bluetooth ma non risponde"**: scollega l'adattatore e ricollegalo; alcuni si bloccano.
- **"L'auto non risponde (quadro spento?)"**: l'adattatore funziona, ma la centralina dell'auto non risponde. Accendi il quadro.
- **"caduto, continua via OBD"**: il Bluetooth dell'auto si è scollegato con il motore acceso (ti sei allontanato con il telefono, o l'autoradio si è collegata a un altro telefono). Molte autoradio non si ricollegano da sole fino alla prossima accensione; nel frattempo l'app continua il viaggio direttamente tramite l'adattatore, e smette quando spegni l'auto.
- Se l'adattatore è BLE o Wi-Fi, non funzionerà: serve uno Bluetooth classico.

## Se qualcosa non va

In **Cronologia**, tocca **Condividi** e invia il file. Contiene i dati dell'adattatore e dell'auto (senza il numero di serie dell'auto) e cosa è successo in ogni controllo, per poter trovare il problema. Invialo a chi ti ha passato l'app o apri una segnalazione su [GitHub](https://github.com/gabriel-tandil/check-gnc/issues).

---

[العربية](ar.md) · [বাংলা](bn.md) · [English](en.md) · [Español](es.md) · [فارسی](fa.md) · [हिन्दी](hi.md) · [Հայերեն](hy.md) · [Português](pt.md) · [Русский](ru.md) · [ไทย](th.md) · [Українська](uk.md) · [اردو](ur.md) · [Oʻzbekcha](uz.md) · [中文](zh.md)
