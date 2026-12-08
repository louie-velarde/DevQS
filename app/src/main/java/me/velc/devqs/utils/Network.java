package me.velc.devqs.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import androidx.annotation.NonNull;

import java.net.Inet4Address;

public final class Network {

	public static String getIpv4Address(@NonNull Context context) {
		var cm = context.getSystemService(ConnectivityManager.class);
		if (cm == null) return null;

		//noinspection deprecation
		for (var network : cm.getAllNetworks()) {
			var nc = cm.getNetworkCapabilities(network);
			if (nc == null || !nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue;

			var lp = cm.getLinkProperties(network);
			if (lp == null) continue;

			for (var linkAddress : lp.getLinkAddresses()) {
				var inetAddress = linkAddress.getAddress();
				if (inetAddress instanceof Inet4Address) {
					return inetAddress.getHostAddress();
				}
			}
		}
		return null;
	}

	public static boolean isWifiConnected(@NonNull Context context) {
		var cm = context.getSystemService(ConnectivityManager.class);
		if (cm == null) return false;

		//noinspection deprecation
		for (var network : cm.getAllNetworks()) {
			var nc = cm.getNetworkCapabilities(network);
			if (nc == null) continue;

			if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
				return true;
			}
		}
		return false;
	}

	private Network() {}
}