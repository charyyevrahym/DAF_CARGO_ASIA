# DAF CARGO ASIA — ATLAS PREMIUM
**0.5.0-alpha · Code 5**

## Dizaýn we çäk
Code4 main `e7af20f` esas hökmünde alyndy. Rahym öňünden taýýarlanan ATLAS interaktiw HTML nusgasyny tassyklady. Täze Android interfeýsi native Kotlin + Jetpack Compose; HTML/WebView programma hökmünde goşulmady. Nusgadaky demonstrasiýa koordinatlary, ýükleri, GPS sanlary, hatlary we maliýe sanlary önümçilik programmanyň içine geçirilmedi.

- Grafit garaňky fon, zümrüt esasy reňk, native Roboto tipografiýasy, ykjam ýokarky status, birmeňzeş kart/düwme şekilleri we aşaky 5 bölüm.
- GPS bölümi başlangyç ekran. Eýe/sürüji saýlawy GPS bölüminde segmented control; işjeň/başlanýan paýlaşma ýa-da dowam edýän birikme amaly wagty beýleki režime geçmek bloklanýar. Eýede karta, soňky nokat, tizligiň/ýoluň ölçegleri, duralgasy, maglumat wagty we takyklyk öňe çykaryldy. Karta şol bir MapLibre/OSM (260dp); tile çeşmesi, lifecycle we dikeldiş logikasy üýtgemedi. Könelen we ýok maglumat aýratyn görkezilýär. Eýe pairing sazlamalary zerur bolanda açylýar.
- Sürüjide iş sapary, ulag ady/belgisi, GPS ýagdaýy, nobat, start/pause/finish we açyk razylyk esasy kartda. Howpsuz jübütlik şol öňki Firebase logikasy. GPS off bolsa çat işlemegini dowam etdirýär; sürüş duýduryşy saklanýar.
- Gözlegde IR→TJ, TM→UZ, UZ→TM çalt ugurlar; goşmaça filtrler ýygnalýar, işjeň filtr sany görünýär, gaýdyş ugry, ýerli ýazgylar we saýlanan ýükler saklanýar. Diňe 6 resmi saýta rugsatly web geçiş; awtomatiki API henizem 0/6. Ýerli import we notification öňküligine.
- Çatda peer header we hakyky connection/last seen, incoming/outgoing message kartlary, attachment/mic/send üçin 48dp düwmeler, taryh/arassalama/bildiriş menýusy. Öňki medianyň ölçeg çägi, read receipts, no GPS restriction we offline nobaty saklanýar.
- Çykdajy bölüminde hakyky girizilen sanlar boýunça net benefit, km we jemi çykdajy ýokarda; öňki calculator, local autosave, walýuta we explicit share düzgüni saklanýar.
- Ulag sazlamasynda gysga summary we redaktirleme bottom sheet, GPS/çat/dil/çeşme geçişleri. Türkmençe/rusça. Status bar dark contrast saklandy.
- Täze fon prosesi ýa-da täze dependency ýok. APK maglumatlary, package ID, permission manifest, Room schemas, Firebase rules/index, GPS service, cloud/queue/transport kodlary, signing, Codemagic sazlamalary üýtgedilmedi.

## Synag we build subutnamasy
- Debug/Release native Kotlin compile PASS.
- `:app:testDebugUnitTest`: **116/116** (7 suite; 0 failure/error/skip).
- Hakyky ýerli Firestore emulator v1.21.0: **176/176** (100 GPS/çykdajy + 76 çat); Python Firebase konfigurasiýa: 6/6. Production Firebase-de hiç hili ýazgy/rules deployment edilmedi.
- Gradle `:app:testDebugUnitTest :app:assembleRelease :app:lintRelease`: **BUILD SUCCESSFUL**, 53m28s cold build, 76 task (71 executed, 5 cache). Full Release Lint: **0 errors, 19 warnings, 1 hint**. Synaglar aýrylmady, duýduryşlar gizlenmedi.
- Gradle `:app:lintDebug :app:assembleDebugAndroidTest`: **BUILD SUCCESSFUL**, 15m55s; 61 task (39 executed, 2 cache, 20 up-to-date). Full Debug Lint: **0 errors, 19 warnings, 1 hint**. 19 instrumentation test cases (2 täze native navigation test), test APK 1 268 798 bytes; kompilýasiýa we packaging geçdi, enjamda ýerine ýetirilmedi.
- Unsigned Release APK: **36 652 375 bytes**, SHA256 `fe1a3fc1da9ecc6b047cf930888bd3d2834948fcda45b21ca739092ada63e67b`. AAPT: `tm.dafcargo.asia`, minSdk 26, targetSdk 37, Code5/versionName 0.5.0-alpha. ZIP CRC, `zipalign -c -P 16 4`, ARM64 + x86_64: 6 native ELF PT_LOAD alignment 16384 PASS.
- Code4 unsigned release (36 633 799 bytes) → Code5 (36 652 375 bytes): +18 576 bytes (~0,051%). Bu CPU/RAM/batareýa ölçegi däl.
- `codemagic.yaml` SHA256 `d06d082f375a85eca74a38c448c2d55688f5a31384f01ca389922f629ca91523`, Firestore rules SHA256 `cc838295de113f4b132b5427ad2eaaa7790ace29d35c700a550e4fc7ae0d93f1`: Code4 bilen deň.

## Hakyky enjamda galan barlaglar
- Önümçilik gol açary Codemagic-de saklanýar; cloud unsigned APK distributable signed build däl. `main` / `android-signed` we hemişelik `daf_cargo_asia` signing identity bilen Code4 üstüne gurnaň, uninstall etmäň.
- 2 hakyky telefonda Eýe/Sürüji režimi, GPS map we restart, paýlaşma consent, GPS off-da çat, foto/ses/PDF/geolokasiýa, offline + VPN switch, bildiriş, öňki SQLite maglumatlary, ululyk/dil/font/keyboard we battery/CPU/RAM. Bu enjamlar bulutda elýeterli däl, ölçegler we native ekranlaryň wizual barlagy geçirilmedi. HTML nusgasynyň barlagy native ekran barlagy däl.
- Täze backend ýa-da tölegli hyzmat ýok. Ýurtlardaky tor/Firebase/OSM elýeterliliginiň hakyky SIM/VPN synagy entek gerek.
