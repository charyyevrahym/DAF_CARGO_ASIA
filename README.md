# DAF CARGO ASIA

**0.1.0-alpha · Code 1** — kompaniýa sürüjileri üçin içerki Android programma (Google Play däl).  
Türkmençe / Русский. Login, programma abunasy, VPS, Termux, Telegram ýok.

## Häzirki işleýän funksiýalar

- Gözleg: Aziýa ýurtlary, şäher, tirkeg, agram, sene, ýük görnüşi; gaýdyş ugry.
- 6 resmi ýük saýtyna geçiş. **Hiç bir çeşmä rugsatly awtomatiki API baglanyşygy tassyklanmady (0/6).** Bu bazarda ýük ýok diýmek däl.
- Eýran → Täjigistan, Türkmenistan ↔ Özbegistan üçin tassyklanan YukOn gözleg salgylary.
- Kompaniýanyň öz rugsatly maglumatyny elde ýa-da JSON faýly arkaly goşmak; Room/SQLite; gaýtalanyşy bölmek; möhleti geçenleri aýyrmak; saýlananlar.
- Ulag sazlamalary, şol bir walýutada ýangyç/ýol/arassa girdeji we km boýunça hasap.
- Diňe **täze ýerli ýazgylar** üçin saýlanan ugur boýunça bildiriş; internet biržalaryny rugsatsyz yzarlamaýar.
- Ähli maglumatlar telefonda, daşarky saýtlaryň öz hasap düzgünleri aýratyn.

## Ýygnamak

Codemagic → bu repository → branch `main`.

- `android-debug`: diňe synag; aýratyn `tm.dafcargo.asia.debug` paket.
- `android-signed`: kompaniýa üçin `tm.dafcargo.asia` paket. Codemagic-da bir gezek ygtybarly, hemişelik kompaniýa keystore-y `daf_cargo_asia` reference bilen sazlaň. Açar ýa-da parol GitHub-a ýerleşdirilmeli däl. Geljekde şol bir açar we package ID, ýokarlanýan versionCode saklansyn. Sürüjilere diňe şol açar bilen gol çekilen release APK paýlansyn; öňki APK-ny aýyrmak gerek däl.

[Taýýarlyk meýilnamasy](docs/PROJECT_PLAN.md) · [Çeşme auditi](docs/PROVIDER_AUDIT.md) · [Kompaniýa maglumat importy](docs/COMPANY_IMPORT.md) · [Tehniki hasabat](docs/RELEASE_REPORT.md)

Independent internal app; no affiliation with DAF or the listed freight exchanges is represented.
