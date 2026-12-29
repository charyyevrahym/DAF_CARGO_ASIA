# DAF CARGO ASIA — 0.2.0-alpha · Code 2

## Ýerine ýetirildi
Code1 freight foundation `b15c142` saklandy: 6 resmi web çeşmesi, 0 rugsatly live API, ýerli JSON, favorites, driver profile, cost. Täze Native GPS owner/driver screens, consent-only Location FGS, 30s moving/5min stationary send, SQLite GPS/sapar outbox, generation-bound pairing, one admin-approved owner, Firebase Spark auth/rules, MapLibre OSM owner map, measured vs received timestamps, conservative speed/distance/stop time. No automatic tracking restart, no background location permission, no fake coordinates.

Täze NetworkMonitor uses Android system default route, VPN/Wi-Fi/cellular switching and debounced reconnect, no VPN or TLS-disable code. Cost draft SQLite, explicit driver-authorized cost share, queue IDs/dedupe, server ACK, owner-only latest. Freight Room schema1 unchanged; separate GPS and cost DB. See GPS_OPERATIONS, GPS_FIREBASE and NETWORK_RECOVERY.

## Hakyky synaglar
- SDK37.0 stable / build-tools37.0.0, JDK21.0.13.1, Gradle9.6.0, AGP9.4.1 built-in Kotlin2.2.10. Firebase BoM35.3.0 failed compiler compatibility (Auth metadata2.4); official BoM34.11.0/Auth24.0.1/Firestore26.1.2 compatible, no metadata bypass. MapLibre Native OpenGL13.8.1. ARM64 and x86_64 ABI filters, 16 KB PT_LOAD verified for upstream MapLibre AAR (not final APK packaging).
- Full actual Code2 debug and release Kotlin compile PASS.
- Actual Gradle :app:testDebugUnitTest **80/80**, 0 failures/errors/skips (34 domain +10 import +16 GPS +9 Firebase/cloud +11 network state).
- Actual official localhost Firestore emulator **100/100** permission/pair/GPS/cost regression, SHA256 rules 7c5cd5c9de9a1d83746661860e012007315ef2f626c3293d499080a5bd713c23. Synthetic identities/data only.
- 6/6 synthetic config script tests, official Codemagic JSON schema valid. Isolated MapLibre source compile, coordinate/static policy checks pass.
- 11 device instrumentation tests written (freight3 GPS5 cost3), not physically executed.
- Code2 assembly with R8 attempted twice; combined daemon disappeared and isolated retry was interrupted. **No confirmed Code2 release APK or final Lint PASS**. Release shrink disabled for reliable subsequent alpha build; Code3 integrated build validated separately. No production signing.
- Source code remains buildable Kotlin and tested as above, not proof of actual live device use. Real two-phone Firebase, physical GPS, Android17 background/permissions, VPN switch/SIM, installation/restart database migration, phone resource measurements and UI rendering not verified.

## Elýeterlilik we çäkler
Firebase project/account/keystore not configured. Code2 GPS remains OFF until company Spark settings, rules deploy, owner UID admin enrollment. Firebase/OSM actual country access UNKNOWN; Iran service restrictions official, nine exact OONI queries returned no observations. No VPN bypass, no paid features. Code1 freight still works locally and official links only. Full historical route/trip archive not implemented; latest and current trip metric only.

No Codemagic workflow executed; permanent signing identity `daf_cargo_asia` and same package ID required for production updates. Do not distribute unsigned/debug APK as company release.
