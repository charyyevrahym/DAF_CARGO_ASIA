# DAF CARGO ASIA · PRIVATE EDITION

**0.7.0-alpha · Code 8 · NAVIGATOR** — bir DAF ulagy, eýesi we sürüjisi üçin şahsy Android programma. Google Play, VPS, Termux, Telegram, registrasiýa we abuna ýok. Türkmençe (öňki rusça saýlawy saklanýar).

## Üç bölüm
- **Karta:** MapLibre + HTTPS OpenStreetMap, diňe hakyky rugsatly GPS nokady, uly karta, gündiz/gijeki raster garaňkylaşdyrmasy, ulalt/kiçelt, merkezle, geniş ekran. GPS köne bolsa tizlik häzirki baha hökmünde görkezilmeýär. GPS diňe sürüjiniň razylygy bilen iş saparynda; 30 sek hereket / 5 min tassyklanan duruş. Firestore-da diňe bar bolan soňky nokat ulgamy ulanylýar.
- **Ýol taryhy:** eýe enjamynda kartada açyk wagty hakykatdan görülen server-tassyklanan nokatlar (öz SQLite bazasy, 30 gün / 5000 nokat çägi); ýitiren nokatlary, takyk ýol geometriýasyny ýa-da marşruty oýlap tapmaýar. Gaýtalanýan nokatlar aýry; şol bir saparyň yzygiderli, aralygy belli bolan nokatlarynyň arasynda çyzyk. Doly uzakdaky sapar taryhy däl.
- **Çat:** şahsy messenger görnüşi, tekst, ses (60 sek / 256 KiB), JPEG/PNG, PDF/TXT, açyk saýlanan ýerleşiş, ýerli habar gözlegi, tekst görnüşinde sitataly jogap, hakyky sent/delivered/read ýagdaýlary we habar wagty. GPS-den garaşsyz; ulag sürýän wagty ulanmaň. Firestore Spark çägindäki öňki media goldawy saklanýar. Wideo we tiz fon push entek tassyklanmady; Blaze/Storage açylmaýar.
- **Hasap:** girdeji, ýangyç, ýol, tehniki hyzmat, sapar, arassa peýda, aýlyk/ýyllyk döwürler, walýuta boýunça aýratyn jemler, JSON eksport. Täze maliýe ýazgylary diňe şu telefonda, öňki sapar çykdajy kalkulýatory we açyk rugsatly eýe bilen paýlaşma saklanýar. Doly ledger sinhronlaşmasy entek ýok.
- **Sazlamalar:** ulag maglumatlary, eýe–sürüji birleşmesi, karta görnüşi, GPS, internet/VPN ýagdaýy, Android bildiriş/rugsat sazlamalary, maliýe eksporty.

## Maglumat we howpsuzlyk
Ýük gözlegi, çeşmeler, täze ýük paýlaşmasy, ýerleşiş boýunça ýük gözlegi we onuň fon bildirişleri aýryldy. Öňki freight Room bazasy, saklanan çykdajy, çat we GPS maglumatlary üýtgedilmeýär. Legacy freight logikasy diňe regression testlerinde galýar; öňki çat ýük ýazgylary taryh hökmünde okalýar. Firebase howpsuzlyk düzgünleri, pairing, TLS we Codemagic gol çekiş sazlamalary üýtgemedi. Sürüji GPS-ni öçürse çat elýeterli bolýar. Ulag koordinaty hakyky wagt hökmünde nädogry görkezilmeýär.

- [GPS ulanmak](docs/GPS_OPERATIONS.md)
- [Firestore howpsuzlygy](docs/GPS_FIREBASE.md)
- [Internet dikeldişi](docs/NETWORK_RECOVERY.md)
- [Çat çäkleri](docs/CHAT_OPERATIONS.md)

## APK
Codemagic: main / android-signed. Öňki hemişelik `daf_cargo_asia` signing identity we kompaniýanyň Firebase konfigurasiýasy ulanylsyn. Paket `tm.dafcargo.asia`, minSDK 26, targetSDK 37. Önümçilik Firebase düzgünlerini bu wersiýa üýtgetmeýär.
