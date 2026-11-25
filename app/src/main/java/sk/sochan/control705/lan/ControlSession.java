package sk.sochan.control705.lan;

import java.util.Random;
import java.util.concurrent.ScheduledExecutorService;

import sk.sochan.control705.log.DiagLog;

/**
 * The control stream: login, token, which radio it is, and the request for
 * the CI-V and audio streams (docs/PROTOCOL.md 1.5).
 */
final class ControlSession extends UdpSession {

    interface Listener {
        void onProgress(String message);

        /** retry: connecting again may help; false for e.g. a wrong password. */
        void onFailed(String message, boolean retry);

        /** The radio gave us the CI-V and audio streams on these ports. */
        void onStreamsGranted(int civPort, int audioPort);
    }

    private static final int TOKEN_RENEWAL_MS = 60000;
    private static final int CODEC_PCM16 = 0x04;

    // Request types
    private static final int LOGIN = 0x00;
    private static final int TOKEN_REMOVE = 0x01;
    private static final int TOKEN_CONFIRM = 0x02;
    private static final int STREAMS = 0x03;
    private static final int TOKEN_RENEW = 0x05;

    private static final int WRONG_LOGIN = 0xfeffffff;
    private static final int REFUSED = 0xffffffff;

    private final ConnectionSettings settings;
    private final int civLocalPort;
    private final int audioLocalPort;
    private final Listener listener;

    private int innerSeq = 0x30;
    private int tokenRequest;
    private int token;
    private boolean loggedIn;
    private boolean streamsOpen;
    private volatile RadioInfo radio;
    /** The radio still holds a session of ours that wasn't logged out. */
    private volatile boolean oldSession;

    ControlSession(ScheduledExecutorService loop, ConnectionSettings settings, int civLocalPort,
                   int audioLocalPort, Listener listener) {
        super("control", loop, true);
        this.settings = settings;
        this.civLocalPort = civLocalPort;
        this.audioLocalPort = audioLocalPort;
        this.listener = listener;
    }

    /** The radio we logged in to, null until its capabilities arrived. */
    RadioInfo radio() {
        return radio;
    }

    /** True while the radio holds an old session of ours and we wait for it to let go. */
    boolean waitingForOldSession() {
        return oldSession && !streamsOpen;
    }

    @Override
    protected void onRadioHere() {
        listener.onProgress("Radio answered, logging in…");
    }

    @Override
    protected void onRadioReady() {
        DiagLog.i(name, "radio ready, sending login");
        sendLogin();
    }

    @Override
    protected void beforeClose() {
        if (streamsOpen) {
            // The socket closes right after this; a lost token removal would
            // leave the session on the radio for about a minute
            sendToken(TOKEN_REMOVE);
            sendToken(TOKEN_REMOVE);
        }
    }

    @Override
    protected void onPacket(byte[] p) {
        switch (p.length) {
            case Packets.LOGIN_REPLY_SIZE:
                loginReply(p);
                break;
            case Packets.TOKEN_SIZE:
                tokenReply(p);
                break;
            case Packets.STATUS_SIZE:
                status(p);
                break;
            case Packets.CONN_INFO_SIZE:
                connectionInfo(p);
                break;
            default:
                if (RadioInfo.isCapabilities(p)) {
                    capabilities(p);
                }
                break;
        }
    }

    // ------------------------------------------------------------------
    // From the radio

    private void loginReply(byte[] p) {
        if (Wire.u32(p, 0x30) == WRONG_LOGIN) {
            listener.onFailed("Wrong radio user name or password", false);
            return;
        }
        if (loggedIn || Wire.u16(p, 0x1a) != tokenRequest) {
            return;
        }
        loggedIn = true;
        token = Wire.u32(p, 0x1c);
        String connection = Wire.text(p, 0x40, 16);
        DiagLog.i(name, "login ok, connection type " + connection);
        listener.onProgress("Logged in (" + connection + ")");
        sendToken(TOKEN_CONFIRM);
        every(TOKEN_RENEWAL_MS, new Runnable() {
            @Override
            public void run() {
                sendToken(TOKEN_RENEW);
            }
        });
    }

    private void tokenReply(byte[] p) {
        boolean renewalReply = Wire.u8(p, 0x14) == 0x02 && Wire.u8(p, 0x15) == TOKEN_RENEW;
        if (!renewalReply) {
            return;
        }
        int response = Wire.u32(p, 0x30);
        if (response == 0) {
            if (!streamsOpen && radio != null) {
                requestStreams();
            }
        } else if (response == REFUSED) {
            DiagLog.i(name, "radio rejected token renewal, logging in again");
            radioId = Packets.senderId(p);
            tokenRequest = Wire.u16(p, 0x1a);
            token = Wire.u32(p, 0x1c);
            streamsOpen = false;
            requestStreams();
        }
    }

    private void capabilities(byte[] p) {
        if (radio != null) {
            return;
        }
        RadioInfo r = RadioInfo.first(p);
        radio = r;
        DiagLog.i(name, "radio " + r.name + " (" + RadioInfo.count(p) + " radio(s)), civ 0x"
                + Integer.toHexString(r.civAddress) + ", audio " + r.audioName);
    }

    private void connectionInfo(byte[] p) {
        RadioInfo r = radio;
        if (streamsOpen || r == null) {
            return;
        }
        boolean busy = Wire.u32(p, 0x60) != 0;
        String computer = Wire.text(p, 0x64, 16);
        DiagLog.i(name, "conninfo: busy " + busy + ", computer '" + computer + "'");
        if (!busy) {
            listener.onProgress(r.name + " available, opening streams…");
            requestStreams();
        } else if (computer.equals(ConnectionSettings.CLIENT_NAME)) {
            // Our previous session; the radio drops it after a while and
            // sends this again, not busy
            if (!oldSession) {
                oldSession = true;
                listener.onProgress("Waiting for the radio to drop the previous session…");
            }
        } else if (Wire.u32(p, 0x84) != 0) {
            listener.onProgress(r.name + " is in use by " + computer);
            sendControl(Packets.DATA, Packets.seq(p));
        }
    }

    private void status(byte[] p) {
        int error = Wire.u32(p, 0x30);
        boolean disconnected = Wire.u8(p, 0x40) == 0x01;
        if (error == REFUSED && !streamsOpen) {
            listener.onFailed(oldSession
                    ? "The radio is still closing the previous session"
                    : "The radio refused the connection, try restarting it", true);
        } else if (error == 0 && disconnected) {
            streamsOpen = false;
            listener.onFailed("The radio closed the connection, it was probably switched off", true);
        } else if (!streamsOpen) {
            int civPort = Wire.u16be(p, 0x42);
            int audioPort = Wire.u16be(p, 0x46);
            if (civPort == 0 || audioPort == 0) {
                // Seen right after the radio dropped an old session of ours
                listener.onFailed("The radio granted the streams without ports", true);
                return;
            }
            streamsOpen = true;
            DiagLog.i(name, "status: streams granted");
            listener.onStreamsGranted(civPort, audioPort);
        }
    }

    // ------------------------------------------------------------------
    // To the radio

    /** The header block shared by login, token and stream request. */
    private byte[] request(int size, int requestType) {
        byte[] p = Packets.create(size, Packets.DATA, myId, radioId);
        Wire.put32be(p, 0x10, size - 0x10);
        p[0x14] = 0x01;
        p[0x15] = (byte) requestType;
        Wire.put16be(p, 0x16, innerSeq);
        innerSeq = (innerSeq + 1) & 0xffff;
        Wire.put16(p, 0x1a, tokenRequest);
        Wire.put32(p, 0x1c, token);
        return p;
    }

    private void sendLogin() {
        tokenRequest = new Random().nextInt(0x10000);
        byte[] p = request(Packets.LOGIN_SIZE, LOGIN);
        put(p, 0x40, Credentials.encode(settings.username));
        put(p, 0x50, Credentials.encode(settings.password));
        Wire.putText(p, 0x60, 16, ConnectionSettings.CLIENT_NAME);
        sendTracked(p);
    }

    private void sendToken(int requestType) {
        byte[] p = request(Packets.TOKEN_SIZE, requestType);
        Wire.put16be(p, 0x24, 0x0798);
        sendTracked(p);
    }

    private void requestStreams() {
        RadioInfo r = radio;
        byte[] p = request(Packets.CONN_INFO_SIZE, STREAMS);
        if (r.usesMac()) {
            Wire.put16(p, 0x27, 0x8010);
            System.arraycopy(r.record, 0x0a, p, 0x2a, 6);
        } else {
            System.arraycopy(r.record, 0x00, p, 0x20, 16);
        }
        Wire.putText(p, 0x40, 32, r.name);
        put(p, 0x60, Credentials.encode(settings.username));
        p[0x70] = 0x01;
        p[0x71] = (byte) (r.txAudio ? 0x01 : 0x00);
        p[0x72] = CODEC_PCM16;
        p[0x73] = (byte) (r.txAudio ? CODEC_PCM16 : 0x00);
        Wire.put32be(p, 0x74, settings.sampleRate);
        Wire.put32be(p, 0x78, r.txAudio ? settings.sampleRate : 0);
        Wire.put32be(p, 0x7c, civLocalPort);
        Wire.put32be(p, 0x80, audioLocalPort);
        Wire.put32be(p, 0x84, settings.txLatencyMs);
        p[0x88] = 0x01;
        sendTracked(p);
    }

    private static void put(byte[] p, int off, byte[] value) {
        System.arraycopy(value, 0, p, off, value.length);
    }
}
