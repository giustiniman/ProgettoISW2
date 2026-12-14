# Milestone 4 - Characterizing automated refactoring

## Obiettivo

La Milestone 4 verifica se un refactoring automatico può ridurre gli smell senza
cambiare il comportamento delle classi. Per ogni versione `C_X` vengono controllati:

1. compilazione;
2. test disponibili per quella versione;
3. smell PMD residui, vecchi o nuovi;
4. variazione delle metriche statiche correlate alla bugginess.

## Selezione delle classi

La Milestone 4 usa l'ultima release ufficiale configurata, `4.2.0`, indipendentemente
dal primo terzo di release usato per il dataset delle Milestone 1-3. L'analisi usa
una whitelist del solo modulo `openjpa-kernel`: tutti gli altri moduli, inclusi gli
esempi, sono esclusi.

La selezione aggiornata mantiene i vincoli strutturali `LOC >= 60`, `5 <= WMC <= 70`
e `NSmells >= 1`. Inoltre richiede una classe top-level pubblica e concreta con
Javadoc, almeno 2 metodi pubblici documentati, almeno il 50% dei metodi pubblici
documentati, almeno 2 metodi con parametri, almeno 6 parametri pubblici complessivi,
almeno un metodo con 3 parametri e almeno 2 metodi sostanziali con corpo di almeno
10 righe. Questi ultimi criteri servono a ottenere classi con un contratto pubblico
abbastanza ricco per la Category Partition e il testing black-box.

Le classi idonee vengono ordinate per `NSmells` decrescente e, a parità, per
percorso alfabetico. Il tie-break alfabetico evita di usare un'altra metrica per
decidere implicitamente l'ordine. Per il nome **Matteo**, `M = 13` e `13 mod 5 = 3`:
si selezionano quindi la quarta classe dall'inizio e la quarta dalla fine.

La graduatoria e le due classi selezionate dovranno essere rigenerate dopo
l'applicazione dei nuovi filtri; i risultati precedenti non sono più considerati
validi per la selezione finale.

## Versioni e test

La matrice segue l'esempio delle slide:

| Versione | Refactoring | BB | CF | MT |
| --- | --- | --- | --- | --- |
| `C_0` | originale | n.a. | n.a. | n.a. |
| `C_1` | automatico | no | no | no |
| `C_2` | automatico | sì | no | no |
| `C_3` | automatico | sì | sì | no |
| `C_4` | automatico | sì | sì | sì |

- **BB** controlla il comportamento osservabile attraverso l'API pubblica.
- **CF** aggiunge rami e casi limite, per esempio wrapper annidati, translator
  presente/assente, `null` e input non valido.
- **MT** aggiunge asserzioni mirate a mutanti plausibili: parametri non inoltrati,
  varargs alterati, `hashCode` non delegato e flag ignorati.

`RND`, `ES` e `LLM` restano esclusi perché nella matrice fornita dalle slide sono
marcati `No` per tutte le versioni `C_1`-`C_4`.

## Refactoring applicato

`JPAProperties` presenta un solo smell (`UseUtilityClass`). Il vincolo di non fare
modifiche estranee implica che, per questa classe, `C_1`-`C_4` restino uguali a
`C_0`: il candidato deterministico applica trasformazioni soltanto a
`DelegatingBroker`, dove esistono violazioni compatibili con il refactoring
previsto.

In `DelegatingBroker` sono state applicate soltanto trasformazioni compatibili con
il contratto pubblico:

- aggiunta di `@Override` a `equals` e `hashCode`;
- eliminazione della riassegnazione del parametro di `equals` tramite una variabile
  locale;
- conversione dell'ultimo parametro di `addLifecycleListener` da array a varargs,
  equivalente a livello binario.

Le 161 segnalazioni `AvoidCatchingGenericException` non sono state soppresse o
rimosse artificialmente. La classe deve intercettare `RuntimeException` per
applicare il `RuntimeExceptionTranslator` usato dalle facade. Anche
`TooManyMethods`, `ExcessivePublicCount`, complessità e accoppiamento dipendono in
gran parte dall'implementazione dell'ampia interfaccia pubblica `Broker`. Azzerarli
richiederebbe cambiare il contratto o spostare semplicemente le violazioni altrove.

Il progetto genera anche i quattro prompt completi per classe. Le versioni incluse
nel repository sono il candidato conservativo e deterministico prodotto durante
questa sessione. I prompt consentono di replicare separatamente l'esperimento con
Microsoft Copilot, come indicato nelle slide; eventuali output Copilot devono
essere conservati come esecuzioni indipendenti e non presentati come equivalenti
al candidato corrente.

## Risultati

Tutte le otto versioni `C_1`-`C_4` compilano contro le dipendenze binarie OpenJPA
2.0.0. Tutti i test previsti dalla rispettiva configurazione passano.

| Classe | C_0 NSmells | C_X NSmells | Differenza | Compila | Esito massimo (`C_4`) |
| --- | ---: | ---: | ---: | --- | --- |
| `DelegatingBroker` | 169 | 165 | -4 (-2,37%) | sì | BB, CF e MT passano (11 asserzioni) |
| `JPAProperties` | 1 | 1 | 0 | sì | BB, CF e MT passano (6 asserzioni) |

Le quattro versioni di `DelegatingBroker` hanno lo stesso candidato refactorizzato;
le quattro versioni di `JPAProperties` coincidono con `C_0`, perché l'unico smell
residuo è `UseUtilityClass` e non è stata introdotta una trasformazione automatica
non richiesta. L'aumento dei test non rende sicura nessuna ulteriore modifica
sulle violazioni strutturali residue.
Non vengono usate annotazioni di soppressione PMD.

## Metriche e correlazione con la bugginess

Sul dataset completo le sei metriche statiche considerate hanno correlazione
Pearson positiva con `Buggy=Yes`:

| Feature | Correlazione |
| --- | ---: |
| LOC | 0,398481 |
| WMC | 0,403147 |
| CBO | 0,403593 |
| RFC | 0,441943 |
| LCOM | 0,280986 |
| NSmells | 0,329910 |

Per `DelegatingBroker`, `NSmells` diminuisce di 4, mentre WMC, CBO, RFC e LCOM
restano invariati. LOC cresce da 1358 a 1359 per le annotazioni e la variabile
locale: è l'unica feature positivamente correlata che aumenta, di una sola linea.
Per `JPAProperties` tutte le metriche restano invariate, perché le quattro
varianti coincidono con `C_0`. Non risultano feature statiche negativamente
correlate, quindi il quarto quesito delle slide non è applicabile a queste sei
feature.

## Riproduzione

Da IntelliJ eseguire `it.uniroma2.isw2.openjpa.refactoring.Milestone4Main`.
Da terminale:

```bash
mvn compile -Dexec.mainClass=it.uniroma2.isw2.openjpa.refactoring.Milestone4Main exec:java
```

L'entrypoint seleziona nuovamente le classi dal CSV, crea un worktree temporaneo
del tag, calcola baseline e varianti, compila le versioni, esegue i test e scrive:

- `class_ranking.csv`;
- `baseline_metrics.csv` e `baseline_smells.csv`;
- `feature_correlations.csv`;
- `refactoring_results.csv`;
- sorgenti `C_0`-`C_4` e prompt sotto `classes/`.

## Minacce alla validità

- Le soglie LOC/WMC, smell, documentazione e parametri sono decisioni operative
  dichiarate per rendere le classi adatte al testing black-box; devono essere
  riportate insieme al numero di candidate risultanti dalla nuova esecuzione.
- I test sono mirati alle due classi e non equivalgono all'intera suite OpenJPA.
- Le metriche CK di `C_0` e `C_X` sono ricalcolate nello stesso contesto per rendere
  valido il confronto interno; possono differire leggermente dal calcolo batch
  dell'intera release presente nel dataset.
- La correlazione descrive un'associazione sul dataset, non un effetto causale.
- Un'eventuale esecuzione con Copilot può produrre sorgenti diversi: modello,
  versione, prompt, data e output devono essere registrati per la replica.
