package tm.dafcargo.asia

import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Test
import org.junit.Assert.*
import java.io.StringReader
import java.time.Instant

class BijackFeedTest {
    private val now=Instant.parse("2026-12-30T18:00:00Z")
    // Deliberately synthetic and test-only. No fixture or fake offer shipped in APK.
    private val item="""{"public_id":"customer:999999","origin":"اصفهان","destination":"دوشنبه","goods":"بارهای عمومی","loader":"کفی","announced_at":"2026-12-30T15:00:00+03:30","cargo_url":"https://bijack.ir/loadboard/customer-cargo/999999/"}"""
    private fun payload(vararg rows:String)="""{"jsonrpc":"2.0","id":2,"result":{"structuredContent":{"total":${rows.size},"items":[${rows.joinToString(",")}]}}}"""
    private fun parsed(vararg rows:String)=parseBijackSearch(JsonParser.parseString(payload(*rows)).asJsonObject,now)
    @Test fun routeCountryQuery(){
        assertEquals("تاجیکستان",bijackQuery(SearchFilter("IR","TJ"))?.destination)
        assertEquals("ترکمنستان",bijackQuery(SearchFilter("TM","IR"))?.origin)
        assertNull(bijackQuery(SearchFilter("TM","UZ")))
        assertNull(bijackQuery(SearchFilter("IR","")))
    }
    @Test fun unknownCommercialFieldsNotMatched(){
        assertTrue(bijackUnsupportedFilters(SearchFilter("IR","TJ",maxTons="20"),LocalOfferFilter(),false))
        assertTrue(bijackUnsupportedFilters(SearchFilter("IR","TJ"),LocalOfferFilter("20"),false))
        assertTrue(bijackUnsupportedFilters(SearchFilter("IR","TJ"),LocalOfferFilter(requireContact=true),false))
        assertTrue(bijackUnsupportedFilters(SearchFilter("IR","TJ"),LocalOfferFilter(),true))
        assertFalse(bijackUnsupportedFilters(SearchFilter("IR","TJ"),LocalOfferFilter(),false))
    }
    @Test fun validResultsAndIdDedupe(){
        val r=parsed(item,item)
        assertEquals(1,r.size);assertEquals("customer:999999",r[0].id);assertEquals(Trailer.FLATBED,bijackTrailer(r[0].loader))
    }
    @Test fun malformedUrlFailsClosed(){
        try{parsed(item.replace("https://bijack.ir","https://example.com"));fail("must reject")}
        catch(e:BijackFailure){assertEquals("SCHEMA",e.code)}
    }
    @Test fun wrongIdUrlFailsClosed(){
        try{parsed(item.replace("customer-cargo/999999/","customer-cargo/999998/"));fail("must reject")}
        catch(e:BijackFailure){assertEquals("SCHEMA",e.code)}
    }
    @Test fun futureAnnouncementFailsClosed(){
        try{parsed(item.replace("2026-12-30T15:00:00+03:30","2027-01-01T15:00:00+03:30"));fail("must reject")}
        catch(e:BijackFailure){assertEquals("SCHEMA",e.code)}
    }
    @Test fun emptyIsNotSchemaFailure(){assertTrue(parsed().isEmpty())}
    @Test fun countryAndCityFiltersStrict(){
        val r=parsed(item).single()
        val indices=mapOf("IR" to CityIndex.read(StringReader("1\t32\t51\tاصفهان|Isfahan\n")),"TJ" to CityIndex.read(StringReader("2\t38\t68\tدوشنبه|Dushanbe\n")))
        assertTrue(bijackMatches(r,SearchFilter("IR","TJ",fromCity="Isfahan",toCity="Dushanbe",trailer=Trailer.FLATBED),indices))
        assertFalse(bijackMatches(r,SearchFilter("IR","TJ",trailer=Trailer.TENT),indices))
        assertFalse(bijackMatches(r,SearchFilter("IR","TM"),indices))
        assertFalse(bijackMatches(r,SearchFilter("IR","TJ",fromCity="Unknown"),indices))
        assertFalse(bijackMatches(r,SearchFilter("IR","TJ"),indices+("TM" to indices.getValue("TJ"))))
    }
    @Test fun persianAliasNormalization(){val i=CityIndex.read(StringReader("1\t32\t51\tاشنويه|اشنويۀ\n"));assertNotNull(i.find("اشنویه"))}
    @Test fun throttleAndRetryAfter(){
        var time=100L;val gate=BijackRateGate{time};gate.acquire()
        try{gate.acquire();fail("rate")}catch(e:BijackFailure){assertEquals(30L,e.waitSeconds)}
        gate.retryAfter(100);time+=30001
        try{gate.acquire();fail("retry after")}catch(e:BijackFailure){assertEquals("RATE",e.code)}
        time+=70000;gate.acquire()
    }
    @Test fun actualProtocolHandshakeAndReadOnlyTool()=runBlocking{
        MockWebServer().use{server->
            server.enqueue(MockResponse().setBody("""{"jsonrpc":"2.0","id":1,"result":{"protocolVersion":"2025-06-18"}}""").addHeader("Content-Type","application/json").addHeader("Mcp-Session-Id","test-session"))
            server.enqueue(MockResponse().setResponseCode(202))
            server.enqueue(MockResponse().setBody(payload()).addHeader("Content-Type","application/json"))
            val client=BijackClient(server.url("/mcp").toString(),OkHttpClient(),BijackRateGate())
            assertTrue(client.search(BijackQuery(destination="تاجیکستان")).isEmpty())
            val init=server.takeRequest();val note=server.takeRequest();val call=server.takeRequest()
            assertTrue(init.body.readUtf8().contains("initialize"))
            assertEquals("test-session",note.getHeader("Mcp-Session-Id"))
            assertEquals("2025-06-18",call.getHeader("MCP-Protocol-Version"))
            assertNull(call.getHeader("Authorization"))
            val args=JsonParser.parseString(call.body.readUtf8()).asJsonObject.getAsJsonObject("params")
            assertEquals("search_cargos",args.get("name").asString)
            assertEquals(20,args.getAsJsonObject("arguments").get("limit").asInt)
            assertEquals(3,server.requestCount)
        }
    }
    @Test fun response429NoRetry()=runBlocking{
        MockWebServer().use{server->
            server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After","60"))
            val c=BijackClient(server.url("/mcp").toString(),OkHttpClient(),BijackRateGate())
            try{c.search(BijackQuery(destination="تاجیکستان"));fail("429")}catch(e:BijackFailure){assertEquals("RATE",e.code);assertEquals(60L,e.waitSeconds)}
            assertEquals(1,server.requestCount)
        }
    }
}
