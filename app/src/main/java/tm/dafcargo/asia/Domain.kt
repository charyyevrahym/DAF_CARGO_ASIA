package tm.dafcargo.asia

import java.math.BigDecimal
import java.math.RoundingMode

enum class Trailer { ANY, TENT, REEFER, FLATBED, CONTAINER, TANK, LOWBED, OTHER }
val currencies=listOf("USD","EUR","TMT","IRR","TJS","UZS","KZT","KGS","AFN","PKR","CNY","AZN","TRY","RUB","BYN","AED")
fun positiveDecimal(s:String?):BigDecimal?=try { s?.trim()?.replace(',','.')?.takeIf { it.length<=24 && it.matches(Regex("[0-9]+(\\.[0-9]+)?")) }?.toBigDecimal()?.takeIf { it.signum()>0 && it<=BigDecimal("1000000000000") } }catch(_:Exception){null}
fun nonnegativeDecimal(s:String?):BigDecimal?=try { s?.trim()?.replace(',','.')?.takeIf { it.length<=24 && it.matches(Regex("[0-9]+(\\.[0-9]+)?")) }?.toBigDecimal()?.takeIf { it.signum()>=0 && it<=BigDecimal("1000000000000") } }catch(_:Exception){null}

data class CostResult(val fuel:BigDecimal,val road:BigDecimal,val total:BigDecimal,val gross:BigDecimal?,val net:BigDecimal?,val netPerKm:BigDecimal?)
fun calculateCost(distance:String,consumption:String,fuelPrice:String,road:String,gross:String):CostResult? {
    val km=positiveDecimal(distance)?:return null
    val liters=positiveDecimal(consumption)?:return null
    val unit=nonnegativeDecimal(fuelPrice)?:return null
    val toll=nonnegativeDecimal(road)?:return null
    val revenue=if(gross.isBlank()) null else nonnegativeDecimal(gross)?:return null
    val fuel=km.multiply(liters).multiply(unit).divide(BigDecimal(100),2,RoundingMode.HALF_UP)
    val total=fuel+toll
    val net=revenue?.minus(total)
    return CostResult(fuel,toll,total,revenue,net,net?.divide(km,2,RoundingMode.HALF_UP))
}
