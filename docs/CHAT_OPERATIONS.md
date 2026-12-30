# Şahsy eýe–sürüji çaty — Code 8

Çat GPS bilen şol bir **bir gezeklik tassyklanan jübütlik** ulanýar. Režim saýlamak özbaşdak rugsat däl. Firebase Spark config ýok bolsa çat we GPS OFF; ýerli maliýe hasaby işleýär.

## Mümkinçilikler
- Tekst (UI max 2 000 nyşan).
- Ses: ulanyjy düwmä basyp, microphone runtime rug­sady bilen foreground recording. 60 sekunt we 256 KiB-den geçmeýän M4A; background gizlin kayıt ýok.
- Surat JPEG/PNG, JPEG compress mümkin; PDF we TXT own documents. Bir faýl 256 KiB maks. Nädogry MIME, path ýa-da uly faýl ret. Faýl local sandbox/SAF, diňe user-initiated viewing/save/play. Uly resminama ýa-da wideo upload ýok.
- Geolokasiýa: ulanyjy aýratyn düwmä basyp tassyklanan soňky GPS nokady, aýratyn rugsatly bir gezeklik häzirki nokat ýa-da el bilen girizilen ýer; hiç hili avtomatiki gizlin chat location.
- Ýük paýlaşmak aýryldy. Öňki habarlar taryh hökmünde saklanýar. Ýerli habar gözlegi we sitataly tekst jogaby bar (öňki Firestore schema bilen utgaşykly).
- Status: QUEUED (SQLite), SENT (serwer transaction ACK), DELIVERED (alýan enjam SQLite saklady), READ (alýan enjamda hakykatdan görünýän habar; read-intent soň retry). Read status adam hakykatdan okandygyny kepillendirmeýär.
- Offline local history/outbox. Inbox/queue exact stable IDs, bounded pages20, peer UID + generation scoping. Local cap 1 000 records we 64 MiB media; täze ýazgy sygmasa açyk duýduryş, ýalan delivered ýok.
- Foreground chat real-time snapshots, 90 sec peer presence while visible; last-seen takmyn, connection validated ≠ peer online. Background WorkManager 15 min minimum best-effort, network/doze/force-stop sebäpli gijä galyp biler. Notification sessiz, private lockscreen, habaryň mazmuny görkezilmeýär. Günüň dowamynda FCM instant push kepilligi ýok.

## Sürüjiniň howpsuzlygy
Çat GPS, tizlik, duruş we sapar ýagdaýyndan garaşsyz. Sürüjä ulag sürýän wagty telefony ulanmazlyk barada duýduryş görkezilýär. Çat diňe tassyklanan eýe–sürüji jübütliginde; microphone, surat we faýl rugsatlary aýratyn. App fonda geçende ses ýazgy/playback durýar we görünmeýän habar okaldy diýlip bellenmeýär. Bir gezeklik GPS nokady diňe açyk düwme we rugsat bilen, 25 sekunt çäkli; şondan soň saýlanan koordinaty ibermek üçin aýratyn Ugrat düwmesi gerek. Saparyň GPS paýlaşmasyny açmaýar. System GPS öçük bolsa el bilen koordinat mümkin.


## Gizlinlik
Firebase Rules only paired participants; cloud admin project resource access exists, E2E encryption claim ýok. TLS öçürilmeýär. Driver/owner pairing revoke eski generation remote reads/writes bloklaýar we app local queue/history clear; offline uzakdan revoke diňe reconnect bilen bilinýär. Old cloud docs automatic cascade delete däl, company admin retention cleanup gerek. No hidden or paid TTL. No company contacts, secret config, auth token, real GPS or actual messages in public Git.

## Näme üçin media kiçi?
[Firebase Cloud Storage](https://firebase.google.com/docs/storage/gcp-integration) Blaze plan talap edýär; rugsatsyz tölegli plana geçilmedi. Firestore [1 MiB document limit](https://firebase.google.com/docs/firestore/quotas), 1 GiB project storage, 20k writes/day, 50k reads/day free shared GPS+chat. Bounded Firestore Blob 256 KiB only, unindexed media fields. Device 64 MiB cap is local, not total server quota. Quota exhaustion on Spark service may stop, not automatically charge. FCM server send [trusted environment](https://firebase.google.com/docs/cloud-messaging/server-environment) talap edýär; shared FCM server secret APK-da ýok. Instant offline-background push is not implemented.

Company admin: Code3 bilen deň Code4 exact `firebase/firestore.rules` and `firebase/firestore.indexes.json` deploy only to verified Spark project with explicit authorization (`firebase deploy --only firestore:rules,firestore:indexes` after selecting exact project), ulanyjy Code3 production setup we tekstli çat synagyny tassyklady; active rule bytes bu gurşawdan barlanmady. See GPS_OPERATIONS.md. Regional actual connection and two-phone media/notifications not tested.
