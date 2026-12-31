package tm.dafcargo.asia.cost
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
class PrivateLedgerTest{
    @Test fun parseAmounts(){
        assertEquals("10.25",ledgerAmount("10,25")!!.toPlainString())
        listOf("0","-2","1e5","NaN","4.555","9999999999999","").forEach{assertNull(ledgerAmount(it))}
    }
    @Test fun periodsAndCurrencies(){
        val rows=listOf(
            LedgerEntry("a",LedgerCategory.TRIP_INCOME,"6200".toBigDecimal(),"USD",LocalDate.parse("2026-12-05"),""),
            LedgerEntry("b",LedgerCategory.FUEL,"2450".toBigDecimal(),"USD",LocalDate.parse("2026-12-06"),""),
            LedgerEntry("c",LedgerCategory.ROAD,"1300".toBigDecimal(),"USD",LocalDate.parse("2026-12-06"),""),
            LedgerEntry("d",LedgerCategory.OTHER_INCOME,"50".toBigDecimal(),"EUR",LocalDate.parse("2026-12-06"),""),
            LedgerEntry("e",LedgerCategory.OTHER_INCOME,"1900".toBigDecimal(),"USD",LocalDate.parse("2026-11-06"),""))
        val d=LocalDate.parse("2026-12-15")
        val t=ledgerTotals(ledgerPeriod(rows,"USD",d,false))
        assertEquals("2450",t.net.toPlainString());assertEquals("39.5",t.margin!!.toPlainString())
        assertEquals("4350",ledgerTotals(ledgerPeriod(rows,"USD",d,true)).net.toPlainString())
        assertEquals("50",ledgerTotals(ledgerPeriod(rows,"EUR",d,false)).net.toPlainString())
    }
    @Test fun tripsCrossMonthsWithoutMixingCurrencies(){
        val a=LedgerEntry("a",LedgerCategory.TRIP_INCOME,100.toBigDecimal(),"TMT",LocalDate.of(2026,1,30),"","TK-1")
        val b=a.copy(id="b",category=LedgerCategory.DRIVER,amount=25.toBigDecimal(),date=a.date.plusMonths(1))
        val rows=listOf(a,b,a.copy(currency="USD"),a.copy(trip="TK-2"))
        assertEquals(75.toBigDecimal(),ledgerTotals(tripReport(rows,"TMT","TK-1")).net)
    }
    @Test fun noIncomeAndNegativeProfit(){
        val t=LedgerTotals("0".toBigDecimal(),"5".toBigDecimal())
        assertNull(t.margin);assertEquals("-5",t.net.toPlainString())
    }
}
