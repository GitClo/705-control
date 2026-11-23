package sk.sochan.control705.lan;

import java.io.IOException;
import java.net.DatagramSocket;

/** Puts our sockets on a chosen network (on Android: the Wi-Fi the radio is on). */
public interface SocketBinder {
    void bind(DatagramSocket socket) throws IOException;
}
