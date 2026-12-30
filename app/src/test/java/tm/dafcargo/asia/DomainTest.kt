package tm.dafcargo.asia
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate

class DomainTest {
    private val date=LocalDate.of(2026,12,30)
    private fun input()=FreightInput("IR","Tabriz","TJ","Dushanbe","Own company freight","20",Trailer.TENT,
        "2026-12-31","2027-01-02","1800","USD","1200","Authorized contact","https://example.com/freight/123","Company",true)
    private fun freight()=input().toFreight(date,10L)
    @Test fun ownRecord(){val f=freight();assertEquals("IR",f.fromCountry);assertEquals("TJ",f.toCountry);assertEquals("1.50",f.grossPerKm()!!.toPlainString())}
    @Test fun noPermission(){assertTrue(input().copy(authorized=false).errors(date).contains("permission"))}
    @Test fun noSource(){assertTrue(input().copy(sourceLabel=" ").errors(date).contains("source"))}
    @Test fun noCountries(){assertTrue(input().copy(fromCountry="XX").errors(date).contains("country"))}
    @Test fun noRequired(){assertTrue(input().copy(cargo=" ").errors(date).contains("required"))}
    @Test fun currencyUnsupported(){assertTrue(input().copy(currency="UNKNOWN").errors(date).contains("currency"))}
    @Test fun unknownDataRemainsUnknown(){val f=input().copy(price="",tons="",distanceKm="",pickupDate="",expiresDate="").toFreight(date,1);assertNull(f.price);assertNull(f.currency);assertNull(f.tons);assertNull(f.grossPerKm());assertFalse(f.expired(date))}
    @Test fun rejectsNegative(){assertTrue(input().copy(tons="-1").errors(date).contains("number"))}
    @Test fun rejectsNanAndInf(){listOf("NaN","Infinity","1e10","1..2","0","999999999999999999999999999999").forEach{assertNull(positiveDecimal(it))}}
    @Test fun acceptsCommaDecimal(){assertEquals("1.25",positiveDecimal("1,25")!!.toPlainString())}
    @Test fun expiredPickup(){assertTrue(input().copy(pickupDate="2026-12-29").errors(date).contains("expired"))}
    @Test fun expiredDeadline(){assertTrue(input().copy(expiresDate="2026-12-29").errors(date).contains("expired"))}
    @Test fun expiryBoundary(){assertFalse(freight().expired(LocalDate.of(2026,12,31)));assertTrue(freight().expired(LocalDate.of(2027,1,1)))}
    @Test fun invalidDate(){assertNull(parseDate("2026-02-30"));assertNull(parseDate("12/30/2026"))}
    @Test fun duplicateNormalization(){assertEquals(input().toFreight(date,1).id,input().copy(fromCity=" TABRIZ ",tons="20.0",price="1800.00").toFreight(date,44).id)}
    @Test fun differentCargoNotDuplicate(){assertNotEquals(freight().id,input().copy(cargo="Other cargo").toFreight(date,1).id)}
    @Test fun reverseRoute(){val f=SearchFilter("IR","TJ","Tabriz","Dushanbe");assertEquals("TJ",f.reversed().fromCountry);assertEquals("Tabriz",f.reversed().toCity);assertEquals(f,f.reversed().reversed())}
    @Test fun filtersRoute(){assertTrue(freight().eligible(SearchFilter("IR","TJ"),date));assertFalse(freight().eligible(SearchFilter("TJ","IR"),date))}
    @Test fun filtersCityAndWeight(){assertTrue(freight().eligible(SearchFilter(fromCity="tab",maxTons="20"),date));assertFalse(freight().eligible(SearchFilter(maxTons="19.9"),date))}
    @Test fun filtersTrailer(){assertTrue(freight().eligible(SearchFilter(trailer=Trailer.TENT),date));assertFalse(freight().eligible(SearchFilter(trailer=Trailer.TANK),date))}
    @Test fun filtersDates(){assertTrue(freight().eligible(SearchFilter(pickupFrom="2026-12-31",pickupTo="2026-12-31"),date));assertFalse(freight().eligible(SearchFilter(pickupFrom="2027-01-01"),date))}
    @Test fun unknownWeightExcludedWhenCapacitySet(){val f=input().copy(tons="").toFreight(date,1);assertFalse(f.eligible(SearchFilter(maxTons="22"),date))}
    @Test fun unknownPickupExcludedWhenDateSet(){val f=input().copy(pickupDate="").toFreight(date,1);assertFalse(f.eligible(SearchFilter(pickupFrom="2026-12-30"),date))}
    @Test fun invalidFilter(){assertFalse(SearchFilter(pickupFrom="2027-01-01",pickupTo="2026-12-31").valid());assertFalse(freight().eligible(SearchFilter(maxTons="0"),date))}
    @Test fun returnLoadNoFake(){assertFalse(freight().eligible(SearchFilter("IR","TJ").reversed(),date))}
    @Test fun costCalculation(){val r=calculateCost("1200","30","1.2","100","1800")!!;assertEquals("432.00",r.fuel.toPlainString());assertEquals("532.00",r.total.toPlainString());assertEquals("1268.00",r.net!!.toPlainString());assertEquals("1.06",r.netPerKm!!.toPlainString())}
    @Test fun costNegativeNet(){val r=calculateCost("1000","40","2","200","500")!!;assertEquals("-500.00",r.net!!.toPlainString())}
    @Test fun costUnknownRevenue(){val r=calculateCost("100","30","1","0","")!!;assertNull(r.net);assertNull(r.netPerKm)}
    @Test fun costInvalid(){assertNull(calculateCost("0","30","1","0","10"));assertNull(calculateCost("10","30","1","-1","10"));assertNull(calculateCost("10","30","1","0","NaN"))}
    @Test fun urlSafety(){listOf("http://x.com","javascript:alert(1)","https://a@x.com","https://x.com:444/","file:///data","https://x.com/ bad").forEach{assertNull(safeHttpsUrl(it))};assertNotNull(safeHttpsUrl("https://x.com/load"))}
    @Test fun sourceDeepLinks(){assertTrue(SourceId.YUKON.urlFor("IR","TJ").endsWith("iran-tajikistan"));assertTrue(SourceId.YUKON.urlFor("TM","UZ").endsWith("turkmenistan-uzbekistan"));assertEquals(SourceId.YUKON.website,SourceId.YUKON.urlFor("TJ","IR"))}
    @Test fun dellaRestriction(){assertFalse(SourceId.DELLA.routeAllowed("IR","TJ"));assertFalse(SourceId.DELLA.routeAllowed("TM","AF"));assertTrue(SourceId.DELLA.routeAllowed("TM","UZ"))}
    @Test fun allProvidersFailClosed(){assertEquals(10,Providers.policies.size);assertEquals(1,Providers.authorizedCount);Providers.policies.forEach{p->try{approvedTransport(p,"https://example.com/");fail("network gate must reject")}catch(_:IllegalStateException){}}}
    @Test fun allRequestedCountries(){listOf("TM","IR","TJ","UZ","KZ","KG","AF","PK","CN","AZ","TR").forEach{assertTrue(Countries.valid(it))}}
}
