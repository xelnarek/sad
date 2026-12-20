package com.example.data

import android.net.ConnectivityManager
import android.net.NetworkCapabilities

enum class NetworkTransportKind(val label: String, val shortBadge: String) {
    WIFI("Wi-Fi", "WIFI"),
    CELLULAR("5G / LTE", "LTE"),
    ETHERNET("Ethernet LAN", "ETH"),
    VPN("VPN / Tunel", "VPN"),
    OTHER("Sieć aktywna", "NET"),
    OFFLINE("Brak sieci", "OFFLINE")
}

data class NetworkTransportInfo(
    val isOnline: Boolean = false,
    val hasInternetCapability: Boolean = false,
    val isValidated: Boolean = false,
    val transportKind: NetworkTransportKind = NetworkTransportKind.OFFLINE,
    val transportLabel: String = NetworkTransportKind.OFFLINE.label,
    val isMetered: Boolean = false,
    val checkedAtMs: Long = 0L
) {
    fun detailedSummary(): String = when {
        !hasInternetCapability -> "Brak aktywnego interfejsu sieciowego"
        !isValidated -> "$transportLabel • brak potwierdzonego internetu (captive/offline)"
        isMetered -> "$transportLabel • VALIDATED • sieć taryfowa"
        else -> "$transportLabel • VALIDATED • połączenie stabilne"
    }
}

enum class SnapshotHealthState(val badgeLabel: String) {
    OFFLINE("OFFLINE"),
    CONNECTING("ŁĄCZENIE"),
    CACHE_ONLY("CACHE"),
    SERVER_LIVE("SERWER"),
    ERROR("BŁĄD")
}

data class SnapshotStreamHealth(
    val streamKey: String,
    val label: String,
    val state: SnapshotHealthState = SnapshotHealthState.OFFLINE,
    val isFromCache: Boolean = true,
    val hasPendingWrites: Boolean = false,
    val confirmedSubStreams: Int = 0,
    val totalSubStreams: Int = 1,
    val itemCount: Int = 0,
    val lastEventAtMs: Long? = null,
    val lastServerConfirmedAtMs: Long? = null,
    val errorMessage: String? = null
) {
    val isServerConfirmed: Boolean
        get() = state == SnapshotHealthState.SERVER_LIVE && !isFromCache
}

fun classifyNetworkCapabilities(
    hasInternet: Boolean,
    isValidated: Boolean,
    hasWifi: Boolean,
    hasCellular: Boolean,
    hasEthernet: Boolean,
    hasVpn: Boolean,
    isNotMetered: Boolean,
    checkedAtMs: Long = System.currentTimeMillis()
): NetworkTransportInfo {
    if (!hasInternet) {
        return NetworkTransportInfo(
            isOnline = false,
            hasInternetCapability = false,
            isValidated = false,
            transportKind = NetworkTransportKind.OFFLINE,
            transportLabel = NetworkTransportKind.OFFLINE.label,
            isMetered = false,
            checkedAtMs = checkedAtMs
        )
    }
    val kind = when {
        hasWifi -> NetworkTransportKind.WIFI
        hasEthernet -> NetworkTransportKind.ETHERNET
        hasCellular -> NetworkTransportKind.CELLULAR
        hasVpn -> NetworkTransportKind.VPN
        else -> NetworkTransportKind.OTHER
    }
    return NetworkTransportInfo(
        isOnline = isValidated,
        hasInternetCapability = true,
        isValidated = isValidated,
        transportKind = kind,
        transportLabel = if (hasVpn && kind != NetworkTransportKind.VPN) "${kind.label} + VPN" else kind.label,
        isMetered = !isNotMetered,
        checkedAtMs = checkedAtMs
    )
}

fun readNetworkTransportInfo(connectivityManager: ConnectivityManager?): NetworkTransportInfo {
    val now = System.currentTimeMillis()
    val manager = connectivityManager ?: return NetworkTransportInfo(checkedAtMs = now)
    val active = manager.activeNetwork ?: return NetworkTransportInfo(checkedAtMs = now)
    val caps = manager.getNetworkCapabilities(active) ?: return NetworkTransportInfo(checkedAtMs = now)

    return classifyNetworkCapabilities(
        hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
        hasWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
        hasCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
        hasEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
        hasVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
        isNotMetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
        checkedAtMs = now
    )
}

fun formatRelativeAgeShort(timestampMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
    if (timestampMs == null || timestampMs <= 0L) return "—"
    val diffSec = ((nowMs - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec <= 4L -> "teraz"
        diffSec < 60L -> "${diffSec}s"
        diffSec < 3600L -> "${diffSec / 60L}m"
        else -> "${diffSec / 3600L}h"
    }
}
