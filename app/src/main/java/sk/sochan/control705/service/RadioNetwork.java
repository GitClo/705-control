package sk.sochan.control705.service;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.InetAddresses;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.RouteInfo;
import android.os.Handler;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;

import sk.sochan.control705.lan.SocketBinder;

/**
 * The network the radio is reached over. A Wi-Fi whose own subnet holds the
 * radio's address wins: the radio's access point has no internet, so
 * Android keeps mobile data as the default network and our packets would
 * go there. Anywhere else the phone's default network is used, which is
 * the VPN while one is on (e.g. a tunnel home from mobile data).
 */
public final class RadioNetwork {

    /** On the main thread. */
    public interface Listener {
        /** The network to use changed; null while there is none. */
        void onNetwork(Network network);

        /** Still no network a while after request(). */
        void onUnavailable();
    }

    private static final int WAIT_MS = 10000;

    private final ConnectivityManager connectivity;
    private final Handler main;
    private final String host;
    private final Listener listener;
    private ConnectivityManager.NetworkCallback wifiCallback;
    private ConnectivityManager.NetworkCallback defaultCallback;
    private Network wifi;
    private Network fallback;
    private Network chosen;

    private final Runnable giveUp = new Runnable() {
        @Override
        public void run() {
            if (chosen == null) {
                listener.onUnavailable();
            }
        }
    };

    public RadioNetwork(Context context, Handler main, String host, Listener listener) {
        this.connectivity = context.getSystemService(ConnectivityManager.class);
        this.main = main;
        this.host = host.trim();
        this.listener = listener;
    }

    /** Main thread. */
    public void request() {
        if (wifiCallback != null) {
            return;
        }
        wifi = null;
        fallback = null;
        chosen = null;
        // Without INTERNET, so the radio's access point counts too
        NetworkRequest request = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();
        wifiCallback = new Callback() {
            @Override
            void changed(Network n, boolean available) {
                if (available) {
                    wifi = n;
                } else if (n.equals(wifi)) {
                    wifi = null;
                }
            }
        };
        defaultCallback = new Callback() {
            @Override
            void changed(Network n, boolean available) {
                if (available) {
                    fallback = n;
                } else if (n.equals(fallback)) {
                    fallback = null;
                }
            }
        };
        connectivity.requestNetwork(request, wifiCallback);
        connectivity.registerDefaultNetworkCallback(defaultCallback);
        main.postDelayed(giveUp, WAIT_MS);
    }

    /** Any thread. */
    public void release() {
        main.removeCallbacks(giveUp);
        unregister(wifiCallback);
        unregister(defaultCallback);
        wifiCallback = null;
        defaultCallback = null;
    }

    /** Wi-Fi, VPN, mobile data: for the log. */
    public String describe(Network n) {
        NetworkCapabilities c = connectivity.getNetworkCapabilities(n);
        if (c == null) {
            return n.toString();
        }
        String kind = c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ? "VPN"
                : c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi"
                : c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "mobile data"
                : "other";
        return kind + " " + n;
    }

    private void choose() {
        Network n = wifi != null && (onSubnet(wifi) || fallback == null) ? wifi : fallback;
        if (n != null ? !n.equals(chosen) : chosen != null) {
            chosen = n;
            listener.onNetwork(n);
        }
    }

    /** Whether the Wi-Fi has a route of its own (not the default one) to the radio's address. */
    private boolean onSubnet(Network n) {
        if (!InetAddresses.isNumericAddress(host)) {
            return true; // a name: can't tell without a lookup, keep to Wi-Fi as before
        }
        InetAddress radio = InetAddresses.parseNumericAddress(host);
        LinkProperties lp = connectivity.getLinkProperties(n);
        if (lp != null) {
            for (RouteInfo r : lp.getRoutes()) {
                if (!r.isDefaultRoute() && r.matches(radio)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void unregister(ConnectivityManager.NetworkCallback c) {
        if (c != null) {
            try {
                connectivity.unregisterNetworkCallback(c);
            } catch (IllegalArgumentException ignored) {
                // Already gone
            }
        }
    }

    /** Hands network changes to the main thread, where the choice is made. */
    private abstract class Callback extends ConnectivityManager.NetworkCallback {
        abstract void changed(Network n, boolean available);

        @Override
        public void onAvailable(Network n) {
            post(n, true);
        }

        @Override
        public void onLinkPropertiesChanged(Network n, LinkProperties lp) {
            post(n, true); // routes may come after onAvailable
        }

        @Override
        public void onLost(Network n) {
            post(n, false);
        }

        private void post(final Network n, final boolean available) {
            final Callback self = this;
            main.post(new Runnable() {
                @Override
                public void run() {
                    if (self == wifiCallback || self == defaultCallback) {
                        changed(n, available);
                        choose();
                    }
                }
            });
        }
    }

    public static SocketBinder binderFor(final Network network) {
        return new SocketBinder() {
            @Override
            public void bind(DatagramSocket socket) throws IOException {
                network.bindSocket(socket);
            }
        };
    }
}
