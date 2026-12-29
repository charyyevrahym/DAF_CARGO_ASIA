# DAF CARGO ASIA — GPS / Firebase

Bu bölüm bir ulag, bir sürüji we bir maşyn eýesi üçin niýetlenýär. GPS diňe sürüji öz razylygy bilen sapary açanda işjeňleşýär. Ekran öçende Android-iň rugsatly foreground location service-i we görünýän bildirişi gerek; programma özbaşdak ýa-da boot wagtynda gizlin GPS açmaýar. Sahypa diňe hakyky ölçenen koordinatlary görkezýär; ölçeg ýok bolsa `UNKNOWN`.

## Häzirki ýagdaý we çäk

- GPS bulutynyň kody Firebase Authentication (anonymous) + Cloud Firestore üçin taýýar. **Bu repository-de önümçilik Firebase proýekti, API konfigurasiýasy ýa-da credentials ýok.** Konfigurasiýasyz GPS buluda birikmez; öňki ýük gözlegi saklanar.
- Firebase anonymous authentication ulanyjynyň telefon gurnamasyna UID berýär: sürüji-eýe login/parol ýazmaly däl. UID adamyň hakyky şahsyýetini tassyklamaýar; şol sebäpli kompaniýanyň admini ýeke eýe UID-sini aýratyn kesgitleýär.
- Firebase Spark mugt görnüşinde Cloud Firestore Standard: 1 GiB saklaýyş, 50 000 document read/gün, 20 000 write/gün, 20 000 delete/gün; bir proýektdäki diňe bir database mugt kwota alýar. Hereketde 30 sekuntdan bir latest-document update — 24 sagat üznüksiz hereket bolsa nominal 2 880 write/gün. Duran wagty 5 minutdan bir — 288 write/gün. Hereket ýagdaýynyň üýtgeşmeleri, sapar gutarmagy, gaýtadan ibermek, offline maglumatlaryň köpüsi we security rules-nyň goşmaça read amallary bu sanlara goşulýar. Bu kwota meýilleşdirmesi, mugt galjakdygynyň kepilligi däl.
- Spark-dan Blaze geçirme, billing account goşma, SMS Phone Auth, Cloud Functions, tölegli Firebase hyzmatlaryny awtomatik işjeňleşdirme. Project quota dolanda baglanyşyk saklanyp bilmez; programma internet çykalgasyny ýasama görkezmeýär.
- Android Firebase BoM version `app/build.gradle.kts`-de anyk pin edilen; Auth/Firestore esasy modullary (deprecated KTX däl). Resmi iň täze BoM 35.3.0/Auth 25.0.0 Kotlin metadata 2.4.0, bu AGP Kotlin 2.2 compiler bilen gabat gelmedi; BoM34.11.0 (Auth24.0.1 metadata2.1, Firestore26.1.2 metadata1.9) pin edildi. Resmi Google dokumentasiýasyna görä bu SDK-laryň işlemegi üçin Google Play services hökmany däl. APK Google Play arkaly paýlanmaýar.
- Eýran: Google Cloud käbir hyzmatlarynyň Eýranda çäklendirilýändigini resmi taýdan görkezýär; Firebase Auth/Firestore-nyň hakyky Eýran mobil torunda işlejekdigini kepillendirmek bolmaz. Rugsat çäklendirmelerini aýlanma ýok. Türkmenistanda we Täjigistanda Firebase/OSM real tor synagy geçirilmedi, ýagdaýy UNKNOWN. Ýerli, rugsatly internet arkaly iki hakyky enjamda pilot zerur.
- Firebase maglumat merkezi: saýlanan Firestore location-a bagly; kompaniýa location privacy, sürüjiniň maglumatlaryna degişli düzgünleri we ygtybarly admin hasabyny özi tassyklamaly.

## Admin sazlamasy we önümçilik deployment

Doly ädimler: [GPS_OPERATIONS.md](GPS_OPERATIONS.md). Bu ýerde diňe howpsuzlygyň hökmany şertleri:

- Kompaniýanyň hususy Firebase Spark proýekti, Anonymous Authentication, Cloud Firestore Standard default database. Test mode açyk galdyrmaň.
- Firebase Console → Firestore Rules: bu repository-däki [firestore.rules](../firebase/firestore.rules) mazmunyny gözden geçirip Publish ediň. Bu iş awtomatiki ýerine ýetirilmedi.
- Release package `tm.dafcargo.asia` Firebase müşderi konfigurasiýasyny Codemagic-da `DAF_FIREBASE_CONFIG_B64`; aýratyn debug package `tm.dafcargo.asia.debug` üçin `DAF_FIREBASE_DEBUG_CONFIG_B64` hususy environment variable. `scripts/configure_firebase.py` package ID-ni barlaýar; config ýok bolsa GPS bulut öçük. **Admin service-account JSON däldir**; admin credentials APK-da, GitHub-da ýa loglarda bolmaly däl.
- Eýe programmada ilkinji gezek GPS owner setup açanda anonymous Firebase UID görkeziler. Kompaniýanyň ygtyýarly Firebase admini Firestore Data arkaly diňe şu dokumenti döretmeli: collection `gpsControl`, document ID `owner`, string field `ownerUid` = şol eýe telefonynyň tassyklanan UID-si. APK bu dokumenti hiç wagt ýazyp bilmez; owner UID admin tarapyndan goýulmasa pair/GPS ýok.
- Telefon ýitse/gurnama pozulsa anonymous UID üýtgäp biler. Köne baglanyşygy aýyryp, täze UID-ni **admin arkaly** tassyklap täzeden pair ediň; owner UID üýtgän ýagdaýynda köne pair/latest dokumentleri admin arassalamaly.
- GPS işlemegini iki hakyky enjamda we ýerli torlarda tassyklamanka kompaniýanyň gündelik işi üçin kepillendirilen diýip hasaplamaň.

## Maglumat howpsuzlygy

- `gpsControl/owner`: bir admin-tassyklanan owner UID; app client write/list gadagan.
- `gpsPairCodes/{sha256}`: kod plaintext däl; exact hash lookup, list/collection search gadagan, 10 minut app expiry (rules server-time boýunça max 15 min). Bir atomik commit täze driver UID-ni goýýar hem-de kody tüketýär. Bir eýe diňe bir driver slot. Ýitirilen ACK-dan soň şol bir eýýäm paired driver şol bir kody ulanyp *bar bolan* baglanyşygy tassyklap biler; başga sürüji kody ulanyp bilmez.
- `gpsPairs/{ownerUid}`: degişli owner ýa-da paired driver only read; owner jübütlik boş wagty täze kod döredip bilýär, işjeň sürüji baglanyşygyny gizlin üýtgedip bilmeýär.
- `gpsPairs/{ownerUid}/latest/location`: **client read diňe owner**. Driver diňe özüniň confirmed pair generation bilen ýazyp bilýär; owner GPS ýazyp/fake edip bilmeýär. Latest position, speed (km/h ýa null), accuracy (m ýa null), conservative measured trip distance, stoppedSince, seq/trip, measuredAtMillis, stateChangedAtMillis, server receivedAt, active and terminalReason. Cloud-da doly ýol koordinat logy saklanmaýar, diňe latest record.
- Rules: exact fields, type/range, timestamp bound (30 günlük bounded backlog; measured timestamp future max 2 min tolerated), driver UID, owner UID, pair generation, strict monotonik seq/terminal/new-trip ordering. Birmeňzeş latest sample retry idempotent. Köne trip/generation täze tripi overwrite etmeýär. Öňki offline koordinatlar revoke edilip ýok edilenden soň location-free REVOKED terminal seq>1 hem rugsatly bolup biler; täze koordinat goşmaýar. Server düzgüni GPS ölçegleriniň hakykylygyny fiziki taýdan subut edip bilmez; owner diňe sürüjiniň enjamynyň iberen hakyky GPS API measurements-a bil baglaýar.
- `gpsPairs/{ownerUid}/latest/cost`: sürüjiniň **aýratyn öz razylygy bilen paýlaşan** soňky cost ýazgysy. Öňki drafts özbaşdak buluda iberilmeýär. `id`, pair generation, optional tripId, savedAtMillis, distanceKm, consumption, fuelPrice, roadCosts, optional gross, currency, server receivedAt. Exact decimal string, positive/nonnegative amounts, supported currency; owner only read, same driver/generation only write. Birmeňzeş ID/payload retry idempotent; köne savedAt täze cost-a overwrite edip bilmez. No personal contacts, GPS coordinates, secret code or extra fields. Owner cost and GPS cache timestamps independent.
- Unpair: owner ýa-da driver baglanyşygy revoke edip bilýär; GPS/latest location **we** latest/cost dokumentleri hem pair membership şol bir atomik transaction-da aýrylýar. Driver revoke ilki ýerli cloud binding-i aýyrýar; server revoke offline bolsa tassyklanmady diýlip görkezilmeli. Old generation rows täze pair arkaly iberilmeýär.
- Sürüjiniň SQLite offline outbox-y durulygy saklaýar. Firestore Android cache memory-only; owner coordinates disk cache-da saklanmaz. GPS publish write-only server transaction ulanýar (SDK ikinji offline write queue döretmesin). Already in-flight RPC cancellation has no guaranteed rollback; server generation checks and chronological terminal writes protect the latest state. Memory cache/latest read heniz offline bolsa köne ýaly bellik edýär; eýýäm görülen koordinatlaryň ekran suratyny ýa-da fizik taýdan görülen maglumatlaryny yzyna almak mümkin däl.
- Firebase admin/IAM ygtyýarlylary backend maglumatlaryna girip bilýär; "diňe owner" düzgüni **APK client identity** barada. Kompaniýa Firebase admin gatnaşygyny berk çäklendirmeli. Firebase API-key özi access control däl; Security Rules owner UID-ni, paired driver we generation-y barlaýar. Anonymous signup abuse / quota exhaustion mümkin; user-only data rules billing/availability kepilligi däl. Production admin Auth quota usage we project security gözegçiligini geçirmeli.
- Secret code/parol/GPS loglarda çap bolmaly däl. Firebase server certificates/HTTPS default ulanylýar; paýlaşma diňe iş saparynda, görünýän notification bilen.

## Synag

Actual Firestore Local Emulator v1.21.0 (official binary), local synthetic project `demo-daf-gps`, 100/100 security-rule REST requests PASS: admin-only allowlist, owner/driver pairing, code replay, atomicity, owner-only read, third party denial, incorrect IDs/generation, fake malformed coordinates, future timestamps, sequence/replay checks, terminal/pause/resume, location-free revoke after purging offline rows, expired invitation, owner rotation, explicit cost validation/read/write permissions, decimal bounds, idempotent cost replay, old-generation cost denial and joined GPS/cost atomic cleanup. Test file [rules-emulator.mjs](../firebase/tests/rules-emulator.mjs). No production data was used.

Run with Firebase CLI in a local test-only environment:
```bash
firebase emulators:exec --only firestore --project demo-daf-gps "node firebase/tests/rules-emulator.mjs"
```
This runs localhost synthetic test identities only; do not change the test project/endpoint to a live Firebase project. The 9 Android JVM test cases under `app/src/test/java/tm/dafcargo/asia/gps/cloud` validate pairing entropy/format, GPS sample field checks and cost decimal/identity validation. Consult the release report for actual Android JVM/build/Lint status. **No production Firebase deployment, authenticated real device upload, physical Android background test or country network test yet**.

## Resmi çeşmeler

- [Firebase Spark plans](https://firebase.google.com/docs/projects/billing/firebase-pricing-plans)
- [Firestore free quota and rules limits](https://firebase.google.com/docs/firestore/quotas)
- [Firestore dependent security-rule reads](https://firebase.google.com/docs/firestore/pricing)
- [Android setup and BoM](https://firebase.google.com/docs/android/setup)
- [Anonymous Auth Android](https://firebase.google.com/docs/auth/android/anonymous-auth)
- [Google Play services dependency](https://firebase.google.com/docs/android/android-play-services)
- [Firestore rules conditions](https://firebase.google.com/docs/firestore/security/rules-conditions)
- [Atomic rules getAfter()](https://firebase.google.com/docs/firestore/manage-data/transactions)
- [Firebase local emulator](https://firebase.google.com/docs/emulator-suite/connect_firestore)
- [Firebase API key security caveats](https://firebase.google.com/support/faq)
- [Google Cloud restrictions in certain countries](https://cloud.google.com/startup/onboarding)
