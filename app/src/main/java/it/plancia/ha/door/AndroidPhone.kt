package it.plancia.ha.door

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import it.plancia.ha.R
import it.plancia.ha.data.Settings
import it.plancia.ha.phone.Languages
import okhttp3.Dns
import java.net.InetAddress

/** Quello che la porta chiede al telefono: indirizzi e token salvati, la rete, le connessioni, il log. */
class AndroidPhone(private val context: Context, private val settings: Settings) : Phone {

    private val wire by lazy { Wire() }

    override fun account(): Account = settings.load().let { Account(it.urls, it.token) }

    override fun net(): Net? {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val network = connectivity.activeNetwork ?: return null
        val can = connectivity.getNetworkCapabilities(network) ?: return null
        val vpn = can.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        val local = can.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || can.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        // Di una VPN Android dice anche su quale rete viaggia. Una sopra il Wi-Fi può non portare tutto, e la casa essere lì
        // accanto: decide Android tra le due. Sopra la rete cellulare si passa solo da dentro la VPN.
        val either = vpn && local && !can.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        return PhoneNet(network, near = vpn || local, bound = !either)
    }

    override fun dial(address: String, net: Net?): Line {
        val network = (net as? PhoneNet)?.takeIf { it.bound }?.network ?: return wire.open(address)
        val names = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = network.getAllByName(hostname).toList()
        }
        return wire.open(address, network.socketFactory, names)
    }

    override fun time(): Long = System.currentTimeMillis()
    override fun uptime(): Long = SystemClock.elapsedRealtime()
    override fun notFromHere(): String = Languages.wrap(context).getString(R.string.door_not_from_here)

    override fun log(line: String) {
        Log.i("Plancia", line)
    }

    /** [bound]: chi si collega passa solo da questa rete, anche se nel frattempo il telefono ne sceglie un'altra. */
    private class PhoneNet(val network: Network, near: Boolean, val bound: Boolean) : Net(network.networkHandle, near)
}
