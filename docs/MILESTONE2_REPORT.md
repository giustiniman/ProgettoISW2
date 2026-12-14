# Milestone 2 - confronto dei classificatori

## Protocollo

Il dataset contiene 11.657 istanze class-release, 12 release, 23 feature numeriche
inclusa `NSmells` e 1.560 istanze `Buggy=Yes` (13,38%). `Project`, `Release` e
`Class` sono identificatori e non sono usati come predittori.

L'esperimento confronta tre classificatori (`RandomForest`, `NaiveBayes` e `IBk`)
e cinque strategie di selezione delle feature, ognuna eseguita sia senza sia con
bilanciamento. La matrice contiene quindi 3 x 5 x 2 = 30 configurazioni.

| Strategia | Implementazione |
| --- | --- |
| None | Usa tutte le 23 feature. |
| InfoGain | `InfoGainAttributeEval + Ranker`, migliori 6 feature. |
| Spearman | Valore assoluto di rho tra feature e `Buggy`, seguito da `Ranker`, migliori 6 feature. |
| Wrapper forward | Ricerca sequenziale in avanti; valuta i sottoinsiemi con lo stesso classificatore della pipeline. |
| Wrapper backward | Parte da tutte le feature e applica eliminazione sequenziale all'indietro con lo stesso classificatore. |

I wrapper massimizzano l'AUC di `Buggy=Yes` con una 3-fold interna. Il
classificatore interno include la stessa standardizzazione usata dalla pipeline.
Per rendere eseguibile la ricerca annidata, il valutatore wrapper RandomForest usa
10 alberi e un solo thread; la RandomForest valutata nel fold esterno conserva la
configurazione completa. Questa approssimazione riguarda solo la scelta del
sottoinsieme e deve essere dichiarata tra le minacce alla validita'.
Per IBk il wrapper usa la ricerca esatta KD-tree al posto della scansione lineare;
distanza e numero di vicini restano quelli del classificatore originale.
La ricerca forward parte dalla migliore singola feature e non valuta il
sottoinsieme vuoto; la backward conserva almeno una feature. Il balancing, quando
richiesto, viene applicato dopo la selezione.

Tutte le trasformazioni sono apprese esclusivamente sul training fold esterno:
selezione delle feature, media e deviazione standard e resampling non vedono mai
il test. `Resample` modifica soltanto il training e lo porta verso una distribuzione
1:1; il test mantiene la distribuzione reale. Questa struttura evita leakage.

La valutazione ufficiale usa una 10-times 10-fold cross-validation stratificata.
Come controllo temporale aggiuntivo viene prodotto un walk-forward per release:
ogni release e' prevista usando soltanto quelle precedenti. Seed iniziale: 42.

Le metriche sono Precision, Recall, F1, AUC, Kappa e NPofB20, tutte riferite alla
classe positiva `Yes`. NPofB20 misura la quota di istanze buggy trovate entro un
budget del 20% delle LOC, ordinando per probabilita' buggy divisa per LOC.

Il `BClassifier` e' la configurazione che massimizza nella 10-times 10-fold lo
score riproducibile `(AUC + Kappa + NPofB20) / 3`. Il walk-forward non partecipa
alla scelta, ma documenta quanto i risultati cambiano rispettando l'ordine temporale.

## Stato dei risultati

I CSV presenti prima di questa modifica appartengono alla vecchia matrice di 12
configurazioni, che includeva soltanto InfoGain come feature selection. Non devono
essere usati per dichiarare il nuovo vincitore. La tabella dei 30 esperimenti e il
nuovo `BClassifier` vanno riportati qui dopo una nuova esecuzione completa di
`Milestone2Main`.

La run e' intenzionalmente piu' lenta della precedente: ogni wrapper esegue una
validazione interna per numerosi sottoinsiemi in ognuno dei fold esterni. Questo
costo e' necessario per confrontare gli approcci senza selezionare le feature una
sola volta sull'intero dataset.

## Artefatti

- `output/milestone2/walk_forward_details.csv`;
- `output/milestone2/cross_validation_summary.csv`;
- `output/milestone2/classifier_comparison.csv`.

Dopo la rigenerazione della Milestone 2 occorre rieseguire anche la Milestone 3,
perche' legge automaticamente la riga `Selected=Yes` e riaddestra quel modello.
