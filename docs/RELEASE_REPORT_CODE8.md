# DAF CARGO ASIA — PRIVATE EDITION / NAVIGATOR V5
**0.7.0-alpha · Code 8**. Baseline: Code7 `ed747591a8f2d2d409dc70852fd77dc294eb2975`.

## Native üýtgeşmeler
- Aşaky menýu: diňe **Karta · Çat · Hasap**. Sazlamalar aýratyn ekran; ulag maglumatlary, birleşme, karta, GPS, bildirişler, internet/VPN, rugsatlar we maliýe eksporty.
- Ýük gözlegi, Bijack/başga çeşmeler, täze freight paýlaşmagy, filtrler, import we ýük bildirişleri işjeň önümçilikden aýryldy. Öňki freight Room bazasy awtomatiki pozulmaýar; köne WorkManager işi hiç zat okamazdan/pozmazdan tamamlanýar. Regression üçin öňki feed modullary we GeoNames test çeşmesine geçirildi. APK-da olar ýok.
- Karta: native MapLibre/OSM, DAF ulag nyşany, 450 ms kamera hereketi, zoom/merkezle, giňişlikli/doly ekran, gündiz/garaňky raster görnüşi, üç GPS ölçegi. Köne tizlik "häzirki" hökmünde görkezilmeýär. Doly ekran hem GPS ýagdaýyny görkezýär.
- Tassyklanan owner snapshot-laryň ýerli ýol taryhy: aýratyn SQLite, generation we trip/seq boýunça dedupe, 30 gün/5000 nokat, täze nokatda pruning. Diňe hakykatdan görülen yzygiderli nokatlar birikdirilýär; boşluklar doldurylmaýar. Taryh diňe eýe enjamynda panel açyk wagty alnan nokatlary öz içine alýar; uzakdaky doly trip arkhiwi däl.
- Çat: messenger toolbar, habar köpürjikleri, ýerli gözleg, sitataly tekst jogaby (öňki schema bilen utgaşykly), attachment, ses/okaldy bellikleri. Hakyky GPS-den garaşsyz. Video MIME ret edilýär; Spark/256 KiB/60 sek çäkleri we öňki media goragy saklanýar.
- Hasap: ýerli girdeji/çykdajy kategoriýalary, aýlyk/ýyllyk filtr, walýutalar aýratyn, BigDecimal hasap, arassa peýda, margin we JSON eksport. Öňki kalkulýator, hasap draft-y we eýe bilen açyk paýlaşmak saklanýar. Täze ledger sinhronlaşmaýar; diňe ýerli.

## Ýerine ýetirilen barlaglar
| Barlag | Netije |
|---|---|
| Kotlin Debug / Release kompilýasiýa | PASS |
| JVM regression (11 suite; 139 öňki + 5 täze) | 144/144, 0 fail, 0 skip |
| Firestore emulýator, GPS/cost | 100/100 |
| Firestore emulýator, chat (wideo ret etmek goşuldy) | 77/77 |
| Firebase config Python | 6/6 |
| Debug Lint | 0 errors, 50 warnings, 1 hint |
| Release Lint | 0 errors, 50 warnings, 1 hint |
| Release assemble | PASS |
| Debug AndroidTest APK assemble | PASS; testler enjamda işletilmedi |
| API 37 / Android 17, package/version | PASS: tm.dafcargo.asia, 0.7.0-alpha, 8 |
| ZIP align 16 KB | PASS |
| Native ELF ARM64/x86_64 | 6/6, iň pes PT_LOAD 16384 |
| Freight runtime classes / GeoNames assets ýok | PASS |
| Öňki Room schema, Firebase rules/indexes, manifest, Codemagic | git diff: üýtgemedi |

Gradle 9.6.0, resmi Android SDK 37.0/build-tools, JDK 21; Kotlin compiler 2.2.10. Host-da ýükleniş/TLS trust we JDK taýýarlamak üçin birnäçe gaýtalanyp synanyşyk zerur boldy. Soňky ähli Gradle buýruklary 117 task bilen üstünlikli tamamlandy. Lint duýduryşlarynyň köpüsi dependency update, UseKtx, unused resources we öňki SharedPreferences/Firestore meselelerine degişli; ýalňyşlyklar gizlenmedi.

Unsigned Release APK: **36,619,607 bytes**, SHA-256 `e69dd28bc818b496b62a0aaed5aede611eb74e4be1e57191271e45cf7d86ed2a`. Code7 unsigned 36,946,367 bytes; 326,760 bytes (~0.88%) kiçi. Bu ölçeg CPU/RAM/batareýa netijesi däl.

## Howpsuzlyk we galan synaglar
- Firebase Spark, tassyklanan pairing/security, GPS razylygy, öňki DB schema we Android package saklandy. Production Firebase rules deploy edilmedi; schema üýtgemedi.
- Mugt we rugsatly sputnik çeşmesi tassyklanmady, sputnik düwmesi öçük. Hakyky wideo goldawy ýok; Blaze/tölegli hyzmat açylmady.
- Çat fon bildirişleri öňki best-effort WorkManager; tiz FCM kepilligi ýok. Döwlet/operator/VPN arkaly hakyky elýeterlilik, iki telefon, Android UI screenshot, signed upgrade, GPS, media, ledger persistence instrumentation we CPU/RAM/batareýa hakyky enjamda entek synag edilmedi.
- Gol açary bu build gurşawynda ýok. Önümçilik APK Codemagic `main / android-signed` workflow arkaly şol bir `daf_cargo_asia` signing identity we öňki Firebase sazlamasy bilen ýygnalmaly. Öňki APK-y pozman üstüne täzelemek gerek.
