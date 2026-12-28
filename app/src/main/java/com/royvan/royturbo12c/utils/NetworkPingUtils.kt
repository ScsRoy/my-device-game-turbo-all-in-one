package com.royvan.royturbo12c.utils

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

data class PingResult(
    val hostLabel: String,
    val host: String,
    val pingMs: Long, // -1 jika gagal/timeout
    val networkType: String,
    val statusText: String
)

data class GamingVpnItem(
    val name: String,
    val packageName: String,
    val badge: String,
    val description: String
)

object NetworkPingUtils {

    val RECOMMENDED_VPNS = listOf(
        GamingVpnItem(
            name = "1.1.1.1 + WARP (Cloudflare)",
            packageName = "com.cloudflare.onedotonedotonedotone",
            badge = "DNS / Routing",
            description = "Paling ringan untuk memperbaiki routing & DNS tanpa menguras RAM Redmi 12C."
        ),
        GamingVpnItem(
            name = "GearUP Game Booster",
            packageName = "com.gearup.booster",
            badge = "Khusus Game",
            description = "Mencari jalur server game terpendek untuk mengurangi lag & packet loss."
        ),
        GamingVpnItem(
            name = "UU Game Booster",
            packageName = "com.netease.uu",
            badge = "Multi-Region",
            description = "Stabil untuk game kompetitif dan server luar negeri (Asia/Global)."
        ),
        GamingVpnItem(
            name = "Proton VPN",
            packageName = "ch.protonvpn.android",
            badge = "Gratis & Aman",
            description = "Cocok jika butuh VPN umum tanpa batas kuota untuk koneksi Wi-Fi publik."
        )
    )

    fun getCurrentNetworkType(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(network) ?: return "Tidak Diketahui"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Data Seluler"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN Aktif"
            else -> "Online"
        }
    }

    suspend fun pingTcpHost(
        context: Context,
        hostLabel: String,
        host: String,
        port: Int = 53,
        timeoutMs: Int = 2500
    ): PingResult = withContext(Dispatchers.IO) {
        val netType = getCurrentNetworkType(context)
        if (netType == "Offline") {
            return@withContext PingResult(hostLabel, host, -1L, netType, "Offline")
        }
        val start = System.currentTimeMillis()
        return@withContext try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            val elapsed = System.currentTimeMillis() - start
            val status = when {
                elapsed < 50 -> "Sangat Lancar"
                elapsed < 100 -> "Lancar"
                elapsed < 160 -> "Cukup"
                else -> "Lag / Tinggi"
            }
            PingResult(hostLabel, host, elapsed, netType, status)
        } catch (_: Exception) {
            PingResult(hostLabel, host, -1L, netType, "Timeout")
        }
    }

    suspend fun runQuickPingSuite(context: Context): List<PingResult> = listOf(
        pingTcpHost(context, "Cloudflare", "1.1.1.1", 53),
        pingTcpHost(context, "Google DNS", "8.8.8.8", 53),
        pingTcpHost(context, "Quad9", "9.9.9.9", 53)
    )

    fun isPackageInstalled(context: Context, pkg: String): Boolean {
        return try {
            context.packageManager.getLaunchIntentForPackage(pkg) != null
        } catch (_: Exception) {
            false
        }
    }

    fun openOrInstallVpn(context: Context, vpn: GamingVpnItem) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(vpn.packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        } else {
            try {
                val storeIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=${vpn.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(storeIntent)
            } catch (_: Exception) {
                Toast.makeText(context, "Buka Play Store untuk memasang ${vpn.name}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
