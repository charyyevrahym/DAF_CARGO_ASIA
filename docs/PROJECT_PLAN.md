# PRIVATE EDITION — NAVIGATOR

Code 8 maksady: ýük gözlegi däl; diňe bir ulag, eýesi we sürüji. Ýük gözleginiň öňki meýilnamasy Git taryhynda saklanýar.

## Saklanýan düzgünler
- Native Android: Kotlin/Compose, MapLibre + OpenStreetMap; Firebase Spark, SQLite, WorkManager.
- Ulag eýesi şol bir tassyklanan sürüjini görýär. GPS diňe sürüjiniň iş saparyndaky açyk razylygy bilen; görünýän foreground bildiriş hökmany.
- Karta diňe hakyky koordinat bar bolsa görkezilýär. Köne maglumat häzirki diýip görkezilmeýär. Ýol taryhy diňe eýe enjamynda görülen server-tassyklanan nusgalardan, boşluklar doldurylmaýar.
- Çat GPS-den garaşsyz, öňki 256 KiB media/60 sek ses çäkleri saklanýar. Wideo/Blaze/FCM goşulmaýar.
- Hasap: girdeji, kategoriýaly çykdajy, arassa peýda, döwürler, walýutalar aýratyn, ýerli JSON eksport. Öňki çykdajy hasaby we rugsatly paýlaşma aýratyn saklanýar.
- Sazlamalar ýokarky menýuda, aşaky menýu diňe Karta / Çat / Hasap.
- Ýük bazasy pozulmaýar; gözleg, feed, bildiriş we import UI runtime-dan aýrylýar.
- Firebase security rules, signing identity, applicationId we old DB schema üýtgemeýär.

## Tassyklamanyň çäkleri
Ýerli/emulator synagy hakyky iki telefon GPS/media/notifications, ýurtlar/VPN ýa-da batareýa netijesine deň däl. Doly uzakdaky ýol taryhy, ledger sinhronlaşmasy, rugsatly mugt sputnik çeşmesi we wideo aýratyn taslama/tassyklama talap edýär.
