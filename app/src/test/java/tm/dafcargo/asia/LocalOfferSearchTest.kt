package tm.dafcargo.asia
import org.junit.Test
import org.junit.Assert.*
import java.io.StringReader
import java.time.LocalDate

class LocalOfferSearchTest {
    private val date=LocalDate.of(2026,12,30)
    private fun record(price:String="1000",currency:String="USD",contact:String="Authorized")=FreightInput(
        fromCountry="TM",fromCity="Ashgabat",toCountry="UZ",toCity="Tashkent",cargo="Test only",
        price=price,currency=currency,contact=contact,sourceLabel="Synthetic regression",authorized=true).toFreight(date,1)
    @Test fun distanceIdentityAndKnownDegree(){
        assertEquals(0.0,GeoPoint(0.0,0.0).kmTo(GeoPoint(0.0,0.0))!!,0.001)
        assertEquals(111.195,GeoPoint(0.0,0.0).kmTo(GeoPoint(0.0,1.0))!!,0.01)
    }
    @Test fun rejectsInvalidCoordinates(){assertNull(GeoPoint(Double.NaN,0.0).kmTo(GeoPoint(0.0,0.0)));assertFalse(GeoPoint(91.0,0.0).valid())}
    @Test fun dateLine(){assertEquals(222.39,GeoPoint(0.0,179.0).kmTo(GeoPoint(0.0,-179.0))!!,0.1)}
    @Test fun aliasLookup(){val i=CityIndex.read(StringReader("1\t37.0\t58.0\tAşgabat|Ashgabat|Ашхабад\n"));assertEquals(GeoPoint(37.0,58.0),i.find("  ASHGABAT "));assertNotNull(i.find("Ашхабад"));assertNotNull(i.find("Asgabat"));assertNull(i.find("Ash"))}
    @Test fun ambiguousCityFailsClosed(){val i=CityIndex.read(StringReader("1\t1\t2\tSame|First\n2\t3\t4\tSame|Second\n1\t1\t2\tSame\n"));assertNull(i.find("same"));assertNotNull(i.find("first"))}
    @Test fun invalidRowsIgnored(){val i=CityIndex.read(StringReader("1\tNaN\t2\tBad\n2\t90\t181\tBad2\n"));assertNull(i.find("Bad"));assertNull(i.find("Bad2"))}
    @Test fun pointExpiry(){val n=NearPickup(GeoPoint(0.0,0.0),90,200);assertTrue(n.valid(100));assertFalse(n.valid(200));assertFalse(n.valid(80))}
    @Test fun filterPriceUsesExactCurrency(){val f=LocalOfferFilter("900","USD",true);assertTrue(f.accepts(record()));assertFalse(f.accepts(record("899")));assertFalse(f.accepts(record(currency="EUR")));assertFalse(f.accepts(record(price="")));assertFalse(f.accepts(record(contact="")))}
    @Test fun invalidPriceDoesNotPass(){assertFalse(LocalOfferFilter("NaN").accepts(record()));assertFalse(LocalOfferFilter("0").accepts(record()))}
    @Test fun defaultDoesNotInventContact(){assertTrue(LocalOfferFilter().accepts(record(price="",contact="")))}
    @Test fun webOnlyCountries(){assertEquals("https://flagma.kz/gruzy.html",SourceId.FLAGMA.urlFor("KZ","TM"));assertEquals("https://flagma-tj.com/ru/gruzy.html",SourceId.FLAGMA.urlFor("TJ","IR"));assertEquals(1,Providers.authorizedCount)}
}
