package sk.sochan.control705.service;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;

import java.io.IOException;
import java.net.DatagramSocket;

import sk.sochan.control705.lan.SocketBinder;

/**
 * The phone's current Wi-Fi. INTERNET isn't required, so the radio's own
 * access point counts too, and our sockets go over Wi-Fi even when Android
 * keeps mobile data as the default network.
 */
public final class WifiNetwork {

    /** On the main thread. */
    public interface Listener {
        void onAvailable(Network network);

        void onLost(Network network);

        void onUnavailable();
    }

    private static final int WAIT_MS = 10000;

    private final ConnectivityManager connectivity;
    private final Handler main;
    private final Listener listener;
    private ConnectivityManager.NetworkCallback callback;

    public WifiNetwork(Context context, Handler main, Listener listener) {
        this.connectivity = context.getSystemService(ConnectivityManager.class);
        this.main = main;
        this.listener = listener;
    }

    public void request() {
        if (callback != null) {
            return;
        }
        NetworkRequest request = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();
        callback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(final Network n) {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        listener.onAvailable(n);
                    }
                });
            }

            @Override
            public void onLost(final Network n) {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        listener.onLost(n);
                    }
                });
            }

            @Override
            public void onUnavailable() {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        listener.onUnavailable();
                    }
                });
            }
        };
        connectivity.requestNetwork(request, callback, WAIT_MS);
    }

    /** Any thread. */
    public void release() {
        ConnectivityManager.NetworkCallback c = callback;
        callback = null;
        if (c != null) {
            try {
                connectivity.unregisterNetworkCallback(c);
            } catch (IllegalArgumentException ignored) {
                // Already gone
            }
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
