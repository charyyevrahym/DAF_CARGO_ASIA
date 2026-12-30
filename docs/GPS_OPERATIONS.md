# DAF CARGO ASIA — GPS iş sapary (0.2.0-alpha · Code 2)

## Ulanyş

Bir APK, şol bir ýük gözlegi, iki ýerli režim. Sürüji we eýe enjamda saýlaýarlar. Režim saýlamak özbaşdak serwer ygtyýary däl.

- **Eýe:** diňe Firebase admin tarapyndan bir gezek tassyklanan eýe enjamy. 10 minutlyk bir gezeklik birleşdirme kody döredýär; sürüji şol kody öz enjamynda girizýär. Kod 128-bit random, Firestore diňe SHA-256 hash saklaýar; açyk sanaw ýa-da umumy API açary ýok.
- **Sürüji:** diňe tassyklanan owner/driver pairing, takyk GPS we görünýän bildiriş rugsady, aýratyn sapar razylygy bilen GPS işledip bilýär. Sapar başlanmanka, pause/finish/revoke edilenden soň ýa-da programma işlemezden gizlin location ýygnalmaýar. Boot-dan awtomatiki başlama ýok. OFF düwmesi we foreground bildirişinde stop elýeterli.
- Sapar döwründe Android Foreground Service. Hereketi tanamak üçin ýerli ölçeg 30 sekunt töweregi; hereketde/ýagdaý näbelli bolsa 30 sekuntda, ynamly duran bolsa 5 minutda ýazgy iberilýär; ýagdaý üýtgese goşmaça ýazgy bolup biler. Android/telefonyň GPS-i, internet, batareýa goragy sebäpli bu aralyklar kepillendirilýän SLA däl.
- Internet ýok wagty rugsatly ölçegler GPS üçin aýratyn SQLite outbox-da saklanýar, gaýtadan birikme WorkManager arkaly. Saklanan nokatlar soň iberilse eýe **ölçenen wagty** we **serwerde kabul edilen wagty** aýratyn görýär. GPS OFF/finish soň öň ýygnanan rugsatly ýazgylaryň iberilmegi mümkin (UI-de razylykda bellenýär); revoke bolsa iberilmedik koordinatlar aýrylýar.
- Tizlik hakyky GPS-den, näbelli bolsa —. Geçilen ýol GPS nokatlarynyň aralyklaryndan seresaply hasaplanýar; signal ýiten/pause döwrüniň ýoluny emeli doldurmaýar. Bu tachograph ýa-da ýol navigasiýasy däl. Duran wagty diňe ynamly GPS tassyklamasynda. Köne maglumat "live" däl, kartada soňky belli nokat hökmünde görkezilýär.
- Eýe kartany diňe öz GPS ekranynda açýar. MapLibre Native + OpenStreetMap raster tiles, attribution, adaty HTTP cache, bulk/prefetch/offline tile pack ýok. Karta elýeterli bolmasa takyk koordinat, wagt we tizlik maglumatynyň ýagdaýy aýratyn görkezilýär.

## Firebase Spark — bir gezeklik kompaniýa sazlamasy
1. [Firebase Console](https://console.firebase.google.com/) arkaly kompaniýanyň proýektini döredip, **Spark** (no billing) sakla. Firestore Standard default database aç, Anonymous Authentication-y işjeňleşdir. SMS, Google sign-in, Cloud Functions, VPS ýa-da tölegli hyzmat gerek däl. 
2. Android package `tm.dafcargo.asia` bilen app registration, JSON metadata al. Aýratyn debug test gerek bolsa `tm.dafcargo.asia.debug` registration.
3. Repozitordaky `firebase/firestore.rules` faýlyny goý; default-deny we bir eýe rugsadyndaky düzgünler. `firebase deploy --only firestore:rules` diňe kompaniýanyň hakyky Spark project-i saýlanyp, rugsatly admin tarapyndan; production deployment entek geçirilmedi.
4. Codemagic-da release üçin `DAF_FIREBASE_CONFIG_B64` environment variable — öz Firebase JSON-yň base64 görnüşi. Debug üçin aýratyn `DAF_FIREBASE_DEBUG_CONFIG_B64`. GitHub-a JSON ýa-da secret açar goşma. Firebase Android config-i build metadata bolup, howpsuzlyk UID/Auth/Rules bilen goranylýar. Metadata bolmasa GPS moduly **OFF**, ýük gözlegi işleýär. 
5. Ilkinji gurnalan release-de eýe GPS → Eýe ID-sini taýýarla. Proýektiň administratory Firestore `gpsControl/owner` document-i döredýär, `ownerUid` string hökmünde şol takyk UID-ni ýazýar. Bu login/parol däl; başga app-copy ulanyjysy owner bolup bilmez.
6. Eýe bir gezeklik kod döredýär, sürüji diňe göni öz enjamyna girizýär. Kod möhleti geçse täzesi gerek. Bir sürüji baglanandan soň täzesi diňe revoke/re-pair arkaly. Telefony üýtgedende admin eýe ID-ni ygtybarly täzeden tassyklaýar.
7. Firebase security rules bilen beýleki client UID-lere GPS okamak/list rugsady ýok. **Firebase project admin** bulut resurslaryna administratiw girişe eýe; bu E2E şifrleme däl. Kompaniýa admin ygtyýarlaryny çäklendirmeli. Map tile provider IP/viewport tile requests görüp biler; takyk GPS marker Firebase maglumatyndan lokal render edilýär.

### Spark çägi
- Firestore resmi [free quota](https://firebase.google.com/docs/firestore/quotas): 20 000 write/gün, 50 000 read/gün, 1 GiB storage; security rules dependent reads hem mukdar sarp edýär. [Firebase pricing plans](https://firebase.google.com/docs/projects/billing/firebase-pricing-plans).
- Bir awtoulag 24 sagat 30 sekuntda yzygiderli hereket etse nominal 2 880 write/gün. 5 minut stationary nominal 288/gün. Pair, transitions, retries/catch-up we rule reads goşmaça. Bu ölçelen hakyky sarp ediş däl. Quota geçse hyzmat togtap biler. Blaze geçmek awtomatiki däl we rugsatsyz edilmez.
- OpenStreetMap [tile usage policy](https://operations.osmfoundation.org/policies/tiles/): adaty görýän viewport, attribution, app-specific UA, caching, bulk/offline prefetch gadagan; free tile service SLA ýok.

## Ýurtlar: Eýran, Türkmenistan, Täjigistan
| Ýurt | Firebase | OSM tiles | Netije |
|---|---|---|---|
| Eýran | Google resmi çeşmesi käbir hyzmatlarynyň Eýranda çäklendirilýändigini aýdýar. Auth/Firestore ýerli mobil operator arkaly synag edilmedi. | Yerli SIM-den synag edilmedi. | AKTIW EDILMEZDEN ÖŇ ygtyýarlylyk we elýeterlilik tassyklanmaly. Internet ýok bolsa diňe rugsatly ýerli nokatlar, hiç bir VPN ýa-da bypass ýok. |
| Türkmenistan | Firebase-specific resmi elýeterlilik/işleýiş tassyklanmady; ýerli mobil operator test ýok. | Yerli operator test ýok. | UNKNOWN. |
| Täjigistan | Firebase-specific ýerli MNO test ýok. | Yerli MNO test ýok. | UNKNOWN. |

Resmi [Google Cloud onboarding/country restrictions](https://cloud.google.com/startup/onboarding), [Google APIs terms](https://developers.google.com/terms), [Firebase Android Play services dependency](https://firebase.google.com/docs/android/android-play-services), [Firestore regions](https://firebase.google.com/docs/firestore/locations). OONI public measurement API-de IR/TM/TJ × firestore.googleapis.com, identitytoolkit.googleapis.com we tile.openstreetmap.org 2026-09-29…12-29 aralygynda 9 gözlegiň hemmesinde 0 ölçeg tapyldy; bu elýeterlilik ýa-da blok tassyklamasy däl. Cloud host-dan üstünlikli emulator ýa-da HTTP barlagy ýerli operator ýa-da hakyky Firebase hyzmatynyň üç ýurtda işleýändiginiň subutnamasy **däl**. No region workaround.

## Kompaniýa pilot synagy (heniz hakyky telefonda geçmedi)
- Iki gol çekilen APK, takyk package/signature/version, öňki Room freight/favorites/settings data saklanyşy.
- Nädogry, möhleti geçen, ikinji sürüji kody; eýe allowlist, üçünji enjam, revoke/re-pair, eski queued generation denial.
- Sürüjiniň rugsat bermezligi, takyk GPS/notification off, explicit start, pause/resume, finish, revoke. Screen-off, force-stop, permission revoke, GPS off, process death. No hidden restart.
- Ýerli SIM boýunça Türkmenistanda/Eýranda/Täjigistanda diňe rugsatly, şertlere laýyk network test: pairing, 30s/5min update, karta, internet kesilende outbox we dikeldilende iberiş. Hakyky koordinatlary test hasabatynda şahsy açyk maglumat hökmünde çap etme.
- Ölçenen CPU/RAM/batareýa/API quota, iň bolmanda 30–60 minut hakyky driving/stationary. Device performance unverified until measured.

## Code 8 · NAVIGATOR
Karta ulaldylan native MapLibre görnüşinde, gündiz we gijeki raster görnüşi, zoom/merkezle we doly ekran. Sputnik mugt rugsatly çeşme tassyklanmansoň işjeň däl. Eýe enjamy diňe öz tassyklanan jübütliginden hakyky görlen server nokatlaryny ýerli `cargo-observed-route.db` bazasynda saklaýar; 30 gün/5000 nokat, gaýtalanmalar ýok, generation üýtgände öňki ýerli taryh arassalanýar. Ýitiren nokatlar ýa-da takyk ýol geometriýasy oýlap tapylmaýar; doly uzakdaky taryh däl. Köne GPS üçin häzirki tizlik görkezilmeýär.
