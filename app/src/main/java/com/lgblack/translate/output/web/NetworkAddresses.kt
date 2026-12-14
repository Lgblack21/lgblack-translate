package com.lgblack.translate.output.web

import java.net.Inet4Address
import java.net.NetworkInterface

object NetworkAddresses {
    /** Private IPv4 addresses of active interfaces, Wi-Fi first (what a TV on the same LAN can reach). */
    fun lanIpv4(): List<String> = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
            .flatMap { nif -> nif.inetAddresses.toList().filterIsInstance<Inet4Address>().map { it } }
            .filter { it.isSiteLocalAddress }
            .map { it.hostAddress.orEmpty() }
            .distinct()
    } catch (e: Exception) {
        emptyList()
    }
}
