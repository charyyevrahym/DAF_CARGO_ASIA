# DAF CARGO ASIA — 0.1.0-alpha · Code 1

## Ýerine ýetirildi
Native Android Kotlin + Jetpack Compose, Room/SQLite schema 1, WorkManager, TMT/RU UI, ýerli ulag sazlamalary, kompaniýa rugsatly ýazgylary/JSON, saýlananlar, route/city/date/trailer/weight search, gaýdyş ugry, total rate/km we çykdajy hasaplamasy. Alty resmi web çeşmesi (0 live API authorization). No fake freight. No app login, subscription, VPS, Termux or Telegram.

## Hakyky build we synag
- Official Android SDK 37.0 stable, build-tools 37.0.0, JDK 21.0.13.1, Gradle 9.6.0, AGP 9.4.1.
- :app:assembleDebug PASS, :app:testDebugUnitTest 44/44 (34 domain + 10 import), no skips/failures.
- APK debug package tm.dafcargo.asia.debug, version code 1, minSDK26, compile/target37. 19,490,919 bytes. SHA256 aadcfbb889229013e411c59d333c0a8cf32d5639b941a1326f89b6ea79990d9e. ZIP CRC, zipalign -P16, debug signer v2, four native ABI ELF PT_LOAD 16KB PASS. Debug signer is **not** company distribution identity.
- Debug Lint initial combined Gradle process terminated during analysis; isolated rerun explicitly stopped at lintAnalyzeDebug to prioritize GPS Code2; no Lint pass. Release build and physical phone tests not verified for Code1. Three Room Android instrumentation tests written, device run not performed.
- Codemagic YAML validated against official schema, SDK installer preinstalled path tested. No Codemagic account available in current browser, no production keystore, no signed distribution APK. No paid services enabled.
- No live authorized provider API; browser navigation only. CPU/RAM/battery on actual phones not measured. See PROVIDER_AUDIT.md.

Code1 is the initial tested freight foundation; GPS changes are separate subsequent Code2 development.
