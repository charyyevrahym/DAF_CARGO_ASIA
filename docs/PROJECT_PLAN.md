# DAF CARGO ASIA V1 — Ýörite kompaniýa programmasy

Öňki başlangyç meýilnama (commit 6f2b4dc) Kotlin/Jetpack Compose, Room we okuw däl, hakyky ýük maglumatlaryna esaslanýan gözleg niýeti bilen döredildi. 2026-12-30 ýerli wagt boýunça maksat üýtgedildi: **Google Play üçin däl, diňe kompaniýanyň sürüjilerine paýlanýan APK**.

## Funksiýalar
- Login, registrasiýa, programma içindäki abuna/töleg ýok.
- Ulag sazlamasy: model, döwlet belgi (islege görä), tirkeg, göterijilik, ýangyç/ýol çykdajylary, walýuta.
- Gözleg: ýurt, şäher, ýükleniş senesi, ýüküň görnüşi, agram, tirkeg; ters ugur. Hakyky ýük çeşmesine geçiş.
- Ýerli ygtyýarly ýük ýazgylary, saýlananlar, kompaniýa JSON importy, çykdajy hasaplamasy. Çeşme, asyl link, goşulan wagty; näbelli maglumat näbelli.
- Bildiriş diňe täze ýerli ygtyýarly ýazgy gabat gelende (WorkManager); rugsatly hakyky uzakdan feed alnan ýagdaýynda aýratyn täze integrasiýa.
- API rugsady we ygtybarly şert bolmasa link-only. Hiç hili maglumat galplaşdyrylmasyn, paywall/scraping bolmasyn.
- Ýurtlar: TM, IR, TJ, UZ, KZ, KG, AF, PK, CN, AZ, TR we beýleki Aziýa ýurtlary. Üstünlik IR–TJ we TM bilen bagly ugurlar.
- Türkmençe / rusça. Dark native UI, ýönekeý, gereksiz grafika ýok.

## Maglumat howpsuzlygy
API açary APK-nyň içine ýerleşdirilmez. Häzirki wersiýada hiç hili provider credential alynmady; açar saklamak zerurlygy ýok. Provider terms ygtyýar berse, her müşderiniň aýratyn açary Android Keystore bilen kodlanyp, log/backup/Git daşynda saklanar. COM-STIL açary serwerde saklamagy talap edýär; merkezi backend diňe resmi ygtyýarlylyk zerur bolsa we aýratyn rugsat bilen. 
Manual/local own records and contacts remain device-local; backup disabled. No external communications, postings, bookings, redistribution, scraping or unapproved purchase.

## Code 2: GPS we connectivity
- Bir DAF, bir sürüji, bir eýe; APK režimi ýerli saýlanýar, hakyky role Auth/Firestore Rules arkaly. Driver consent/foreground notification, offline outbox, last GPS/stop/speed/distance, no hidden tracking.
- Firebase Spark, MapLibre/OSM. Owner-only access; cloud config absent => disabled. Official regional access unverified.
- System default-network/VPN state change, reconnect with bounded WorkManager; GPS/trip and cost independent SQLite, explicit cost share, no default cloud upload.

## Code 3: Iki enjamyň şahsy çaty
- Firebase Auth/Rules şol bir owner/driver generation, text/media bounded, no public, no paid Cloud Storage; Spark-only.
- SQLite outgoing/history, actual ack/receipt, read-intent retry, local presence/last seen, WorkManager best-effort.
- Driver stationary/rugsat guard; sensitive content hidden in notifications. No automatic GPS location share except approved driver trip, chat location user action.
- Five GitHub repository source/license audit, no copied code/dependencies. Driver lost-fix gate and durable visible read intent implemented. Full GPS history not added (latest current data only).

## Häzirki durum
Native alpha, 6 resmi web link, 0 tassyklanan API. Provider audit and conditional plan: PROVIDER_AUDIT.md. Actual Android test/build evidence: RELEASE_REPORT.md.
