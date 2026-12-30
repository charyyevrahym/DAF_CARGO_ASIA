# Code6 — Ýük gözleginiň rugsatly mümkinçilikleri (barlag kandidaty)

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
Build we regression synaglary dowam edýär; bu kandidat heniz release hökmünde tassyklanmady. Test-only fixtures önümçilikde ulanylmaýar. Hakyky telefon, VPN, SIM, API entitlement we provider live responses barlanmady.
