package tm.dafcargo.asia.network

enum class LinkKind { NONE, WIFI, MOBILE, VPN, OTHER }
data class LinkReading(val networkHandle:Long?,val kind:LinkKind,val hasInternet:Boolean,val validated:Boolean,
                       val metered:Boolean,val estimatedDownKbps:Int?,val vpn:Boolean,val routeFingerprint:Int=0)
data class ConnectionState(val reading:LinkReading=LinkReading(null,LinkKind.NONE,false,false,true,null,false),
                           val revision:Long=0) {
    val connected get()=reading.networkHandle!=null && reading.hasInternet
    val needsServiceVerification get()=connected && !reading.validated
    fun update(next:LinkReading):ConnectionState {
        val changed=reading.networkHandle!=next.networkHandle || reading.kind!=next.kind ||
            reading.hasInternet!=next.hasInternet || reading.validated!=next.validated || reading.vpn!=next.vpn ||
            reading.routeFingerprint!=next.routeFingerprint
        // Ignore bandwidth estimate churn; only meaningful connection changes re-trigger synchronization.
        return ConnectionState(next,if(changed)revision+1 else revision)
    }
    fun shouldReconnect(previous:ConnectionState)=connected && revision!=previous.revision
}
