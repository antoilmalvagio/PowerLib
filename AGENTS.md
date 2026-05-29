# Novaverse Workspace Instructions

Queste regole valgono per i progetti Novaverse dentro questo workspace.

Quando l'utente chiede di salvare una regola o istruzione operativa, trattarla come regola globale del workspace salvo indicazione esplicita contraria.

## Contesto Locale Scratch

- Prima di progettare, modificare o pushare codice Novaverse, controllare sempre il progetto nello scratch locale (`C:\Users\anton\.gemini\antigravity\scratch`) e il branch attivo, per capire il lavoro gia presente e la base corretta.
- Trattare lo scratch locale come fonte primaria del contesto di lavoro: leggere branch, modifiche non committate, file e configurazioni locali prima di clonare o basarsi solo sul remoto.
- Usare cloni temporanei in `C:\tmp` solo quando servono per isolare commit/MR o proteggere modifiche locali non correlate; in quel caso partire dalla stessa base/branch individuata nello scratch locale.
- Non assumere che `main` remoto rappresenti lo stato corretto se nello scratch locale esiste un branch di lavoro piu aggiornato o gia standardizzato.

## Qualita Del Codice

- Pulizia e ottimizzazione base devono esserci sempre, non come fase opzionale.
- Prima di chiudere un lavoro, controllare duplicazioni inutili, metodi morti, nomi troppo specifici, lifecycle fragile, config confusi, warning poco chiari e task/listener non chiusi.
- Preferire codice semplice, leggibile e coerente con lo stile del progetto gia presente.
- Non fare refactor larghi senza motivo: le modifiche devono restare proporzionate al problema.
- Non introdurre astrazioni nuove se non riducono davvero duplicazione, rischio o complessita.
- Quando un metodo e stato confermato funzionante per un caso, riusare lo stesso metodo per casi equivalenti invece di cercare strade nuove. Cambiare approccio solo se il contesto e davvero diverso, se emergono limiti concreti, oppure dopo aver spiegato il motivo.
- Separare modifiche meccaniche di formatting da modifiche funzionali quando possibile; non mescolare cleanup/reformat estesi con logica nuova nella stessa MR.
- Quando si toccano API pubbliche o contratti condivisi, aggiornare documentazione/Javadoc o note di compatibilita dove ha senso.

## Ottimizzazioni Pesanti

Quando una possibile ottimizzazione richiede cambi strutturali importanti, prima va segnalata e valutata.

Esempi:

- cambio architettura o separazione in moduli/framework/librerie;
- caching complesso;
- migrazione da YAML a database;
- async o scheduler piu sofisticati;
- refactor cross-plugin;
- cambio di API condivise;
- modifica di plugin di produzione gia testati.

In questi casi bisogna spiegare:

- beneficio atteso;
- costo di implementazione;
- rischio di regressioni;
- impatto sui plugin esistenti;
- alternativa piu piccola, se esiste.

## Plugin Minecraft Novaverse

- Seguire la versione target del progetto, in particolare Paper 1.21.11 quando indicato.
- Tenere la main class leggera e spostare logica in service, manager, listener, command o moduli.
- Chiudere correttamente task, cache, listener, sessioni GUI e risorse su reload/disable.
- Quando si crea una funzione con stato, effetti sui player, task, GUI, cooldown o interazioni in corso, considerare sempre quit/rejoin del player e crash/restart del server: ripristinare o pulire lo stato al join/quit/disable e salvare dati persistenti quando serve. In particolare nei flussi asincroni (es. query a database), prima di tornare sul thread principale per applicare modifiche a un giocatore, verificare sempre che il Player sia ancora online (`Bukkit.getPlayer(...)` o `player.isOnline()`) per evitare `NullPointerException`.
- Non chiamare API Bukkit/Paper da thread async non sicuri.
- Mantenere config e messaggi chiari, con default realistici e log utili quando manca qualcosa. Incoraggiare l'uso di log strutturati o prefissati (es. `[Modulo] Messaggio`) per errori non bloccanti (es. singoli moduli config errati), evitando di intasare la console con interi stack trace tranne quando è attivo un log di debug.
- Preferire PowerLib, RPGUI e librerie interne Novaverse quando sono gia lo standard adatto.
- Buildare sempre con il wrapper del progetto quando si tocca codice.

## Gestione Permessi (plugin.yml)

- **Niente file esterni**: I permessi devono risiedere esclusivamente nel `plugin.yml` o `paper-plugin.yml` sotto la direttiva `permissions:`.
- **Nomenclatura**: Usare il formato `<nomeplugin>.<ruolo_o_categoria>.<azione>` (es. `companies.admin.reload`, `vehiclex.player.spawn`).
- **Descrizione**: Ogni permesso deve avere il campo `description:` chiaro, affinché lo staff possa capirlo direttamente da LuckPerms Web Editor.
- **Default**: Ogni permesso deve avere il campo `default:` impostato (`op`, `true` o `false`).
- **Ereditarietà (Children)**: Raggruppare i permessi tramite `children:`. Ad esempio, il nodo `<nomeplugin>.*` o `<nomeplugin>.admin` deve includere i permessi specifici come figli (`true`).

## Infrastruttura Novaverse

- Prima di introdurre codice nuovo, controllare se esiste gia una soluzione interna in PowerLib, RPGUI, RolePlayCore, WLib, IF, AnvilGUI o altre librerie/progetti locali.
- PowerLib e la libreria standard da preferire per utility Bukkit comuni, hook, item builder, config helper, reflection gia gestita, integrazioni Nexo/ItemsAdder e funzioni condivise.
- RPGUI e la base da preferire per GUI nuove o refactor GUI: SimpleGui, PaginatedGui, FullGui, PlayerSelectionGui, wizard, sessioni e minigiochi GUI.
- Quando un plugin ha una GUI `gestisci` o equivalente, ogni nuova funzionalita gestibile dall'utente, o gia presente ma non raggiungibile da quella GUI, deve essere aggiunta anche alla GUI di gestione per semplificare l'uso operativo.
- IF e AnvilGUI vanno trattate come basi versionate: non copiarne codice nei plugin se si puo estendere o wrappare tramite RPGUI. I progetti `IF-Novaverse` e `AnvilGUI-Novaverse` sono workspace/fork di lavoro, non il nome della dipendenza da preferire nei plugin.
- Le dipendenze interne devono essere usate con versioni coerenti e, quando il plugin e standalone, shaded/relocated seguendo il pattern gia presente nel progetto.
- Non duplicare helper gia presenti nelle librerie Novaverse a meno che la dipendenza sia volutamente evitata e il motivo venga spiegato.
- Ogni nuova dipendenza deve avere una motivazione chiara: scopo, impatto, alternative gia presenti e costo di manutenzione. Non aggiungere librerie per utility banali gia coperte da JDK, Kotlin stdlib o dipendenze esistenti.
- Le API condivise devono rimanere stabili: se una modifica rompe plugin come companies, creditcards, police, rpcameras, rpphone, rpdocuments, rpdiseases o roleplaycore, prima va proposta una migrazione.
- Le integrazioni con plugin esterni devono essere dietro guardie chiare: softdepend quando opzionali, depend quando obbligatorie, check di disponibilita prima di chiamare API esterne.
- Per Nexo, ItemsAdder, Vault, LuckPerms, PlaceholderAPI, ProtocolLib e simili, preferire wrapper/hook interni quando esistono invece di chiamare direttamente API sparse in ogni plugin.

## Struttura Config E Moduli

- I plugin modulari devono evitare classi hardcoded per categorie specifiche quando il comportamento e uguale. Preferire moduli configurabili da YAML o da una registry interna.
- I nomi config devono essere generici quando rappresentano una macchina a stati riusabile: preferire `start`, `stage1`, `stage2`, `final` a nomi troppo legati a un caso singolo.
- Conservare compatibilita con vecchi config quando ragionevole, ma segnalare chiaramente quando serve una migrazione manuale.
- Salvare stati persistenti con dati sufficienti a riprendere dopo restart, per esempio `state`, `complete-at`, identificativo modulo/interazione e coordinate quando serve.
- Evitare un unico config enorme se il plugin e pensato per molti moduli: usare sezioni `modules:` o file separati per categoria quando migliora chiarezza.

## Build E Verifica

- Usare il wrapper locale del progetto: `mvnw.cmd` o `gradlew.bat`.
- Dopo modifiche Java, eseguire almeno `clean package` o il task equivalente del modulo toccato.
- Quando si toccano librerie condivise come PowerLib o RPGUI, considerare anche un plugin test o un plugin consumatore per verificare shading/API.
- Nel riepilogo finale indicare sempre quale jar e stato prodotto e quali verifiche sono state eseguite.

## Git E Merge Request

- Quando le modifiche al codice sono corpose o toccano piu file/moduli, dopo build e verifica fare commit e push sul repository Novaverse remoto del progetto, salvo diversa indicazione esplicita.
- Quando invece le modifiche sono piccole, non lasciarle accumulare indefinitamente: dopo circa 3-4 interventi piccoli sullo stesso progetto, fare comunque commit e push.
- Ogni volta che si deve pushare codice, creare un branch nuovo dedicato alla modifica partendo dalla base corretta del lavoro, fare commit con messaggio descrittivo, pushare quel branch remoto e aprire una merge request su `git.novaverse.it` per permettere la review.
- Preferire messaggi commit con prefissi convenzionali (`feat:`, `fix:`, `chore:`, `docs:`, `refactor:`) quando coerenti con il repo; evitare messaggi vaghi tipo "update".
- Non pushare direttamente su `main`, `master` o branch di lavoro gia esistenti salvo richiesta esplicita.
- Usare nomi branch coerenti con lo scopo del lavoro.
- Non pushare da branch sporche o con commit non pertinenti alla modifica.
- Non includere in commit/MR `target/`, `.class`, jar, `dependency-reduced-pom.xml`, `.vscode`, `.mvn/wrapper` o altri artefatti generati/IDE, salvo richiesta esplicita e motivata.
- Non committare credenziali reali o segreti nei config; usare placeholder nei default e segnalare se serve rotazione delle credenziali.
- Aprire MR con titolo e descrizione utili, includendo scopo, cambi principali, moduli impattati, note di compatibilita/migrazione, rischiRischi noti e verifiche eseguite.
- Dopo ogni push su GitLab Novaverse, controllare sempre lo stato delle pipeline, dei job e della MR/review quando disponibile tramite GitLab API o strumenti locali autorizzati. Se una pipeline fallisce, leggere il log del job fallito, identificare la causa reale, correggere, ripushare e ricontrollare finche la pipeline rilevante non risulta verde o il blocco non viene spiegato chiaramente.
- Usare il token disponibile tramite credential helper solo per operazioni Git/GitLab necessarie; non stamparlo, non salvarlo nei file del progetto e non includerlo mai nei log o nei riepiloghi.
- Nel riepilogo finale indicare branch, hash commit, link MR e stato della build/verifica.

## Regola Pratica

Il default e:

1. Far funzionare la feature.
2. Renderla pulita e mantenibile.
3. Ottimizzare senza complicare.
4. Se l'ottimizzazione diventa pesante, proporre costi/benefici prima di procedere.
