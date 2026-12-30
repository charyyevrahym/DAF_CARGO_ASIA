package tm.dafcargo.asia

import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * No external API permission, token or authenticated live result has been obtained.
 * Do not turn a link-only source into an HTTP crawler. Adding an authorized adapter
 * requires provider written approval (as applicable), official schema, request limits,
 * a terms audit, contact/storage scope and a verified entitlement.
 */
enum class ProviderAccess { LINK_ONLY, AUTHORIZED_API }
data class ProviderPolicy(val id:SourceId,val access:ProviderAccess,val reasonTk:String,val reasonRu:String,val docs:String)
object Providers {
    val policies=listOf(
        ProviderPolicy(SourceId.COM_STIL,ProviderAccess.LINK_ONLY,"Mugt web gözlegi; API ýyllyk meýilnama, açar serwerde saklanmaly.","Бесплатный веб-поиск; API по годовому плану, ключ только на сервере.","https://com-stil.com/en/api/terms"),
        ProviderPolicy(SourceId.FURGON,ProviderAccess.LINK_ONLY,"Mugt web gözlegi; açyk API tassyklanmady.","Бесплатный веб-поиск; открытый API не подтверждён.","https://furgon.pro/en/page/terms"),
        ProviderPolicy(SourceId.LARDI,ProviderAccess.LINK_ONLY,"Advanced API we resmi rugsat gerek.","Нужны Advanced API и разрешение поставщика.","https://api.lardi-trans.com/v2/docs/en/proposal-search/proposals-search-cargo.html"),
        ProviderPolicy(SourceId.ATI,ProviderAccess.LINK_ONLY,"API diňe rugsatly ýapyk tagtalar; açyk birža däl.","API только для разрешённых закрытых площадок, не публичной биржи.","https://ati.su/developers/api/loads/search/"),
        ProviderPolicy(SourceId.DELLA,ProviderAccess.LINK_ONLY,"API tassyklanmady; çäkli ýurtlar we Premium şertleri bar.","API не подтверждён; ограничения стран и условия Premium.","https://www.della-tj.com/terms/"),
        ProviderPolicy(SourceId.YUKON,ProviderAccess.LINK_ONLY,"Açyk web gözlegi; API rugsady tassyklanmady.","Открытый веб-поиск; разрешение на API не подтверждено.","https://yukon.uz/ru/terms"),
        ProviderPolicy(SourceId.TARGO,ProviderAccess.LINK_ONLY,"Merkezi Aziýa ýükleri; mugt web gözlegi. Awtomatiki maglumat ýygnamak gadagan.","Грузы Центральной Азии; бесплатный веб-поиск. Автоматический сбор запрещён.","https://targo.uz/ru/terms"),
        ProviderPolicy(SourceId.FLAGMA,ProviderAccess.LINK_ONLY,"UZ, KZ, TJ web gözlegi; käbir kontaktlar giriş talap edýär. API rugsady ýok.","Веб-поиск UZ, KZ, TJ; часть контактов требует входа. Разрешение API не подтверждено.","https://flagma.uz/ru/agreement"),
        ProviderPolicy(SourceId.ARIBERI,ProviderAccess.LINK_ONLY,"Merkezi Aziýa web katalogy; cloud barlag 403, elýeterlilik/API tassyklanmady.","Веб-каталог Центральной Азии; проверка из облака 403, доступность/API не подтверждены.","https://ariberi.com/gruzy")
    )
    fun policy(id:SourceId)=policies.single { it.id==id }
    val authorizedCount get()=policies.count{it.access==ProviderAccess.AUTHORIZED_API}
}
/** Prepared transport for a future approved provider, never constructed for LINK_ONLY.
 * No global API key, credential in URL, redirect or body logging. */
internal fun approvedTransport(provider:ProviderPolicy,baseUrl:String):Retrofit {
    check(Providers.policy(provider.id).access==ProviderAccess.AUTHORIZED_API && provider.access==ProviderAccess.AUTHORIZED_API) {"Provider permission is not enabled"}
    require(baseUrl.startsWith("https://") && safeHttpsUrl(baseUrl)!=null)
    val client=OkHttpClient.Builder().connectTimeout(15,TimeUnit.SECONDS).readTimeout(20,TimeUnit.SECONDS)
        .callTimeout(30,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()
    return Retrofit.Builder().baseUrl(baseUrl).client(client).addConverterFactory(GsonConverterFactory.create()).build()
}
