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
