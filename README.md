# DAF CARGO ASIA

**0.2.0-alpha · Code 2** — kompaniýa sürüjileri üçin içerki Android programma (Google Play däl).  
Türkmençe / Русский. Login, programma abunasy, VPS, Termux, Telegram ýok.

## Häzirki işleýän funksiýalar

- Gözleg: Aziýa ýurtlary, şäher, tirkeg, agram, sene, ýük görnüşi; gaýdyş ugry.
- 6 resmi ýük saýtyna geçiş. **Hiç bir çeşmä rugsatly awtomatiki API baglanyşygy tassyklanmady (0/6).** Bu bazarda ýük ýok diýmek däl.
- Eýran → Täjigistan, Türkmenistan ↔ Özbegistan üçin tassyklanan YukOn gözleg salgylary.
- Kompaniýanyň öz rugsatly maglumatyny elde ýa-da JSON faýly arkaly goşmak; Room/SQLite; gaýtalanyşy bölmek; möhleti geçenleri aýyrmak; saýlananlar.
- Ulag sazlamalary, şol bir walýutada ýangyç/ýol/arassa girdeji we km boýunça hasap.
- Diňe **täze ýerli ýazgylar** üçin saýlanan ugur boýunça bildiriş; internet biržalaryny rugsatsyz yzarlamaýar.
- Ähli maglumatlar telefonda, daşarky saýtlaryň öz hasap düzgünleri aýratyn.

## GPS we internet
- Bir APK-da eýe/sürüji režimi, diňe sürüjiniň iş saparyndaky açyk razylygy bilen GPS. MapLibre + OSM; hereketde 30 sekunt, tassyklanan duruşda 5 minut maksatly GPS paýlaşyş aralygy.
- Firebase Spark, bir gezeklik pairing, owner-only client read; hiç hili Firebase project/ýerli operator real synagy entek geçirilmedi. Sazlama bolmasa GPS OFF.
- Android default-network observe (Wi-Fi / mobil / VPN); VPN APK içinde ýok; TLS/Tor routing üýtgemeýär. SQLite GPS/sapar/çykdajy draft; diňe açyk rugsatly çykdajy paýlaşylýar, offline nobat gaýtalanmazdan sync.
- [GPS ulanyş we Firebase sazlama](docs/GPS_OPERATIONS.md) · [Firestore howpsuzlyk](docs/GPS_FIREBASE.md) · [Internet dikeldişi](docs/NETWORK_RECOVERY.md).

## Ýygnamak

Codemagic → bu repository → branch `main`.

- `android-debug`: diňe synag; aýratyn `tm.dafcargo.asia.debug` paket.
- `android-signed`: kompaniýa üçin `tm.dafcargo.asia` paket. Codemagic-da bir gezek ygtybarly, hemişelik kompaniýa keystore-y `daf_cargo_asia` reference bilen sazlaň. Açar ýa-da parol GitHub-a ýerleşdirilmeli däl. Geljekde şol bir açar we package ID, ýokarlanýan versionCode saklansyn. Sürüjilere diňe şol açar bilen gol çekilen release APK paýlansyn; öňki APK-ny aýyrmak gerek däl. Code2 64-bit ARM64 we x86_64 ABI. GPS açylmagy üçin kompaniýanyň Firebase JSON metadata-syny aýratyn Codemagic variable arkaly sazla.

[Taýýarlyk meýilnamasy](docs/PROJECT_PLAN.md) · [Çeşme auditi](docs/PROVIDER_AUDIT.md) · [Kompaniýa maglumat importy](docs/COMPANY_IMPORT.md) · [Tehniki hasabat](docs/RELEASE_REPORT.md)

Independent internal app; no affiliation with DAF or the listed freight exchanges is represented.
