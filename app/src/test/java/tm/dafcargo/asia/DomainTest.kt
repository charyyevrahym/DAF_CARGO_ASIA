package tm.dafcargo.asia
import org.junit.Test
import org.junit.Assert.*
class DomainTest {
    @Test fun rejectsNanAndInf(){listOf("NaN","Infinity","1e10","1..2","0","999999999999999999999999999999").forEach{assertNull(positiveDecimal(it))}}
    @Test fun acceptsCommaDecimal(){assertEquals("1.25",positiveDecimal("1,25")!!.toPlainString())}
    @Test fun costCalculation(){val r=calculateCost("1200","30","1.2","100","1800")!!;assertEquals("432.00",r.fuel.toPlainString());assertEquals("532.00",r.total.toPlainString());assertEquals("1268.00",r.net!!.toPlainString());assertEquals("1.06",r.netPerKm!!.toPlainString())}
    @Test fun costNegativeNet(){val r=calculateCost("1000","40","2","200","500")!!;assertEquals("-500.00",r.net!!.toPlainString())}
    @Test fun costUnknownRevenue(){val r=calculateCost("100","30","1","0","")!!;assertNull(r.net);assertNull(r.netPerKm)}
    @Test fun costInvalid(){assertNull(calculateCost("0","30","1","0","10"));assertNull(calculateCost("10","30","1","-1","10"));assertNull(calculateCost("10","30","1","0","NaN"))}
}
