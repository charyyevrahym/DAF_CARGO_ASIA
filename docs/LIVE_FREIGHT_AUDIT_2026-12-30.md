# DAF CARGO ASIA — resmi hakyky ýük feed-i (2026-12-30)
Code6 5fe67a5 esas. Dizaýn, GPS, Firebase, chat, SQLite, signing we beýleki funksiýalar üýtgemedi. Diňe resmi Bijack native MCP gözlegi goşulýar (0.6.1-alpha / Code7 — APK upgrade üçin versionCode+1).

## Aýratynlykda gaýtadan barlanan çeşmeler
| Çeşme | Integrasiýa, eksport / çäklendirme |
|---|---|
| FURGON | [Free web](https://furgon.pro/en) bäş Merkezi Aziýa ýurdy. 30 Dec resmi mugt read-only API rugsat haty iberildi; şol gün bu barlag başlanda jogap ýok. |
| COM-STIL | [Resmi JSON API](https://com-stil.com/api) ýyllyk tarif ýa-da aýratyn hyzmatdaşlyk. [Şertler](https://com-stil.com/api/terms) serwer-side key, mass eksport/gaýtadan paýlaşma çägi. Sitemap XML ýük feed däl. Web route abunasy bar, native export rugsat däl. |
| ATI.SU | [JSON search](https://ati.su/developers/api/loads/search/) diňe kontakt rugsatly ýapyk board-lar; açyk birža ýok. Token gerek. Test demo real däl. |
| Lardi-Trans | [Cargo search](https://api.lardi-trans.com/v2/docs/en/proposal-search/proposals-search-cargo.html) Advanced API, token we degişli rugsat. Mugt ýük feed-i tassyklanmady. |
| DELLA | [Şertler](https://www.della-tj.com/terms/), käbir ýurt/iş alyp baryş çäklendirmeleri, Premium. Açyk rugsatly RSS/XML/JSON feed tassyklanmady. VPN bilen gorag aýlanylmady. |
| YukOn | [Resmi maglumat](https://yukon.uz/ru/about), Telegram-dan jemlenen açyk web ýükleri. [Ulanyş şertleri](https://yukon.uz/agreement?lang=ru). Native API/RSS/eksport rugsady tassyklanmady. |
| TARGO | [Ýük gözlegi](https://targo.uz/ru/yuk-topish), [şertler](https://targo.uz/ru/terms) awtomatiki ýygnamagy gadagan edýär. Web-only. |
| FLAGMA | [UZ](https://flagma.uz/ru/gruzy.html), [TJ](https://flagma-tj.com/en/cargoes.html), [KZ](https://flagma.kz/gruzy.html). Resmi email ugur newsletter/print; native RSS/JSON/XML eksport rugsady tassyklanmady. Kontaktlar käwagt giriş talap edýär. |
| Ariberi | **Täze tapyndy:** [resmi MCP Registry](https://registry.modelcontextprotocol.io/v0/servers?search=com.ariberi%2Ffreight) com.ariberi/freight at bilen read-only ýük gözlegi hödürleýär. Endpoint https://ariberi.com/mcp standart initialize synagynda HTTP403, Cloudflare challenge. Gorag aýlanylmady; hakyky MCP maglumat alynmady. |
| Cargonda (alternatiwa) | [Mugt official REST JSON API](https://cargonda.com/en/api), [OpenAPI](https://cargonda.com/api/v1/openapi.json); TM/TJ/UZ/KZ/KG 52 ýurt sanawynda, IR ýok. Kompaniýanyň öz read-only key-i gerek; [şertler](https://cargonda.com/en/uvjeti) diňe ygtyýarly kompaniýa we dogry maglumatlar. GET /exchange/freights?fromCountry=TM&limit=1 HTTP401 Missing API key. Kompaniýa registrasiýasy/real key ýok, live inventory tassyklanmady. Töleg/registrasiýa edilmedi. |
| Bijack | **Resmi mugt public read-only MCP.** [Dokumentasiýa](https://bijack.ir/mcp/) her Streamable HTTP goldaýan programma, auth/key gerek däl; customer active public data, private contact/account maglumat ýok. [M2M developer portal](https://bijack.ir/developers/) başga, gurama açary we serwer talap edýär; ol ulanylmady. |

Açyk resmi RSS/XML/JSON ýük eksportyny beýleki çeşmelerde tapyp tassyklap bilmedik. XML sitemap, JSON OpenAPI, web sahypadaky sanlar we demo real feed däl. Rugsatsyz scraping, gorag aýlamak, parol/token çaklamak, tölegli satyn alma ýok.

## Bijack: hakyky maglumat subutnamasy
Official endpoint https://mcp.bijack.ir/mcp, transport HTTPS JSON-RPC Streamable HTTP, protocol 2025-06-18. Initialize HTTP200, server Bijack Public Loadboard MCP 0.5.0; initialized 202; tools/list 200. search_cargos resmi input fields origin,destination,goods,loader,query,announced_since_hours we limit≤20. Provider shared IP limiti 30 HTTP/min; concurrency 10.
2026-12-30 hakyky HTTP200 public search:
- destination تاجیکستان (TJ): 5 ýazgy, Kotlin parser/geolocation filtering 5 IR→TJ.
- destination ترکمنستان (TM): 5 ýazgy, Kotlin parser 5 IR→TM.
- origin ترکمنستان (TM): 3 ýazgy, Kotlin parser 3 TM→IR.
- Kotlin **asyl OkHttp client** bilen cloud göni live request (host-yň rugsatly proxy we system CA truststore): 3 aýratyn ugur: IR→TM 20 alnan/15 match, TM→IR 3/3, IR→TJ 20/13. Üçüsi PASS. Ilkinji host TLS/network probe NETWORK, system CA bilen dogry tassyklanan TLS ulanylanda üstünlik. Android TLS standard saklanýar, hiç hili insecure TLS ýok.
- Birleşdirilen origin Iran country we destination query synagynda zero; şonuň üçin daşary ýurt ady boýunça bir dar query + local exact city/country match. Ýurt barada provider raw field ýok; GeoNames index-de diňe ýeke ýurt bilen gabat gelýän şäherler kabul edilýär. Näbelli şäher ýa-da iki manyly alias ret edilýär.
- Hakyky mysallar: [Oşnawiýe → Duşenbe](https://bijack.ir/loadboard/customer-cargo/73966/), [Yspyhan → Aşgabat](https://bijack.ir/loadboard/customer-cargo/73327/), [Aşgabat → Tebes](https://bijack.ir/loadboard/customer-cargo/71774/). Ýerleşdirilen wagtdaky public listing, häzir hem boş bolmagy kepil däl; ulanyjy asyl sahypada tassyklar.

## Native integration çägi
Existing SOURCES ekran: täze Bijack çeşmesi 1 public API / 10 çeşme. IR ↔ TM/TJ/UZ/KZ/KG/AF/PK/AZ/TR. Diňe ulanyjy düwmä basanda; 3 MCP requests, bir gözleg 30s cooldown, 429 Retry-After, TLS default, no redirects, no retry, bounded 256 KiB and 20 rows. StructuredContent strict parsing, id-url match, dedupe, timestamp, no stale fake data. Results RAM-da 2 minut, background/navigation-de aýrylýar. SQLite, Firebase, GPS location, chat backend ulanylmaýar we maglumat başga çeşmä ugradylmaýar. Public contacts, weight/price/pickup-date ýok; asyl resmi sahypa arkaly elýeterliligini ulanyjy barlaýar. Bu filtre degişli maglumat ýok bolsa gözleg bloklanýar (ýalan match ýok); trailer we şäherler barlanýar. Hakyky bazarda gaýdyş ugruny sorap bolýar. Raw source data GitHub/APK içine göçürilmedi; test fixtures diňe tests-de.

## Synag
Kotlin actual-response parser: 13/13 focused live response results matched; asyl network live search 20/13. Android compile/build/Lint dowam edýär; bu kod entek native release hökmünde tassyklanmady. Hakyky telefon VPN/region test geçirilmedi.
