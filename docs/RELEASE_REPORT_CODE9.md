# DAF CARGO ASIA · Native Premium 2026

**Wersiýa 0.8.0 · Code 9**
Esas hökmünde GitHub-daky `b6e0922` wersiýasy alyndy.

## Üýtgeşmeler

- Android programmasynyň özünde Material 3 we ulgamyň Roboto şrifti ulanylýar. Nawigasiýada Karta, Çat we Hasap bar. Sazlamalar ýokarky burçda ýerleşýär. Öňki dil saýlawyna garamazdan, programmanyň ýazgylary türkmençe görkezilýär. Daşarky kartadaky ýer atlaryny we Android ulgamynyň penjirelerini öz üpjün edijileri dolandyrýar.
- Ýük gözleginiň kodlary, üpjün edijileriň salgylary, synag çeşmeleri we GeoNames arhiwleri aýryldy. Öňki maglumatlary saklamak üçin Room gurluşy we köne işler üçin ýatyryş kody galdy. Öňki ýük habarlary taryhda okalýar.
- Karta diňe rugsatly nokatda ulag nyşanyny görkezýär. GPS ölçeginiň möhleti, tor tassyklamasy we maglumat çeşmesi barlanýar. Aşaky panelde ölçeg wagty, tizlik, duralga we geçilen ýol görkezilýär. 3D kamera burçuny üýtgedýär. Sputnik görnüşi NASA Blue Marble şekilini ulanýar.
- Çatyň habarlary, nobaty, serwer tassyklamalary we enjam baglanyşygy saklandy. Söhbet penjiresi GPS hyzmatyna ýazylmaýar. Ses tolkunlary mikrofonyň ölçeglerinden çykarylýar. MP4 çägi 256 KiB. Habar şu enjamdan pozulsa, gaýtadan sinhronlaşanda peýda bolmazlygy üçin açary saklanýar.
- Hasapda ýazgylary üýtgetmek, birnäçe aýy öz içine alýan sapary saýlamak, ýangyjy litrde we pulda görkezmek, sürüjä berlen puly çykdajy hökmünde ýazmak, öňki we täze JSON nusgalaryny dikeltmek mümkin. Walýutalar aýratyn jemlenýär. Ätiýaçlyk nusga diňe maliýe depderini öz içine alýar.
- Eýesi we sürüjisi üçin ýerli at we surat, iň soňky tassyklanan enjamyň gysgaldylan belgisi, GPS, tor we VPN ýagdaýy, bildirişler we rugsatlar sazlamalara goşuldy.
- Enjam esasy toruny üýtgedende ýa-da şol bir tor belgisi bilen täze marşrut alnanda nobatlar täzeden barlanýar. IP we SIM maglumatlary bazada saklanmaýar. Gaýtalanýan çat işi azaldyldy.

## Firebase barlagy

Google Cloud CLI-niň resmi emulýator paketinden alnan Firestore emulýatorynda aýratyn ýerli synag taslamalary ulanyldy. GPS, birikme we çykdajy düzgüni boýunça 100 synag, çat düzgüni boýunça 79 synag geçdi. Firebase sazlamasy boýunça 6 Python synagy geçdi. Önümçilik maglumatlary ulanylmady we düzgünler ýerleşdirilmedi.

## Gol çekilen APK

Codemagic ulgamynda `native-premium-2026` şahasyny we `android-signed` iş tertibini saýlamaly. Öňki `daf_cargo_asia` açarynyň salgysy, paket ady we `firebase_config` topary saklandy. Täze açar döredilmedi. APK-daky gol, deňleşdirme, ARM64 we x86_64 kitaphanalary hem-de ýük gözleginiň aýrylandygy awtomatiki barlanýar.

Önümçilikde wideo ibermek üçin iki enjam hem täzelenmeli we täze Firestore düzgünleri tassyklanan taslamada ýerleşdirilmeli. Öňki düzgünler wideony ret edýär. Täze wersiýa goşundynyň ret edilmegini birikmäniň ýatyrylmagy hökmünde kabul etmezden öň, serwerden birikmäni gaýtadan barlaýar.

## Soňky ýygnama we hil barlagy

| Barlag | Netije |
| --- | --- |
| JVM unit synaglary | 90 geçdi, 0 şowsuz, 0 goýberilen |
| Firestore emulýatory | 179 geçdi, şol sanda GPS we birikme boýunça 100, çat boýunça 79 |
| Firebase sazlamasy | 6 geçdi |
| Release Lint | 0 ýalňyşlyk, 0 duýduryş |
| Debug, AndroidTest we Release APK | Ýygnaldy |
| APK-daky kitaphanalar we ýük gözlegi | Iki nusgada hem ARM64 we x86_64 bar. Öňki gözleg modullary we GeoNames arhiwleri tapylmady |
| 16 KB deňleşdirme | Iki APK üçin hem geçdi |
| Gol | Debug goly v2 barlagyndan geçdi. Ýerli Release gol çekilmedik |

Paket ady `tm.dafcargo.asia`, wersiýa kody `9`, iň pes Android API 26, maksat API 37. Synag üçin `tm.dafcargo.asia.debug` aýratyn paketdir. Ol telefondaky esasy programmanyň maglumatlaryny ulanmaýar. Ýerli Release APK-nyň SHA-256 barlag jemi `5010b4abde2e2ae4d62d9e3c7b03128975a34439046d3f9a54692fcd0b84db07`. Codemagic-de kompaniýanyň Firebase sazlamasy goşulyp gol çekilende bu jem üýtgär.

Android-iň awtomatik ätiýaçlyk nusgasyna we enjamdan enjama göçürmesine degişli çäklendirmeler köne we täze Android wersiýalary üçin aýratyn görkezildi. Ulanyjynyň öz islegi bilen alýan maliýe nusgasy saklandy. Birikme we razylyk baradaky üýtgeşmeler öňküsi ýaly diske ýazylýar.

## Enjamda goşmaça barlanmaly ýerler

- Iki hakyky enjamda öňki gol bilen täzelenmegi, Firebase arkaly birikmegi, ses we media alyşmagy, tassyklamalary hem-de habarnamalary barlamaly.
- Fiziki SIM çalşygynda, Wi-Fi bilen mobil toruň arasynda we VPN açylanda nobatlaryň dikeldilmegini synap görmeli.
- Hakyky ýolda GPS ölçegleriniň ýygylygyny, markeriň ugruny we kartanyň daşarky çeşmelerden ýüklenmegini barlamaly. Uzak saparda batareýa, CPU, RAM we internet sarp edilişi ölçenmedi.
- Synagda kompaniýanyň maglumatlary, önümçilik Firebase taslamasy we gol açary ulanylmady. Tölegli hyzmat açylmady. Codemagic-de ýygnama başlatylmady.

## Android synaglarynyň netijesi

Android 9, API 28, x86_64, 540 × 1080 emulýatorda 22 aýratyn synagyň soňky netijesi üstünlikli boldy. Enjam tizlendirmesi bolmansoň programma üpjünçiligi arkaly emulýasiýa ulanyldy. Şonuň üçin bu enjamyň açylyş wagtlary hakyky telefonda öndürijiligi görkezmeýär.

- Birinji toplumda 21 synagdan 18-si geçdi. Üç synagda Android 9-daky `SQLiteOpenHelper` obýektini `AutoCloseable` görnüşine geçirmek mümkin bolmady. Synag kömekçisi bazany `finally` arkaly ýapar ýaly düzedildi. Şondan soň öňki maliýe ýazgylaryny saklamak, depderi täzelemek we dikeltmek hem-de GPS taryhyny gaýtalanmalardan goramak boýunça üç synag aýratynlykda täzeden geçirildi. Üçüsi hem geçdi.
- Karta, Çat, Hasap we Sazlamalar boýunça aýratyn ekran synagy geçdi. Ilkinji synanyşykda boş kadr alnandy. Synaga boş kadry barlamak we täzeden surata almak goşuldy. Soňky dört PNG emulýatordan alnyp, gözden geçirildi.
- MapLibre görnüşiniň açylmagy, programma arakesmeden gaýdanda kartanyň dikeldilmegi, eýe we sürüji saýlawy, ulagyň sazlama penjiresi, öňki Room tablisalary, çat nobaty, ýerli media, okalyş bellikleri, pozulan habaryň gaýdyp gelmezligi, GPS razylygynyň ýatyrylmagy we täze birikmäniň köne nobatdan goralmagy barlandy.
- Ekran suratlary Firebase sazlanmadyk debug paketindendir. Çat baglanyşygyň ýokdugyny görkezýär. Hasap depderi boş. Emulýatorda ulagyň ýeri, hereketi ýa-da habarlary emeli maglumat bilen doldurylmady.

## Kartanyň göni barlagy

Programma emulýatorda aýratyn açylanda ýerli Natural Earth serhetleri göründi. Ulag maglumat paneli açyldy. Ýakynlaşdyrma we 3D düwmeleri masştaby hem-de kameranyň burçuny üýtgetdi. MapLibre SwiftShader bilen açylanda bir gezek `std::bad_alloc` ýazgysy çykdy. Programma işlemegini dowam etdirdi. Bu ýat meselesiniň sebäbi doly anyklanmady.

Emulýator `tile.openstreetmap.org` salgysyny DNS arkaly tapmady. Karta ýüklenmedik bölekler barada habar berdi we täzeden ýüklemek düwmesini görkezdi. Şonuň üçin köçe derejesindäki karta, sputnik şekilleriniň elýeterliligi we ulagyň ugrunyň hakyky GPS bilen üýtgeýşi tassyklanmady. Gündiz we gije görnüşleriniň daşarky çeşmesini hem-de NASA GIBS gatlagyny internetli enjamda barlamaly.

## GitHub we goýberiş

Täze kod `native-premium-2026` şahasyna geçirildi. `main` üýtgedilmedi. Ýerli synaglarda düzedilen SQLite kömekçisi we surat almak barlagy diňe synag paketine degişlidir. Önümçilik maglumatlaryny göçürmek ýa-da täze gol açaryny döretmek zerurlygy ýok. Öňki goluň täze APK bilen gabat gelýändigini Codemagic ýygnamasyndan soň barlamaly.
