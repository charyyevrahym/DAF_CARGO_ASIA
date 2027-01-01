# DAF CARGO ASIA · NAVIGATOR V5

**0.8.1 · Code 10** · Bir ulagyň eýesi bilen sürüjisi üçin türkmençe Android programmasy. Jetpack Compose, Material 3 we MapLibre Native ulanylýar. Paket `tm.dafcargo.asia` bolup, Android 8.0 we ondan täze wersiýalary goldaýar.

## Karta

GPS ýok wagty diňe sebit kartasy açylýar. Ulag nyşany üçin rugsatly hakyky nokat gerek. DAF nyşanynyň ugry şol bir saparyň yzygiderli iki ölçeginden hasaplanýar. Aralyk juda az bolsa, ulag duranda ýa-da ölçegler könelse, ugruň görkezijisi aýrylýar.

- Hereketde 2 minutdan, duralgada 7 minutdan köne maglumat häzirki tizlik hökmünde görkezilmeýär. Eýe üçin tassyklanmadyk tor, ýerli keş ýa-da näsazlyk hem şol çäklendirmäni döredýär.
- Tizlik, geçilen ýol, duralga we soňky GPS wagty adaty ekranda göni görünýär. Kiçi ekranda ýa-da has uly şriftde ulag setirine basyp jikme-jik maglumaty açyp bolýar. Ýokarky Eýesi/Sürüji düwmesi enjam birleşmesini we sapar dolandyryşyny açýar.
- 3D düwmesi kartanyň kamerasyny egýär. Şeýlelikde ýol perspektiwada görünýär. Jaýlaryň üç ölçegli modelleri ýok.
- Gündiz we gije görnüşleri [OpenStreetMap](https://www.openstreetmap.org/copyright) gatlagyny ulanýar. Sputnik görnüşi [NASA GIBS](https://www.earthdata.nasa.gov/about/esdis/eosdis/gibs) hyzmatynyň Blue Marble umumy şekilidir. Surat hakyky wagtda täzelenmeýär. Iň ýokary asyl masştaby 8. Has ýakynlaşdyrylanda şol şekil ulalýar.
- Pes masştabda serhetler üçin [Natural Earth](https://www.naturalearthdata.com/) 1:110m maglumatlary `world-atlas@2.0.2` arkaly GeoJSON görnüşine geçirildi. Ygtyýarnamasy `app/src/main/assets/world-atlas-LICENSE.txt` faýlynda. Bu gatlak ýol görkezmek üçin ýeterlik takyklykda däl.
- Kartanyň görünýän bölegine degişli öýjükler saýlanan hyzmatdan soralýar. Koordinatlar, ulagyň belgisi, Firebase açarlary we habarlar karta çeşmesine iberilmeýär. Öýjükleriň belgilerinden görkezilýän sebiti bilip bolýar.

## Çat

Eýe we sürüji enjamlary bir gezek ygtybarly birikdirilenden soň, GPS öçük wagty hem habar alyşmak bolýar. Habarlar SQLite nobatynda saklanýar. Bir bellik iberilendigini, iki bellik gowşandygyny, reňkli iki bellik okalandygyny aňladýar. «Ulgamda» soňky 3 minudyň içinde serweriň tassyklaýan işjeňligine esaslanýar.

- Habar menýusyndan jogap berip, göçürip ýa-da şu enjamdaky nusgany pozup bolýar. Nobatdaky habarlar pozulmaýar. Pozulan habarlaryň açarlary olaryň täzeden ýüklenmeginiň öňüni alýar.
- Ses 60 sekunda çenli ýazylýar. Tolkun şekili mikrofondan alnan amplitudalardan gurulýar. Öňki ses ýazgylary üçin galp tolkun döredilmeýär.
- JPEG we PNG suratlary gysylýar. MP4 wideo, ses, PDF we TXT bilen birlikde her goşundy üçin 256 KiB çäk bar. Wideo awtomatiki gysylmaýar. Goşundylar Firestore-da saklanýar. Storage we Blaze açylmaýar. Spark kwotalary gutarsa hyzmat wagtlaýyn çäklener.
- **Önümçilige çykarmakdan öň** iki enjamy hem täzeläň we `firebase/firestore.rules` düzgünlerini synamak hem-de ýerleşdirmek gerek. Öňki düzgünler MP4 wideony kabul etmeýär. Kod ýüklenende düzgünler öz-özünden ýerleşdirilmeýär.

## Hasap we sazlamalar

Ýazga bassaňyz üýtgetmek penjiresi açylýar. Saparyň şol bir adyny ýa-da belgisini ulansaňyz, aý çalşanda hem ähli degişli ýazgylary bir hasabatda görüp bolýar. Walýutalar aýratyn jemlenýär. Sürüjä berlen pul çykdajy hökmünde hasaplanýar. Şol puluň hasabyna edilen çykdajyny iki gezek girizmäň.

Hasap bölüminde JSON nusgasyny saklap, sazlamalarda yzyna dikeldip bolýar. Öňki ýazgylaryň üstünden ýazylmaýar. Nusga diňe maliýe depderini öz içine alýar we şifrlenmeýär. Ony ygtybarly ýerde saklaň. Profil atlary we suratlar diňe şu enjamda saklanýar. Enjamy birikdirmek üçin Firebase tassyklamasy gerek.

## Gurmak we barlamak

JDK 21, Android SDK 37.0 we Build Tools 37.0.0 gerek.

```sh
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
./gradlew :app:connectedDebugAndroidTest
python3 scripts/test_configure_firebase.py
```

Codemagic ulgamynda `android-signed` iş tertibini ulanyň. Bar bolan `daf_cargo_asia` gol açary we `firebase_config` toparyndaky `DAF_FIREBASE_CONFIG_B64` saklanýar. Açar bilen Firebase sazlamasyny Git-e goşmaň. Gol çekilen netijäniň ýoly `app/build/outputs/apk/release/app-release.apk`.

- [GPS we enjamlar](docs/GPS_OPERATIONS.md)
- [Firebase düzgünleri](docs/GPS_FIREBASE.md)
- [Tor dikeldişi](docs/NETWORK_RECOVERY.md)
- [Çat](docs/CHAT_OPERATIONS.md)

## Emulýatorda interfeýsi barlamak

Şahsy maglumatlary bolmadyk, gulpy açyk Android emulýatoryny ulanyň. Ekran synagy üçin `google-services.json` goşulmadyk debug wersiýasy gerek. Birnäçe enjam bar bolsa `ANDROID_SERIAL` arkaly emulýatory saýlaň.

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
./scripts/emulator_qa.sh
```

Synag Karta, Çat, Hasap we Sazlamalar bölümlerini gezýär. Üstünlikli geçende dört PNG suraty we synag ýazgylaryny `app/build/emulator-qa-…` bukjasynda saklaýar. Soňra maglumat bazasy, ulag kartasy we geçiş synaglary geçirilýär. Şahsy nusgalar Git-e goşulmaýar.
