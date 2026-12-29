package tm.dafcargo.asia
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
import java.io.ByteArrayInputStream

class CompanyImportTest {
    private val day=LocalDate.of(2026,12,30)
    private val row="""{"fromCountry":"IR","fromCity":"Tabriz","toCountry":"TJ","toCity":"Dushanbe","cargo":"TEST ONLY","sourceLabel":"Company test","price":"1700","currency":"USD","pickupDate":"2027-01-01"}"""
    private fun payload(vararg rows:String)="""{"schema":1,"loads":[${rows.joinToString(",")}]}"""
    private fun parse(s:String)=CompanyImport.parse(s,true,day,1)
    @Test fun importAuthorized(){val r=parse(payload(row));assertEquals(1,r.size);assertEquals("1700",r[0].price);assertNull(r[0].contact)}
    @Test fun duplicateRows(){assertEquals(1,parse(payload(row,row)).size)}
    @Test fun emptyFile(){assertTrue(parse(payload()).isEmpty())}
    @Test fun onlyOwnPermission(){assertThrows(IllegalArgumentException::class.java){CompanyImport.parse(payload(row),false,day,1)}}
    @Test fun rejectExpiredBatch(){assertThrows(IllegalArgumentException::class.java){parse(payload(row,row.replace("2027-01-01","2026-12-29")))}}
    @Test fun rejectUnknownField(){assertThrows(IllegalArgumentException::class.java){parse(payload(row.replace("TEST ONLY","TEST ONLY\",\"unknown\":\"1")))}}
    @Test fun rejectNumberType(){assertThrows(IllegalArgumentException::class.java){parse(payload(row.replace("\"1700\"","1700")))}}
    @Test fun rejectTooManyRecords(){assertThrows(IllegalArgumentException::class.java){parse(payload(*Array(251){row}))}}
    @Test fun rejectMissingCurrency(){assertThrows(IllegalArgumentException::class.java){parse(payload(row.replace("\"currency\":\"USD\",","")))}}
    @Test fun rejectOversizeRead(){assertThrows(IllegalArgumentException::class.java){CompanyImport.read(ByteArrayInputStream(ByteArray(CompanyImport.MAX_BYTES+1)))}}
}
