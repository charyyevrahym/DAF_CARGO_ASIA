package tm.dafcargo.asia.network

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import tm.dafcargo.asia.gps.ui.CargoApplication

@Composable fun NetworkStrip(){
    val app=LocalContext.current.applicationContext as CargoApplication
    val n by app.connection.state.collectAsStateWithLifecycle()
    val label=when(n.reading.kind){
        LinkKind.NONE->"Birikme ýok"
        LinkKind.WIFI->"Wi-Fi"
        LinkKind.MOBILE->"Mobil internet"
        LinkKind.VPN->"VPN"
        LinkKind.OTHER->"Başga tor"
    }
    val health=when{
        !n.connected->"Birikmedik"
        !n.reading.validated->"Tor tassyklanmady"
        else->"Birikdirildi"
    }
    val color=if(n.connected&&n.reading.validated)Color(0xFF49DFAA) else Color(0xFFEDC27A)
    Row(Modifier.fillMaxWidth().padding(horizontal=0.dp,vertical=3.dp),horizontalArrangement=Arrangement.SpaceBetween){
        Text("$label · "+if(n.reading.vpn)"VPN açyk" else "VPN öçük",modifier=Modifier.weight(1f),maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Text(health,modifier=Modifier.weight(1f),maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall,color=color)
    }
}
