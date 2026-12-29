# Çeşmeleriň resmi auditi — 2026-12-29 UTC

Barlag: resmi çeşmeleriň dokumentasiýasy, şertleri we açyk sahypalary. Hiç bir tokene, ygtyýarly hasaba, tölegli plana ýa-da company feed-e giriş alynmady. Hakyky authenticated API synagy geçirilmedi. Indiki maglumatlary provider şertleri üýtgese täzeden barlamaly.

| Çeşme | Mugt / tölegli | API / ygtyýar | Täzeleniş | V1 |
|---|---|---|---|---|
| COM-STIL | Mugt web gözlegi; hasapda çäkli contact views we 10 route abunasy. API ýyllyk €72 plan, 2 bonus aý görkezilen. | Bearer key, freight.read; açar hökmany serwerde. Öz katalogy / başga hyzmat üçin eksport we gaýtadan paýlamak gadagan. | Real-time diýlip görkezilýär; takyk SLA tassyklanmady. API: 120 read/min, 5000/day, 3000 rows/day. | LINK_ONLY |
| FURGON | Mugt web gözlegi; sahypa $10/20 we $30/unlimited posting planlaryny görkezýär, checkout KZT/üýtgäp biler. | Açyk API tassyklanmady. Rugsatsyz maglumat çykarmak gadagan. | Takyk ýygylyk we SLA näbelli. | LINK_ONLY |
| Lardi-Trans | Web hyzmatynyň öz düzgünleri; cargo search API Advanced API Access tölegli paket. Takyk häzirki baha tassyklanmady. | Token + degişli paid entitlement + şertlere laýyk resmi rugsat. Programmatic collection/integration/written consent çäklendirmeleri. | API rate company: 60/min, 1800/hour, 21600/day; Advanced 120/min, 3600/hour, 43200/day. Bular täzeleniş SLA däl. | LINK_ONLY |
| ATI.SU | Registrasiýa bilen web ýük gözlegi mugt, takmynan 30% contact/rate mugt; ýapyk tagtalara çakylyk mugt bolup biler. | Bearer; diňe rugsatly ýapyk tagtalar, **açyk ýük biržasy API-de ýok**. Integrator approval/client_id. Contact awtomatiki ýygnamak gadagan. | 10 request/s kontakt; pagination snapshot 15 minut. Hakyky täzeleniş SLA ýok. | LINK_ONLY |
| DELLA | Free vehicle posting; doly freight search / contact Premium €29/month-den başlaýar. | Açyk API ýok/ tassyklanmady. Robot/scraping/mirroring gadagan. Eýran, Owganystan, Belarus, Russiýa we beýleki çäklendirilen ýurtlarda ýaşaýan/iş alyp barýan ulanyjylara rugsat ýok. | Real-time we 20k+ täze ýük/gün marketing, API SLA däl. | LINK_ONLY, çäklendirilen ugurlar blok |
| YukOn Logistics | Açyk gözleg; premium aýratynlyklary bolup biler, takyk baha tassyklanmady. | Açyk API tassyklanmady, mass collection/copying without permission gadagan. Açyk Telegram bildirişlerinden habar toplap biler; programma Telegram talap etmeýär. | Provider yzygiderli täzeleýändigini we köne bildirişleri aýyrýandygyny aýdýar; sanly interval ýok. | LINK_ONLY |

## Resmi links and source contracts

### COM-STIL
- [Cargo](https://com-stil.com/en/cargo), [API docs](https://com-stil.com/api/docs?lang=en), [API terms](https://com-stil.com/en/api/terms), [pricing](https://com-stil.com/en/services-prices).
- Future server-only, provider consent: GET https://com-stil.com/api/v1/loads, Bearer freight.read, at least one route/updated_after/posted_within, limit≤50 offset≤1000, active only; contact endpoint user-initiated + freight.contacts. 429 Retry-After.
- [Official indexed historical IR–TJ cargo page](https://com-stil.com/en/cargo?page=420) contained Tabriz→Dushanbe; index is not evidence that listing currently exists. TM and IR routes appear on [road transport page](https://com-stil.com/en/mezhdunarodnyie-avtoperevozki). No confirmed live availability.

### FURGON
- [Official site](https://furgon.pro/en/), [cargo search](https://furgon.pro/poisk-gruza), [terms](https://furgon.pro/en/page/terms). KZ, UZ, KG, TJ, TM explicit. IR coverage unverified.

### Lardi-Trans
- [Search](https://api.lardi-trans.com/v2/docs/en/proposal-search/proposals-search-cargo.html), [auth/limits](https://api.lardi-trans.com/v2/docs/en/api/index.html), [agreement §7.2–7.3](https://help.lardi-trans.com/ru/user_agreement.html), [cargo schema](https://api.lardi-trans.com/v2/docs/en/structures/proposals/proposal-read-cargo-view.html).
- Future, only if provider explicitly authorizes personal device use/storage: POST https://api.lardi-trans.com/v2/proposals/search/cargo?language=ru, raw Authorization token, JSON filter.directionFrom.directionRows[].countrySign, directionTo, onlyActual, options.pageNumber/pageSize. Response content+paginator.
- Epoch ms dates; distanceLine meters; mass tons; multi-point stops; payment currency and unit (km ID2, tonne ID4). Never equate unknown unit to total. No automatic contacts/cache.
- [Filter](https://api.lardi-trans.com/v2/docs/en/structures/proposals/proposal-cargo-filter.html), [payment](https://api.lardi-trans.com/v2/docs/en/structures/proposals/proposal-payment.html), [units](https://api.lardi-trans.com/v2/docs/en/references/payment-units.html).

### ATI.SU
- [Search API](https://ati.su/developers/api/loads/search/), [authorization](https://ati.su/developers/auth/auth/), [rules](https://ati.su/developers/documentation/rules/), [agreement](https://ati.su/policies/agreement/), [free search help](https://help.ati.su/kak-najti-gruz4).
- Future only authorized closed board: GET https://api.ati.su/gw/search_loads/integration/v1/loads/search/by-boards, repeated board_ids, updated_since ISO offset, skip/take≤100 max skip+take 10000. 15min pagination snapshot. Bearer + approved integrator-specific User-Agent. Closed boards do not supply public exchange. [Geo dictionary](https://ati.su/developers/api/dictionaries/geo/) needed for city/country IDs. Contact IDs not phone numbers, automated recording prohibited.

### DELLA
- [Official search](https://della.eu/en/search), [carrier premium](https://della.eu/en/carriers), [terms](https://www.della-tj.com/terms/), [TJ portal](https://www.della.tj/). Respect jurisdiction rules; route-based checks are conservative and user must also comply with personal/business restrictions. No automated access/mirroring. No route workaround.

### YukOn
- [Search](https://yukon.uz/ru/search/load), [route directory](https://yukon.uz/ru/loads), [terms](https://yukon.uz/ru/terms), [agreement](https://yukon.uz/ru/agreement).
- Verified official routes: [IR→TJ](https://yukon.uz/ru/search/load/iran-tajikistan), [TM→UZ](https://yukon.uz/ru/search/load/turkmenistan-uzbekistan), [UZ→TM](https://yukon.uz/ru/search/load/uzbekistan-turkmenistan). Route directory also covers KZ/KG/CN and TM. No live freight list verified. Official links only.

## Netije
Native APK **0/6 authorized live integrations**; 6 official browser entries. No provider keys or personal contacts collected. Absence of authorized feed is not zero market freight. No subscriptions purchased. User may independently use permitted native route alerts such as COM-STIL's free site subscriptions. App's only local notification concerns authorized local additions, not live third-party offers. Future automation requires written/provider authorization, clear permissible caching, exact entitlements and real authenticated tests.
