# Kompaniýanyň rugsatly faýly

Kompaniýa öz ýük maglumatlaryny sürüjä faýl görnüşinde iberip biler. Sürüji "Gözleg → Kompaniýadan JSON faýly" saýlap, diňe saklamaga rugsat berlen faýly açýar. Bu feed ýa-da üçünji tarap biržasynyň eksporty däl.

Schema 1. UTF-8 JSON root: `{"schema":1,"loads":[]}`. Empty array is valid; no fake listings are distributed. Up to 1 MiB and 250 records. Each record must be an object with string (or null for optional) fields:

| Key | Requirement |
|---|---|
| fromCountry, toCountry | ISO country codes supported by app, e.g. IR, TJ, TM |
| fromCity, toCity | Required name |
| cargo | Required description |
| sourceLabel | Required actual source company or authorized record |
| tons | Optional positive decimal string |
| trailer | Optional ANY / TENT / REEFER / FLATBED / CONTAINER / TANK / LOWBED / OTHER |
| pickupDate, expiresDate | Optional ISO YYYY-MM-DD, not expired |
| price | Optional **total** amount, decimal string, never per-km/rate without conversion and explicit total |
| currency | Supported code, required if price present; no implicit currency for imported prices |
| distanceKm | Optional positive actual road-distance estimate |
| contact | Optional contact you're permitted to retain |
| originalUrl | Optional HTTPS original link |

**No artificial sample listings included.** Blank/unknown data should remain blank; do not guess values. If an invalid or expired row is found, the batch is rejected (not partially imported). Exact normalized duplicates are ignored; distinct loads with same generic board link are not collapsed just by URL. Different price/date data may be separate rows; no cross-provider ID reconciliation without verified IDs. Import is manual, no shared server and no third-party contact scraping. Room uses private app storage, no destructive migration fallback. Device uninstall removes app data; in-place signed updates preserve it. Any company file transfer must protect the contacts and records according to the company's data policy.
