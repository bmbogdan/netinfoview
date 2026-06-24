package eu.mihaibadea.netinfoview.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.ConnectivityManager.NetworkCallback
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.os.Build
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Observes basic network information using ConnectivityManager.
 */
class NetworkMonitor(private val context: Context) {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun observe(): Flow<NetworkInfoState> = callbackFlow {
        // Emit current state first
        trySend(current())

        val request = NetworkRequest.Builder().build()
        val callback = object : NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(current())
            }

            override fun onLost(network: Network) {
                trySend(current())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(buildState(networkCapabilities, cm.getLinkProperties(network)))
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                val caps = cm.getNetworkCapabilities(network)
                trySend(buildState(caps, linkProperties))
            }
        }
        cm.registerNetworkCallback(request, callback)
        awaitClose { cm.unregisterNetworkCallback(callback) }
    }

    fun current(): NetworkInfoState = buildState(
        cm.getNetworkCapabilities(cm.activeNetwork),
        cm.getLinkProperties(cm.activeNetwork)
    )

    private fun buildState(
        caps: NetworkCapabilities?,
        linkProps: LinkProperties?
    ): NetworkInfoState {
        val isValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val isConnected = isValidated || hasInternet

        val transports = mutableListOf<String>()
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) transports += "Wi‑Fi"
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) transports += "Cellular"
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) transports += "Ethernet"
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) transports += "VPN"
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) == true) transports += "Bluetooth"
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI_AWARE) == true) transports += "Wi‑Fi Aware"
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_LOWPAN) == true) transports += "LoWPAN"

        val downstream = caps?.linkDownstreamBandwidthKbps
        val upstream = caps?.linkUpstreamBandwidthKbps

        val ipAddresses = linkProps?.linkAddresses
            ?.mapNotNull { it?.address?.hostAddress }
            ?.map { it.substringBefore('%') }
            ?.distinct()
            ?: emptyList()

        val isMetered = try {
            cm.isActiveNetworkMetered
        } catch (_: Throwable) {
            null
        }

        val hasVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true

        // Captive portal detection
        val isCaptivePortal = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true

        // Wi‑Fi security/SSID (when transport is Wi‑Fi)
        var wifiSsid: String? = null
        var wifiSecurity: String? = null
        var wifiEncryption: String? = null
        val transportInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) caps?.transportInfo else null
        val wifiInfo = transportInfo as? WifiInfo
        if (wifiInfo != null) {
            val rawSsid = wifiInfo.ssid ?: ""
            wifiSsid = rawSsid.trim('"').takeIf { it.isNotBlank() && it != "<unknown ssid>" }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // API 31+: broad security types
                when (wifiInfo.currentSecurityType) {
                    WifiInfo.SECURITY_TYPE_OPEN -> {
                        wifiSecurity = "Open"
                        wifiEncryption = "None"
                    }
                    WifiInfo.SECURITY_TYPE_WEP -> {
                        wifiSecurity = "WEP"
                        wifiEncryption = "WEP"
                    }
                    WifiInfo.SECURITY_TYPE_PSK -> {
                        wifiSecurity = "WPA/WPA2-PSK"
                        wifiEncryption = "PSK"
                    }
                    WifiInfo.SECURITY_TYPE_SAE -> {
                        wifiSecurity = "WPA3-SAE"
                        wifiEncryption = "SAE"
                    }
                    WifiInfo.SECURITY_TYPE_EAP -> {
                        wifiSecurity = "WPA-Enterprise"
                        wifiEncryption = "EAP"
                    }
                    WifiInfo.SECURITY_TYPE_OWE -> {
                        wifiSecurity = "OWE"
                        wifiEncryption = "OWE"
                    }
                    else -> {
                        wifiSecurity = "Unknown"
                        wifiEncryption = null
                    }
                }
            } else {
                // Fallback for pre-S: limited insight; mark as Hidden if applicable
                wifiSecurity = if (wifiInfo.hiddenSSID) "Hidden" else null
                wifiEncryption = null
            }
        }

        return NetworkInfoState(
            isConnected = isConnected,
            transports = transports,
            isMetered = isMetered,
            hasVpn = hasVpn,
            downstreamKbps = downstream,
            upstreamKbps = upstream,
            ipAddresses = ipAddresses,
            wifiSsid = wifiSsid,
            wifiSecurity = wifiSecurity,
            wifiEncryption = wifiEncryption,
            isCaptivePortal = isCaptivePortal
        )
    }
}

data class NetworkInfoState(
    val isConnected: Boolean,
    val transports: List<String>,
    val isMetered: Boolean?,
    val hasVpn: Boolean,
    val downstreamKbps: Int?,
    val upstreamKbps: Int?,
    val ipAddresses: List<String>,
    val wifiSsid: String?,
    val wifiSecurity: String?,
    val wifiEncryption: String?,
    val isCaptivePortal: Boolean
)
