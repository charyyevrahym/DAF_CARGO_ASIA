# Code6 — Ýük gözleginiň rugsatly mümkinçilikleri

Esasy: Code5 main 19dc172. Täze wersiýa 0.6.0-alpha · Code6. ATLAS reňkleri, navigation we umumy gurluş üýtgemedi. Diňe gözlegiň zerur täze düwmeleri/filtrleri we ýük paýlaşmak goşuldy.

## Maglumat çeşmeleri: 2026-12-30
Hiç bir çeşme üçin hökman gerek bolan rugsatly production token ýa-da maglumat paýlaşmak şertnamasy ýok. Şonuň üçin programmadaky hakyky awtomatiki ýük feed-leri **0/9**. Bu bazarda ýük ýok diýmek däl. Hiç hili API satyn alynmady; scraping, açar çaklamak, login ýa-da gorag aýlamak ýok.

| Çeşme | Resmi maglumat / häzirki şert | HTTP HEAD (cloud) |
|---|---|---|
| COM-STIL | [API](https://com-stil.com/api) ýyllyk tarifde; [şertler](https://com-stil.com/api/terms) açary serwerde saklamagy, uly göwrümli ýük/kontakt eksportynyň öňüni almagy talap edýär. Mugt web gözlegi. | 200 |
| FURGON | [Resmi sahypa](https://furgon.pro/ru): TM, TJ, UZ, KZ, KG; mugt web gözlegi; API rugsady tassyklanmady. | 200 |
| ATI.SU | [Search API](https://ati.su/developers/api/loads/search/) diňe ulanyjynyň rugsatly ýapyk tagtalaryny öz içine alýar; açyk birža ýok. Bearer, take≤100, snapshot 15 min. [Mugt web we kontakt şertleri](https://help.ati.su/kak-najti-gruz4). | 200 |
| Lardi-Trans | [Cargo search API](https://api.lardi-trans.com/v2/docs/en/proposal-search/proposals-search-cargo.html) Advanced API; [HTTPS token we limit](https://api.lardi-trans.com/v2/docs/en/api/index.html). | 200 |
| DELLA | [Şertler](https://www.della-tj.com/terms/), Premium, ýurt/iş çäkleri. VPN bilen bu çäkleri aýlamaly däl. | 200 |
| YukOn | [Şertler](https://yukon.uz/agreement?lang=ru), resmi açyk API tassyklanmady. IR→TJ/TM→UZ/UZ→TM web salgylary. | 200 üçüsi |
| TARGO | [Gözleg](https://targo.uz/ru/yuk-topish) we [şertler](https://targo.uz/ru/terms), mugt web, awtomatiki ýygnamak gadagan. | 200 |
| FLAGMA | [UZ](https://flagma.uz/ru/gruzy.html), [TJ](https://flagma-tj.com/ru/gruzy.html), [KZ](https://flagma.kz/gruzy.html), [şertler](https://flagma.uz/ru/agreement). Web gözleg; käbir kontaktlar login talap edýär. API integrasiýa rugsady tassyklanmady. | 200 üçüsi |
| Ariberi | [Mugt web katalogy](https://ariberi.com/gruzy), API/rugsat tassyklanmady. | 403; brauzer we ýurt elýeterliligi näbelli |

HTTP HEAD barlagy 12/13 salgy üçin 200; Ariberi 403. Bu diňe web salgysynyň jogaby; hakyky ýük sanyna, kontakta, rugsatly API ýa-da ýurt/VPN elýeterliligine subutnama däl. API-limiti öňki auditde, takyk şertnama bolmasa awtomatiki sorag ýok. Tölegli açar APK-da ýerleşdirilmedi. Native API-ni açmak üçin provider tarapyndan rugsat, scope, auth, field/price unit, limit/Retry-After, cache/contact şertleri, server zerur bolsa autorizasiýa we production read-only synagy gerek.

## Açyk çeşme taslamalary we maglumatlar
- [Fleetbase](https://github.com/fleetbase/fleetbase) öňki auditde AGPL; öz infrastrukturasyna gönükdirilen. Ýük biržalarynyň söwda maglumatlaryna rugsat bermeýär.
- [digital-freight-matching](https://github.com/John-Jepsen/digital-freight-matching) README MIT, geospatial matching, dedupe, load matching arhitekturasy. Täze agyr Rails/Kafka serweri goşulmady, kod göçürilmedi.
- [Karrio](https://github.com/karrioapi/karrio) multi-carrier shipping/label API platformasy; Merkezi Aziýa road freight load board feed däl.
- [freight-exchange-system](https://github.com/akraskovski/freight-exchange-system) öz backend marketplace/auth ulgamy; third-party live inventory ýok. License doly auditi bolmazdan kod alynmady.
- [GeoNames official export](https://www.geonames.org/export/) we [cities15000](https://download.geonames.org/export/dump/cities15000.zip), CC BY 4.0, 2026-12-30 snapshot. 11 ýurt, 3 804 şäher; attribution app filterinde we NOTICE.txt-de. Bu şäher geografiýasy, ýük maglumatlary däl. Script bilen taýýarlanyldy (ID, lat/lon, saýlanan aliases, gzip). 11 ýurduň belli şäheri we ähli koordinatlar Python arkaly barlandy, gaýtadan taýýarlanan asset bytes deň. Näbelli/iki manyly şäherler ýalan koordinata eýe bolmaýar.

## Code6 goşundylar
- Täze web girişleri: TARGO, FLAGMA, Ariberi. 9 web link; ähli provider fail-closed, 0 authorized API.
- Ýerli ygtyýarly ýazgylar üçin minimum baha, şol bir walýuta, kontakt bar/ýok. Nämälim baha/kontakt filtrde laýyk diýlip hasaplanmaýar.
- Öňki foreground GPS single-fix helper-i ulanyp, diňe sürüji režiminde düwmä basylanda bir gezek GPS; täze fon tracking ýa-da tor geocoding ýok. Radius 1–500 km, göni aralyk şäher merkezine, GPS maglumaty 90 sekunt ulanylýar, köne bolsa täzeden basmaly. App fonda/başga sahypada GPS request ýatyrylýar. GPS OFF ýagdaýynda aýratyn razylan GPS fix mümkin; iş saparyny başlatmaýar, eýe bilen awtomatiki paýlaşmaýar. Diňe ýerli ýazgylar, road distance däl.
- Ýük details-den çatda paýlaşmak: diňe tassyklanan iki enjam we ulanyjynyň ugrat düwmesi; ýüküň möhleti barlanýar, kontakty/koordinaty awtomatiki paýlaşmaýar. Öňki chat rules, receipts/outbox saklanýar.
- Öňki gaýdyş ugry, ýerli JSON/import dedupe/expiry, km başyna girdeji we net cost kalkulýatory, route notifications saklanýar. GPS/baha/kontakt filtrleri ýerli diňe ekranda; route notification-a täzeden schema goşulmady. API internet polling ýok, täze background iş ýok. Hakyky ýük maglumatlary ýok wagty demo ýük döredilmeýär.
- Firebase Spark, Room/SQLite schema, package ID, permission manifest, GPS/karta/chat backend, sign/Codemagic öňküligine.

## Netije / synag
- Android Kotlin Debug/Release: PASS; 127/127 JVM regression, 8 suite, 0 failure/error/skip (Code5 116 + 11 täze). Synthetic fixtures diňe tests-de.
- Official Firestore emulator v1.21.0: 100 GPS/cost + 76 chat = **176/176**; Python Firebase configuration 6/6. Rules üýtgemedi, production Firebase-e ýazylmady.
- Garaşsyz Kotlin actual city asset lookup: 11 ýurt/şäher PASS, 4 logic assertions PASS. Python: 3804 koordinat range, 11 belli şäher, gzip byte reproducibility PASS.
- Ilkinji APK packaging auditi .gz giňeltmesiniň Android mergeAssets tarapyndan aýrylýandygyny tapdy. Native asset reader .tsv bilen düzedildi; `scripts/check_geonames_apk.py` final actual APK-da 11 asset we attribution-yň içerki bytes deňligini barlady.
- Ilkinji build: 38m58s, 76 tasks. Düzedişden soň `:app:testDebugUnitTest :app:assembleRelease :app:lintRelease :app:lintDebug`: **BUILD SUCCESSFUL**, 7m37s, 84 task (26 executed, 58 up-to-date). Full Release/Debug Lint ikisinde 0 errors, 19 warnings, 1 hint.
- Final unsigned release APK **36 929 983 bytes**, SHA256 `1534a99648082b8d8a32356f751112968d80d75b2c45c17d526aa01859eb6267`. AAPT package tm.dafcargo.asia, versionName 0.6.0-alpha, versionCode6, min26 / target37. ZIP CRC, `zipalign -c -P 16 4`, 6 native ELF ARM64+x86_64 PT_LOAD>=16384 PASS.
- Code5 36 652 375 → Code6 36 929 983 bytes (+277 608; ~0,76%, offline city assets). CPU/RAM/batareýa telefon ölçegi däl.
- Codemagic SHA256 d06d082f375a85eca74a38c448c2d55688f5a31384f01ca389922f629ca91523; Firebase rules SHA256 cc838295de113f4b132b5427ad2eaaa7790ace29d35c700a550e4fc7ae0d93f1. Code5 bilen deň.
- Hakyky telefon/instrumentation, kompaniýa signing install, VPN/SIM, API entitlement we provider live responses barlanmady. Hakyky bazar maglumatlaryny görkezmek heniz mümkün däl: diňe web links we rugsatly ýerli import. Hakyky iki telefonda GPS near, chat share, signed upgrade synagy gerek.
- Rahym rugsady bilen FURGON-a resmi mugt read-only API/rugsat soragy iberildi. Jogap gelýänçä LINK_ONLY; täjirçilik borjy ýa-da töleg ýok.
- Codemagic: main / android-signed, öňki gol açary bilen Code5 üstüne gurnaň, uninstall etmäň.
