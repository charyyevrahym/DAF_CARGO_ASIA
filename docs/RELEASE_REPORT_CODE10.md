# DAF CARGO ASIA · NAVIGATOR V5 — native Android
**0.8.1 · Code 10** | 2027-01-01

## Maksat
Öň ulanyjynyň tassyklan NAVIGATOR V5 dizaýnyna dolanmak. Esas: Code 9, `3e4503e5076c10a45270131c1d724eca9cff465d`. Code 8 ýa-da HTML nusgasy önümçilik kodunyň ýerine goýulmady; täze görnüş Kotlin/Jetpack Compose bilen ýerine ýetirildi.

- Karta: ýüzýän DAF/rol/sazlamalar paneli, Gündiz/Gije/Sputnik saýlawy, uly ekran, kompas, 2D/3D, ulaltmak/kiçeltmek, ulag setiri, tizlik, geçilen ýol, duralga, soňky GPS, ýol taryhy we çata göni geçiş. GPS ýok bolsa ulag nyşany ýa-da san oýlanyp tapylmaýar. Köne tizlik gizlenýär; goşmaça maglumat kiçi ekranda ulag setirinden açylýar.
- Çat: V5 gara-gök fon, ýeňil ýerli geometrik nagyş, compact başlyk, hakyky senä görä toparlanan habarlar, ýaşyl/gök köpürjikler, habar ýazmak setiri. Code 9-daky media, jogap, gözleg, habar tassyklamalary, nobat, pozulan habaryň gaýtalanmagynyň öňüni almak we enjam tassyklamasy saklandy.
- Hasap: ýaşyl arassa peýda karty, hakyky peýda paýy, girdeji/çykdajy düwmeleri we ýazgy kartlary. Öňki walýuta, sapar, ýangyç, üýtgetmek, JSON eksport/dikeltmek we maglumat bazasy saklandy.
- Sazlamalar: toparlanan kartlar, ulag, rol, profil, birleşme, karta/GPS, bildirişler, maglumatlar we rugsatlar. Programmanyň türkmençe dili saklandy.
- Code 9-daky GPS razylygy, Firebase/Firestore düzgünleri, SQLite shemasy we migrasiýa, SSL/TLS, VPN/tor nobaty, paket ady, Codemagic we gol çekiş sazlamalary üýtgedilmedi. Ýük gözlegi gaýtadan goşulmady. NASA GIBS Blue Marble 2004 şekili ýokary takyklykly ýa-da hakyky wagt sputnik kartasy däl.

## Şu wersiýada geçirilen synaglar
| Barlag | Netije |
| --- | --- |
| JVM unit | 90/90, 0 şowsuz, 0 goýberilen |
| Firestore ýerli emulýator (resmi 1.19.8) | GPS/birikme/çykdajy 100/100, çat 79/79 |
| Firebase konfigurasiýa Python | 6/6 |
| Gradle | Debug, Debug AndroidTest, Release we Release Lint: BUILD SUCCESSFUL, 125 task (115 ýerine ýetirildi, 10 cache) |
| Release Lint | 0 ýalňyşlyk, 18 duýduryş (Gradle/we kitaphanalaryň täze wersiýalary barada) |
| APK | Debug we Release ARM64 + x86_64, 6 ELF PT_LOAD >= 16 KB; zipalign -c -P 16 PASS; ýük gözleginiň öňki kodlary ýok |
| Android instrumentation | Synag APK ýygnaldy (täze boş GPS overview barlagy goşuldy); emulýator KVM bolmazdan TCG bilen doly açylmady, şonuň üçin işledilmedi |
| Hakyky enjam | Geçirilmedi; native ekran suratlary, iki telefon, VPN/SIM, kartanyň hakyky tile-lary, CPU/RAM/batareýa we gol çekilen täzeleniş tassyklanmady |

Release APK ýerli gol çekilmedik: 36 712 770 baýt. SHA-256 `cec8135eade676e4d285e3b86c230515cb99b71d98a274c4f3221a4f6e49be03`. Paket `tm.dafcargo.asia`, minSdk 26, targetSdk 37, Code 10. Täze gol açary döredilmedi. Önümçilik Firebase sazlanmady, täze düzgüni deploy etmedik we tölegli hyzmatlar açylmady.

## Codemagic
`navigator-v5-code10` şahasyny, `android-signed` iş tertibini we öňki `daf_cargo_asia` açaryny ulanyň. Öňki APK-ny pozmaň. Code9-da goşulan MP4 mümkinçilikleri üçin öňküsi ýaly iki enjam hem täze bolmaly we önümçiligiň Firestore düzgüni aýratyn tassyklanyp ýerleşdirilmeli. `main` we `native-premium-2026` şahalary üýtgedilmeýär.
