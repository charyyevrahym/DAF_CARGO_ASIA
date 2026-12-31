package tm.dafcargo.asia.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.LinkProperties
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Observe the Android default network, never bind sockets, change DNS, launch a VPN, or bypass TLS.
 * Network capability VALIDATED is Android's general connectivity check, NOT a provider probe.
 * Debounced across VPN changes, Wi-Fi/cellular handoffs, and captive networks.
 */
class ConnectionMonitor(context:Context,private val onReconnect:()->Unit){
    private val app=context.applicationContext
    private val cm=app.getSystemService(ConnectivityManager::class.java)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
    private val _state=MutableStateFlow(ConnectionState())
    val state:StateFlow<ConnectionState> = _state.asStateFlow()
    private val guard=Any()
    private var later:Job?=null
    private val callback=object:ConnectivityManager.NetworkCallback(){
        override fun onAvailable(network:Network){refresh()}
        override fun onLost(network:Network){refresh()}
        override fun onCapabilitiesChanged(network:Network,networkCapabilities:NetworkCapabilities){refresh()}
        override fun onLinkPropertiesChanged(network:Network,linkProperties:LinkProperties){refresh()}
    }
    init{
        refresh()
        runCatching{cm.registerDefaultNetworkCallback(callback)}
    }
    private fun refresh(){
        synchronized(guard){
            later?.cancel()
            later=scope.launch {
                delay(750)
                val n=runCatching{cm.activeNetwork}.getOrNull()
                val cap=n?.let{runCatching{cm.getNetworkCapabilities(it)}.getOrNull()}
                val vpn=cap?.hasTransport(NetworkCapabilities.TRANSPORT_VPN)==true
                val kind=when {
                    n==null->LinkKind.NONE
                    vpn->LinkKind.VPN
                    cap?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true->LinkKind.WIFI
                    cap?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)==true->LinkKind.MOBILE
                    else->LinkKind.OTHER
                }
                // A SIM handover can keep the same Network handle. Do not persist IPs or SIM identifiers.
                val route=n?.let{runCatching{cm.getLinkProperties(it)}.getOrNull()}
                val fingerprint=route?.let{listOf(it.interfaceName,it.dnsServers,it.routes).hashCode()}?:0
                val next=LinkReading(n?.networkHandle,kind,
                    cap?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)==true,
                    cap?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true,
                    runCatching{cm.isActiveNetworkMetered}.getOrDefault(true),
                    cap?.linkDownstreamBandwidthKbps?.takeIf{it>0},vpn,fingerprint)
                val previous=_state.value
                val state=previous.update(next)
                _state.value=state
                if(state.shouldReconnect(previous))runCatching{onReconnect()}
            }
        }
    }
}
