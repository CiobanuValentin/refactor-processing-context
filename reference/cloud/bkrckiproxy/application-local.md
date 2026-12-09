# Cloud bkrckiproxy (branch arval): `application-local.yml` (poze din 09.12)

Doar ce contează pentru migrare; restul fișierului nu e transcris.

| Cheie | Valoare |
|---|---|
| `kafka.producers[0].topic` | `AP26136B302-PFBEL-GRANTING-CUSTOMERCREDITHISTORYCKITOPIC-DEV` (status către Camunda) |
| `kafka.producers[1].topic` | `AP26136B311-PFBEL-GRANTING-ERRORTOPIC-DEV` |
| `kafka.producers[2].topic` | `A102701-PFBEL-GRANTING-ARVALAPPLICATIONSTATUSTOPIC-DEV` |
| `kafka.consumers[0].topic` | `AP26136B314-PFBEL-GRANTING-CUSTOMERIDENTIFICATIONCKITOPIC-DEV` |
| `kafka.consumers[1].topic` | `A102701-PFBEL-GRANTING-ARVALAPPLICATIONTOPIC-DEV` |
| consumer group | `GRANTING-API-GROUP` |
| `kafka.retries.max.attempts` / `interval` | `1` / `1000` |
| `proxy-name` | `BKRCKI` |
| `server.port` | `14006` |
| client SOAP | `bkrcki-backend-endpoint`, interfața `urn.bkr.wsdl.cki.CKIPort` |

Ordinea producătorilor corespunde cu `ProxyConsumer` nou: `[0]` status granting, `[1]` error, `[2]` status Arval.

Secțiunile cu URL-urile celorlalte proxy-uri (`dnb`, `bkrcki`, `scal`, `rvdr`, `bkreva`, `bkrvis` cu `credit-endpoint: "/getVisEntity"`) erau citite doar de `PartialDataFetcher` / `ApplicationBuilderPG`. După ce cki nu mai construiește aplicația, nu le mai citește nimeni și pot fi șterse din toate profilele (împreună cu `RestClientConfig`, dacă nu mai are alt utilizator).

`kafka.retries.*` mai sunt citite doar dacă rămâne un `KafkaConfig`; în proiectul real nu mai există.
