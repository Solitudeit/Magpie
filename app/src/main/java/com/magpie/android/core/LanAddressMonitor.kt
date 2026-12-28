package com.magpie.android.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.NetworkInterface

class LanAddressMonitor(private val context: Context) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _ipv4Address = MutableStateFlow(resolveCurrentLanIpv4())
    val ipv4Address: StateFlow<String?> = _ipv4Address.asStateFlow()

    /** Tailscale / ZeroTier / WireGuard CGNAT (100.64.0.0/10) or mesh interface IPv4, if present. */
    private val _meshIpv4Address = MutableStateFlow(resolveMeshIpv4())
    val meshIpv4Address: StateFlow<String?> = _meshIpv4Address.asStateFlow()

    /** Current Android system HTTP proxy URL (e.g. http://127.0.0.1:7890) if configured. */
    private val _systemProxyUrl = MutableStateFlow(resolveSystemProxyUrl())
    val systemProxyUrl: StateFlow<String?> = _systemProxyUrl.asStateFlow()

    @Volatile
    private var lanCallbackRegistered = false

    @Volatile
    private var defaultCallbackRegistered = false

    private val lanCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()
        override fun onLost(network: Network) = refresh()
        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            val fromLink = extractSiteLocalIpv4(linkProperties)
            _ipv4Address.value = fromLink ?: resolveCurrentLanIpv4()
            _meshIpv4Address.value = resolveMeshIpv4()
            _systemProxyUrl.value = resolveSystemProxyUrl()
        }
    }

    private val defaultCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()
        override fun onLost(network: Network) = refresh()
        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = refresh()
    }

    fun start() {
        if (!lanCallbackRegistered) {
            val lanRequest = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build()
            runCatching {
                connectivityManager.registerNetworkCallback(lanRequest, lanCallback)
                lanCallbackRegistered = true
            }
        }
        if (!defaultCallbackRegistered) {
            runCatching {
                connectivityManager.registerDefaultNetworkCallback(defaultCallback)
                defaultCallbackRegistered = true
            }
        }
        refresh()
    }

    fun stop() {
        if (lanCallbackRegistered) {
            runCatching { connectivityManager.unregisterNetworkCallback(lanCallback) }
            lanCallbackRegistered = false
        }
        if (defaultCallbackRegistered) {
            runCatching { connectivityManager.unregisterNetworkCallback(defaultCallback) }
            defaultCallbackRegistered = false
        }
    }

    fun refresh() {
        _ipv4Address.value = resolveCurrentLanIpv4()
        _meshIpv4Address.value = resolveMeshIpv4()
        _systemProxyUrl.value = resolveSystemProxyUrl()
    }

    private fun resolveSystemProxyUrl(): String? = runCatching {
        val proxyInfo = connectivityManager.defaultProxy ?: return@runCatching null
        val host = proxyInfo.host?.trim()?.takeIf { it.isNotEmpty() } ?: return@runCatching null
        val port = proxyInfo.port.takeIf { it > 0 } ?: return@runCatching null
        "http://$host:$port"
    }.getOrNull()

    private fun resolveCurrentLanIpv4(): String? {
        runCatching {
            val active = connectivityManager.activeNetwork
            val caps = active?.let { connectivityManager.getNetworkCapabilities(it) }
            val isLanTransport = caps != null && (
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                )
            if (isLanTransport) {
                val props = connectivityManager.getLinkProperties(active)
                val activeIp = props?.let { extractSiteLocalIpv4(it) }
                if (activeIp != null) return activeIp
            }
        }
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.lowercase()
                if (name.startsWith("tun") || name.startsWith("tailscale") || name.startsWith("zt") || name.startsWith("wg")) {
                    continue
                }
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return addr.hostAddress
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun resolveMeshIpv4(): String? = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
        while (interfaces.hasMoreElements()) {
            val iface = interfaces.nextElement()
            if (!iface.isUp || iface.isLoopback) continue
            val name = iface.name.lowercase()
            val isMeshIface = name.startsWith("tailscale") || name.startsWith("zt") ||
                name.startsWith("tun") || name.startsWith("wg")
            val addrs = iface.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val ip = addr.hostAddress.orEmpty()
                    if (isTailscaleCgnatIpv4(ip)) return ip
                    if (isMeshIface && addr.isSiteLocalAddress && (name.startsWith("zt") || name.startsWith("tailscale"))) {
                        return ip
                    }
                }
            }
        }
        null
    }.getOrNull()

    private fun extractSiteLocalIpv4(linkProperties: LinkProperties): String? =
        linkProperties.linkAddresses
            .map { it.address }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
            ?.hostAddress

    companion object {
        /** Tailscale allocates addresses in RFC 6598 CGNAT range 100.64.0.0/10 (100.64.x.x – 100.127.x.x). */
        fun isTailscaleCgnatIpv4(ip: String): Boolean {
            val parts = ip.trim().split('.')
            if (parts.size != 4) return false
            val first = parts[0].toIntOrNull() ?: return false
            val second = parts[1].toIntOrNull() ?: return false
            val third = parts[2].toIntOrNull() ?: return false
            val fourth = parts[3].toIntOrNull() ?: return false
            return first == 100 && second in 64..127 && third in 0..255 && fourth in 0..255
        }
    }
}
