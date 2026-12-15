# ViP Lab 0.3.0 · Android

[Scarica APK](../downloads/ViP-Lab-0.3.0.apk) · [SHA-256](../downloads/SHA256SUMS) · [Compilazione](../android-lab/README.md) · [English](en/ANDROID.md)

Client indipendente sperimentale, con interfaccia italiana. Per il primo accesso richiede un account Comelit autorizzato e un impianto già censito nel cloud. La registrazione di un telefono può modificare l'associazione esistente. Non usare l'attivazione sperimentale se non puoi recuperare l'accesso tramite l'app ufficiale.

## Primo avvio

1. Verifica l'impronta SHA-256, installa su un dispositivo personale Android 8 o successivo, ARM64 o x86-64. Tocca **Esegui test di rete** per controllare HTTPS e STUN UDP. Le prove di rete non azionano uscite.
2. Usa **Accedi con Comelit**. Seleziona **Ricorda su questo telefono** solo su un dispositivo protetto. L'app cerca un singolo monitor MSVF. Il solo login esegue letture.
3. Scegli il tuo utente ViP. Se chiudi l'elenco, **Collega con Comelit** lo riapre. Nomi vuoti o identici non sono selezionabili. Se vedi **già attivato**, procedi solo se puoi riassociare quell'utente. Un altro telefono potrebbe perdere l'accesso. Il comportamento di sostituzione del firmware non è stato verificato.
4. Conferma la registrazione e rimani nell'app. Dopo la verifica di monitor e rubrica, il risultato consente **Leggi via relay**. Se compare un errore dopo l'invio, controlla prima l'app ufficiale. Nessuna ripetizione automatica. Il flusso di importazione VPL1 rimane facoltativo per chi possiede già un profilo compatibile.
5. Il comando reale è separato. Richiede una lettura relay negli ultimi due minuti, la verifica del nome della porta e una conferma monouso entro 45 secondi. Controlla l'area prima di autorizzarlo. Se l'esito è incerto evita ulteriori invii. Salva il registro prima di uscire.

Il login può essere ricordato con email, password e associazione cifrate in memoria privata dell'app tramite AES-GCM e una chiave Android Keystore. Alla riapertura a freddo il login viene rinnovato. Il token OAuth e il codice di attivazione non vengono salvati nell'associazione. La sessione dura al massimo 24 ore. **Dimentica account** cancella l'archivio locale e la chiave. Le autorizzazioni lato monitor e i profili esportati restano indipendenti. **Scollega profilo** scarica la sessione ViP in memoria. L'APK pubblico non contiene destinazioni di hosting personali, account, chiavi di impianto, codice proprietario estratto o servizi di apertura via web. L'identificativo OAuth del client identifica l'applicazione, non un utente. Il canale ViP osservato non fornisce cifratura applicativa end-to-end. Usare reti fidate. Evitare acquisizioni di traffico e dispositivi condivisi.

## Evidenze e lacune

| Fase | Verifica | Conclusione |
|---|---|---|
| 6741W, MSVF 2.1.0, SimpleBus2 | Monitor reale | Un solo impianto. Nessuna estensione automatica ad altri modelli |
| Inventario cloud | Login reale dal PC con il modulo usato da Android | Directory può essere vuota anche con un impianto in JFS. Letti elenco utenti e documento di connessione. Utente distinto da monitor |
| Rubrica cloud | Letture HTTPS | La presenza di una serratura in DeviceCom indica inventario. Una prova di comando ha restituito HTTP 400. Nessuna apertura dimostrata usando solo HTTPS |
| Hosting condiviso | Diagnostico HTTPS raggiungibile, invio UDP negato sul servizio provato | Il risultato riguarda quel servizio. La variante pubblica usa il relay Comelit direttamente dal telefono |
| ViP Lab 0.1.0 | Android 11 x86-64, profilo ViP valido | Lettura LAN e relay riuscite |
| ViP Lab 0.2.0 | LAN bloccata per l'app, Wi-Fi virtuale spento, profilo già associato | Lettura remota riuscita. Il controllo negativo LAN è stato bloccato. Dopo una segnalazione rifiutata prima del comando, una nuova lettura e un singolo comando hanno prodotto un evento della porta |
| ViP Lab 0.3.0 | Build installata e avviata su emulatore Android 11. Test Android con dati fittizi | Cifratura, integrità, cancellazione, ripristino con login simulato e conferme separate verificati |
| Prima attivazione senza file | Codice dell'app di riferimento studiato, test simulati | La modalità di segnalazione, l'emissione di un nuovo token ViP, l'eventuale invalidazione precedente e il successivo utilizzo vanno provati su un utente dedicato |

[Sequenza anonimizzata](evidence/relay.json). Il riconoscimento dell'evento confronta porta e finestra di ricezione dopo il comando. Un esito positivo di segnalazione cloud stabilisce un canale. L'evento non ha un identificativo che dimostri la causa, né misura lo scatto o la richiusura. La dicitura Mobile dell'emulatore non dimostra l'uso di una SIM. Il PC usciva da Internet sulla stessa connessione domestica.

## Percorso tecnico e prove successive

- OAuth con PKCE, verifica del redirect e dello stato. JFS/lst per connessione e attivazioni autorizzate. JFS/get per la connessione e, dopo scelta esplicita, il documento utente. Verifica di proprietario, modello, nome e identificativo. Ricontrollo della scelta prima della registrazione.
- Segnalazione P2P, ICE su relay pubblico UDP e PseudoTCP. La conferma per la registrazione scade dopo un minuto e viene revocata se l'app passa in pausa. L'accesso ViP e la lettura UCFG devono riuscire prima del salvataggio. La variante pubblica accetta una sola porta non protetta con nome leggibile e controlla indirizzo, uscita e monitor. Attuatori e serrature protette sono esclusi.
- La [guida ufficiale](https://comelitgroup.com/comelit-app-smart-registration/) per il 6741W descrive la registrazione Wi-Fi. La sezione 4b sull'attivazione via cloud riguarda il 1456B. La disponibilità dei documenti JFS sul 6741W non dimostra il supporto ufficiale di questo percorso.
- Mancano prove su un nuovo utente autorizzato e recuperabile, telefono ARM64 con rete mobile indipendente, revoca e cambio account, esito fisico osservato, più monitor e altre versioni firmware. Nessun supporto dimostrato per 6701W, 6742W, 6842W o 1456B con questa app.
