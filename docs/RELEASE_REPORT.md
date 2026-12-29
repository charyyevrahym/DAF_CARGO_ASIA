# DAF CARGO ASIA — 0.3.0-alpha · Code 3

**Maksat:** bir DAF maşyny, bir eýe, bir sürüji; kompaniýanyň içerki sideload APK-sy. Google Play, VPS, Termux, Telegram, app login/paid subscription ýok. Türkmençe/rusça native Kotlin + Jetpack Compose.

## Ýerine ýetirildi
1. Code1 freight foundation (`b15c142`): Aziýa ýurtlary, city/date/trailer/weight search filters, return route, favorites, company-owned JSON import, source attribution, route cost calculator. Alty resmi web çeşmesi, 0 verified authorized live API (no fake listing), source restrictions documented.
2. Code2 GPS/reconnect/cost (`2312abe`): owner/driver screens, admin-approved single owner anonymous UID, 128-bit one-time code (10min), server rules generation scope, explicit trip GPS ON/pause/resume/finish/revoke; visible foreground notification, no hidden tracking/autostart; Android native GPS, moving/unknown 30s / verified stopped 5min upload target, SQLite offline FIFO and safe dedupe, actual measured/received timestamps, conservative speed/distance/stop time. Owner MapLibre/OpenStreetMap. System network callback handles Wi-Fi/cellular/VPN changes without routing or TLS override. Local cost draft, explicit driver-authorized cost share, owner-only latest. Freight Room schema1 preserved; GPS/cost separate SQLite.
3. Code3 private chat: only exact paired owner/driver generation, text/voice (60s+256 KiB cap)/JPEG-PNG/PDF-TXT (256 KiB) and explicit location, authorized freight summary. Native dark UI and 5 tabs, favorites still accessible from search. SQLite messages/outbox, stable document IDs, server ACK, recipient local persist delivered, safely visible read-intent durable retry, peer last-seen and real network status. Best-effort background WorkManager notifications, secret lockscreen content, no FCM credentials, no unsafe automatic media playback/share.
4. Transport and storage: no shared secret in public source/APK; Firebase config supplied by company separately. Same package release `tm.dafcargo.asia`, min26, compile/target37, versionCode3. Existing freight and GPS/cost DB data unchanged in schema, chat separate; signing continuity required. No destructive migration fallback.

## Bäş repository auditi
- Fleetbase `d2f72df`, Navigator `063956d`: AGPL-3.0. Reviewed source architecture, tracking, request queue, order/route and chat receipt/mic lifecycle. No upstream source copied, no React Native/FleetOps/Redis/Laravel server or paid background SDK. Do not copy auto-on-boot/auto-online tracking incompatible with driver's consent.
- Traccar `8145a97`, old client `190ad19`, old manager `187f8fc`: Apache-2.0. Reviewed server position/motion/stop/trip reports, buffer ACK, Android location and SQLite queue/connectivity, manager permission/WebView/notification. Old Android repos retired; no Traccar server/obsolete client imported. 
- Concrete minimal lessons applied: measured vs received timestamps and no inferred stop on gaps, conservative local movement/distance + FIFO durable server-ACK, generation-bound security, native system network callback; Code3 driver chat gate blocks loss of reliable GPS even when last stationary sample remains, durable read-intent retries after reconnect. No upstream tests executed; source inspection and DAF-specific tests are distinct. See REFERENCE_FLEETBASE.md and REFERENCE_TRACCAR.md for pinned source and license citations.
- Full historical GPS route/trip archive not implemented; current trip distance/latest location only. No raw location archive or heavy report module.

## Synag subutnamalary
- Code1 :assembleDebug 19,490,919 bytes, 44/44 JVM, debug signer/ZIP/16KB checked; Code1 Lint/production not verified. See RELEASE_REPORT_CODE1.md.
- Code2 debug/release Kotlin compile, 80/80 Gradle JVM, 100/100 Firestore local emulator; Code2 release R8 attempts interrupted, not passed. See RELEASE_REPORT_CODE2.md.
- Code3 combined actual Firestore emulator (strict merged rules SHA256 `cc838295de113f4b132b5427ad2eaaa7790ace29d35c700a550e4fc7ae0d93f1`) **176/176**: GPS/cost original suite 100/100, chat suite 76/76; exact same merged rule bytes, synthetic localhost identities/data. No production.
- Independent Kotlin compile of actual driver/map and chat source; chat local JVM 20/20, cloud JVM 11/11. 6/6 synthetic config script tests; official Codemagic YAML schema valid. Code3 full main debug AND release Kotlin compile PASS.
- 15 Android instrumentation tests written: freight3, GPS5, cost3, chat4. No physical device run.
- Android SDK37.0 stable, build-tools37.0.0, JDK21.0.13.1, Gradle9.6.0, AGP9.4.1/Kotlin2.2.10. Firebase BoM34.11.0 (Auth24.0.1/Firestore26.1.2) chosen after modern BoM35.3.0 metadata2.4 incompatibility; no metadata check bypass. MapLibre Native OpenGL13.8.1. 64-bit ARM64 and x86_64 only. Release shrink disabled after host R8 interruptions, no Lint suppression.

## Hakyky ulanylyş çäkleri
- 0/6 live freight API authorization; official links and locally authorized company records work in code. Third-party sites may require their own account/plan. No paid plans bought. Actual real freight feed needs provider permission.
- Firebase Spark project, deployed production rules/indexes, company Android metadata and one owner allowlist need actual admin setup; no Firebase production connections or real two-phone GPS/chat/cost messages were tested. Unconfigured app GPS/chat OFF; freight/local cost works. 
- Firebase Storage requires Blaze; no paid/cloud storage added. 256 KiB message attachment cap, 1 GiB shared project storage and Spark read/write quotas; local chat 1000 records/64 MiB cap. FCM trusted server required, so background best-effort WorkManager minimum15min not instant closed-app push. Admin can access cloud resources; not E2E encryption.
- Regional Iran Google services may be restricted; TM/TJ Firebase/OSM actual access unverified; 9 OONI exact-domain searches zero observations not evidence of availability or blocking. No VPN bypass, TLS unmodified.
- Actual phone GPS accuracy, screen-off, force-stop, background restrictions, two-phone media exchange, VPN/SIM switching, battery/CPU/RAM/API consumption and native rendering not measured. No guarantees claimed.
- Codemagic service account not signed into this browser; no existing permanent company signing key verified. Configure `daf_cargo_asia` once securely and retain signer; `android-signed` + Firebase metadata variable per GPS_OPERATIONS. No production signed APK or install verified.

## Code3 integrated Gradle tests
- :app:testDebugUnitTest **111/111**, actual XML: Domain34 + CompanyImport10 + GpsModel16 + GpsCloud9 + ConnectionState11 + ChatLocal20 + ChatPolicy11, errors/failures/skips 0.
- Code3 actual debug/release Kotlin compile passed. Normal release D8 packaging in progress; at this source checkpoint, no confirmed release APK or final full Lint result. Final build proof will be recorded separately. No production signing.
