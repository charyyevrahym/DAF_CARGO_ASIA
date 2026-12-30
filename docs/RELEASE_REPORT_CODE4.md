# DAF CARGO ASIA — 0.4.0-alpha · Code 4

## Başlangyç we saklanan zatlar

Code3 `71e0aa9` esas hökmünde alyndy. Rahym Code3-de hakyky telefonda Firebase, eýe–sürüji jübütligi, GPS alyş-çalşygy we tekstli çaty synagdan geçirip üstünlikli bolandygyny habar berdi. Bu Code4-iň telefon synagy däl.

`tm.dafcargo.asia`, minSdk26 / targetSdk37, Firebase Spark, bir gezeklik jübütlik, SQLite schema, Firebase Rules/indexler, Codemagic-daky `firebase_config` group, `android-signed` we `daf_cargo_asia` signing reference üýtgemedi. Şol bir açar bilen gol çekilen APK öňkiniň üstüne gurnalanda maglumatlar saklanýar. Uninstall etmäň. Hiç hili täze tölegli hyzmat, credential ýa-da Firebase deployment ýok.

## Anyklanan kemçilikler we düzedişler

- **Karta:** Code3 `textureMode(true)` saýlap, soň `setRenderingRefreshMode(WHEN_DIRTY)` çagyrýardy. MapLibre Native Android 13.8.1-iň [source](https://github.com/maplibre/maplibre-native/blob/android-v13.8.1/platform/android/MapLibreAndroid/src/main/java/org/maplibre/android/maps/renderer/textureview/TextureViewMapRenderer.java) we Maven-den alnan hakyky AAR class-yň javap bytecode-y bu funksiýanyň hökmany RuntimeException zyňýandygyny görkezdi. Constructor try/catch-da kesilýärdi; karta view hiç açylmaýardy. Şol nädogry çagyryş aýryldy; TextureView öz render thread-i bilen işleýär, 30 fps çägi saklanýar. Karta kontrolleri täzeden döredilse AndroidView hem täzelenýär, 25 sekuntda render bolmasa duýduryş we gaýtadan açmak düwmesi; koordinat we attribution kesilmez ýaly UI beýikligi düzedildi. Hakyky umumy OSM tile (0/0/0) TLS HTTP 200, image/png, 256×256 aldy. Bu cloud synagy, sürüjiniň koordinaty däldir. Hakyky telefonda render we ýurtlardaky tor elýeterliligi entek tassyklanmady.
- **Çat:** sürüjiniň tizlik/duruş/işjeň GPS/parked confirmation bloklary aýryldy. GPS OFF ýagdaýynda hem tassyklanan iki enjamda çat elýeterli. Driving warning TM/RU saklandy. Foreground, pair we permission goraglary saklandy; fonda ses ýazgy/playback durýar. Read intent diňe görünýän habar. Faýl saýlaýjy app-y wagtlaýyn pause edeninde draft ýok edilmän, pair generation üýtgände arassalanýar.
- **Geolokasiýa:** elde koordinat, consentli soňky sapar nokady ýa-da aýratyn düwme bilen bir gezeklik häzirki GPS fix. Maksimum 25 sekunt; diňe fresh, non-mock, ygtybarly nokat. [AndroidX LocationManagerCompat](https://developer.android.com/reference/androidx/core/location/LocationManagerCompat#getCurrentLocation(android.location.LocationManager,java.lang.String,android.os.CancellationSignal,java.util.concurrent.Executor,androidx.core.util.Consumer)). Hiç hili awtomatiki iberiş/gizlin tracking ýok. Ugrat düwmesi aýratyn; telefon GPS öçük bolsa el bilen girizmek mümkin.
- **GPS:** ölçenen tizlik ileri tutulýar; tizlik ýok bolsa ygtybarly iki nokatdan ortaça tizlik diňe ölçelen displacement/time boýunça hasaplanýar. Ownuk ädimler anchor bilen jemlenýär, aralykda gap/jump/jitter goragy saklanýar. Duruş wagty monotonic elapsedRealtime bilen hasaplanýar, wall-clock forward jump ony ulaltmaýar. Uzaklyk takmyn, odometr däl. 30 sekunt hereket/5 minut tassyklanan duruşdaky upload cadence we açyk consent üýtgemeýär.
- **Tor/bildiriş:** chat listener VPN/WiFi/mobil default-network revision bilen täzeden birikýär; aýratyn reconnect job köne retry backoff-dan çykmaga synanyşýar, şol bir mutex we immutable DB/Firestore ID dedupe saklanýar. App foreground gaýdanda çat sync işi meýilleşdirilýär. Bildirişe basylanda öňden açyk Activity hem çaty açýar. Öçürilen notification channel habar gowşurdy diýlip bellenmeýär. Ýörite VPS/FCM server/Blaze ýok; closed-app WorkManager 15min minimum best-effort, gijigip biler.
- **Resurslar:** GPS status bildirişi diňe ýagdaý üýtgände; owner listener/time tick fonda durýar; çat timer diňe geolokasiýa dialogynda; SQLite receipt scan-larda media BLOB çekilmeýär, pending barlagy SELECT 1, birmeňzeş receipt gaýtadan ýazylmaýar. Täze agyr fonda loop ýok. Öňki 3 sekuntlyk çat timer nominal 1 200 tick/sagat; täze görnüşde geolokasiýa dialogy ýapyk bolsa 0, dialog açyk bolsa 240 tick/sagat (nazary). 50 sany 256 KiB attachment notification scan-da iň köp 12,5 MiB BLOB okalyşynyň öňüni alyp bilýär (nazary çäk; hakyky ulanylyş däl). Hakyky telefon CPU/RAM/batareýa/API azalmagy ölçelmedi.
- **UI:** garaňky status/navigation bar üçin explicit dark SystemBarStyle (ak icon), edge-to-edge inset saklandy. Code4 sahypa wersiýasy täzelendi.

## Synag
- Ýerli JUnit: 116/116, Kotlin 2.3.21 compiler bilen garaşsyz JVM barlagy (107 actual source unit tests + FirebaseGpsCloud-dan üýtgemedik validation helper definitions çykarylyp 9 test). Bu AGP/Android build däl.
- Firestore official local emulator v1.21.0: 100 GPS/cost + 76 chat = **176/176**, hakyky rule bytes; synthetic test identities, production däl.
- Firebase config Python: 6/6.
- MapLibre binary bytecode root-cause barlagy, OSM HTTPS public generic tile 200, Kotlin bilen ChatLocation actual Android API classpath compile geçirildi.
- Device smoke: täze MapView constructor, SQLite media/metadata roundtrip testleri ýazyldy; hakyky Android enjamy bolmansoň instrumentation ýerine ýetirilmedi.
- Android Gradle build/Lint: Barlag dowam edýär; jemleýji netije aşakda täzelener.

## Telefon üçin Code4 pilot
1. Codemagic `main` / `android-signed`, öňki gol açary; APK-ny Code3 üstüne gurnaň. Eýe/sürüji jübütligini aýyrmaň.
2. Owner GPS kartasy, OSM attribution, last timestamp, retry; driver GPS OFF-da tekst, surat, 60s-den gysga ses, 256 KiB-den kiçi PDF, geolokasiýa. GPS-enjam rugsady gerek bolsa açyk rugsat beriň.
3. Ulag duranda system VPN on/off, WiFi/mobil, offline text/attachment nobaty, internet geleninde bir sapar gowuşmagy/READ status, bildiriş basylanda çat.
4. Ýolda sürüji telefon ulanmasyn. Eýe ekranynda 30s hereket/5min duruş, distance/stop time barlagy; 15–30min screen-off we bateriýa ölçegi. GPS stop bolanda paýlaşma OFF. Ulag hereketinde telefona seretmek gerek däl.
5. Hakyky şahsy location/hatlar/client resminamalar GitHub-a ugradylmaly däl. Code4 production VPN, media, map, battery, country synagy diňe tamamlanan ýagdaýynda PASS diýlip bellener.
