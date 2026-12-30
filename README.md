# DAF CARGO ASIA

**0.6.1-alpha · Code 7 · ATLAS PREMIUM** — kompaniýa sürüjileri üçin içerki Android programma (Google Play däl).
Türkmençe / Русский. Login, programma abunasy, VPS, Termux, Telegram ýok.

## Häzirki işleýän funksiýalar

- Gözleg: Aziýa ýurtlary, şäher, tirkeg, agram, sene, ýük görnüşi; gaýdyş ugry.
- 10 çeşme: **Bijack — resmi mugt public read-only MCP, 1/10 hakyky feed;** galan 9 web-only. IR→TJ, IR→TM we TM→IR live Kotlin synagy geçdi; asyl sahypada elýeterliligi tassykla. Agram/baha/kontakt MCP jogabynda ýok, emeli maglumat ýok.
- Eýran → Täjigistan, Türkmenistan ↔ Özbegistan üçin tassyklanan YukOn gözleg salgylary.
- Kompaniýanyň öz rugsatly maglumatyny elde ýa-da JSON faýly arkaly goşmak; Room/SQLite; gaýtalanyşy bölmek; möhleti geçenleri aýyrmak; saýlananlar.
- Ýerli ýazgylar üçin baha/walýuta/kontakt filtrleri, sürüjiniň bir gezeklik GPS-i boýunça şäher merkezine göni 1–500 km aralyk (GeoNames; road distance däl), çatda saýlanan ýük paýlaşmak.
- Ulag sazlamalary, şol bir walýutada ýangyç/ýol/arassa girdeji we km boýunça hasap.
- Diňe **täze ýerli ýazgylar** üçin saýlanan ugur boýunça bildiriş; internet biržalaryny rugsatsyz yzarlamaýar.
- Ähli maglumatlar telefonda, daşarky saýtlaryň öz hasap düzgünleri aýratyn.

## GPS we internet
- Bir APK-da eýe/sürüji režimi, diňe sürüjiniň iş saparyndaky açyk razylygy bilen GPS. MapLibre + OSM; hereketde 30 sekunt, tassyklanan duruşda 5 minut maksatly GPS paýlaşyş aralygy.
- Firebase Spark, bir gezeklik pairing, owner-only client read; Code3-de ulanyjynyň telefon synagy Firebase/GPS/tekstli çaty tassyklady; Code4–Code7 we ýurtlardaky tor synagy entek tassyklanmady. Sazlama bolmasa GPS OFF.
- Android default-network observe (Wi-Fi / mobil / VPN); VPN APK içinde ýok; TLS/Tor routing üýtgemeýär. SQLite GPS/sapar/çykdajy draft; diňe açyk rugsatly çykdajy paýlaşylýar, offline nobat gaýtalanmazdan sync.
- [GPS ulanyş we Firebase sazlama](docs/GPS_OPERATIONS.md) · [Firestore howpsuzlyk](docs/GPS_FIREBASE.md) · [Internet dikeldişi](docs/NETWORK_RECOVERY.md).

## Şahsy çat
- Eýe we şol bir tassyklanan sürüji: tekst, ses (60s/256 KiB çäginde), JPEG/PNG surat, PDF/TXT faýl (256 KiB), açyk saýlanan geolokasiýa we rugsatly ýerli ýük jemlemesi.
- SQLite history/outbox, stable-id dedupe, sent/delivered/read hakyky ack, yzygiderli Firebase sync; peer last-seen takyk online kepilligi däl.
- Çat GPS ýagdaýyndan garaşsyz; ulag sürýän wagty telefony ulanmazlyk duýduryşy, sessiz gizlin mazmunsyz bildiriş. Geolokasiýa açyk saýlanyp iberilýär.
- Firebase Storage gerek däl (Blaze talap edýär). Kiçi Firestore Blob, Spark quota, uly faýllar ret edilýär. Closed-app WorkManager bildirişleri best-effort, instant FCM ýok.
- [Çat ulanmak we çäkler](docs/CHAT_OPERATIONS.md) · [Çat rules](docs/CHAT_CLOUD.md).
- [Fleetbase/Navigator audit](docs/REFERENCE_FLEETBASE.md) · [Traccar audit](docs/REFERENCE_TRACCAR.md). Hiç hili upstream kod/dependency göçürilmedi.

## Ýygnamak

Codemagic → bu repository → branch `main`.

- `android-debug`: diňe synag; aýratyn `tm.dafcargo.asia.debug` paket.
- `android-signed`: kompaniýa üçin `tm.dafcargo.asia` paket. Codemagic-da bir gezek ygtybarly, hemişelik kompaniýa keystore-y `daf_cargo_asia` reference bilen sazlaň. Açar ýa-da parol GitHub-a ýerleşdirilmeli däl. Geljekde şol bir açar we package ID, ýokarlanýan versionCode saklansyn. Sürüjilere diňe şol açar bilen gol çekilen release APK paýlansyn; öňki APK-ny aýyrmak gerek däl. Code7 64-bit ARM64 we x86_64 ABI. GPS açylmagy üçin kompaniýanyň Firebase JSON metadata-syny aýratyn Codemagic variable arkaly sazla.

[Taýýarlyk meýilnamasy](docs/PROJECT_PLAN.md) · [Çeşme auditi](docs/PROVIDER_AUDIT.md) · [Kompaniýa maglumat importy](docs/COMPANY_IMPORT.md) · [Code7 hakyky ýük feed-i we audit](docs/LIVE_FREIGHT_AUDIT_2026-12-30.md) · [Code6 ýük gözlegi we hasabat](docs/RELEASE_REPORT_CODE6.md) · [Code5 ATLAS tehniki hasabat](docs/RELEASE_REPORT_CODE5.md) · [Code4 tehniki hasabat](docs/RELEASE_REPORT_CODE4.md) · [Code3 öňki hasabat](docs/RELEASE_REPORT.md)

Independent internal app; no affiliation with DAF or the listed freight exchanges is represented.
