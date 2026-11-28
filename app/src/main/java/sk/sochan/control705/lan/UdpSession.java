package sk.sochan.control705.lan;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import sk.sochan.control705.log.DiagLog;

/**
 * One UDP stream to the radio: discovery, sequence numbers, retransmits,
 * pings and idle packets (docs/PROTOCOL.md 1.2–1.4). Subclasses add what
 * their stream carries.
 *
 * Everything runs on the connection's event loop. The receive thread only
 * hands packets over to it, so no locking is needed.
 */
abstract class UdpSession {

    private static final int DISCOVERY_PERIOD_MS = 500;
    private static final int PING_PERIOD_MS = 500;
    private static final int IDLE_AFTER_MS = 100;
    private static final int RETRANSMIT_CHECK_MS = 100;

    protected final String name;
    protected final ScheduledExecutorService loop;

    protected int myId;
    protected int radioId;

    private DatagramSocket socket;
    private Thread receiver;
    private boolean running;
    private final List<ScheduledFuture<?>> timers = new ArrayList<>();
    private ScheduledFuture<?> discovery;

    private final SentPackets sent = new SentPackets();
    private final MissingPackets missing = new MissingPackets();
    private int pingSeq;
    private long lastTrackedSentAt;
    private final boolean sendsIdle;

    // Read by other threads for the diagnostics screen
    private volatile long lastHeardAt;
    private volatile long packetsIn;
    private volatile long packetsOut;
    private volatile long askedAgain;
    private volatile long resent;

    UdpSession(String name, ScheduledExecutorService loop, boolean sendsIdle) {
        this.name = name;
        this.loop = loop;
        this.sendsIdle = sendsIdle;
    }

    /** Creates the local socket. Done early: the control stream tells the radio our ports. */
    void bind(SocketBinder binder) throws IOException {
        socket = new DatagramSocket();
        if (binder != null) {
            binder.bind(socket);
        }
    }

    int localPort() {
        return socket.getLocalPort();
    }

    long lastHeardAt() {
        return lastHeardAt;
    }

    boolean heardFromRadio() {
        return packetsIn > 0;
    }

    String stats() {
        return name + ": in " + packetsIn + ", out " + packetsOut + ", asked again " + askedAgain
                + ", resent " + resent;
    }

    /** Connects to the radio's port and starts discovery. Event loop. */
    void start(InetAddress radio, int port) throws IOException {
        socket.connect(radio, port);
        myId = idFor(socket);
        lastHeardAt = System.currentTimeMillis();
        running = true;
        startReceiver();

        sendControl(Packets.ARE_YOU_THERE, 0);
        discovery = every(DISCOVERY_PERIOD_MS, new Runnable() {
            @Override
            public void run() {
                sendControl(Packets.ARE_YOU_THERE, 0);
            }
        });
        every(RETRANSMIT_CHECK_MS, new Runnable() {
            @Override
            public void run() {
                askForMissing();
            }
        });
    }

    /** Last words to the radio, then the socket closes. Event loop. */
    void close() {
        if (running) {
            beforeClose();
            sendControl(Packets.DISCONNECT, 0);
            running = false;
            for (ScheduledFuture<?> t : timers) {
                t.cancel(false);
            }
            timers.clear();
        }
        if (socket != null) {
            socket.close(); // also ends the receive thread
        }
    }

    // ------------------------------------------------------------------
    // For subclasses

    /** The radio answered discovery; it knows us now. */
    protected void onRadioHere() {
    }

    /** The radio says it's ready for this stream's own packets. */
    protected abstract void onRadioReady();

    /** Any packet the common code doesn't handle itself. */
    protected abstract void onPacket(byte[] p);

    protected void beforeClose() {
    }

    /** Fixed delay: after the phone held the app asleep, missed pings don't all go out at once. */
    protected ScheduledFuture<?> every(int periodMs, final Runnable task) {
        ScheduledFuture<?> f = loop.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                if (!running) {
                    return;
                }
                try {
                    task.run();
                } catch (RuntimeException e) {
                    DiagLog.i(name, "timer failed: " + e);
                }
            }
        }, periodMs, periodMs, TimeUnit.MILLISECONDS);
        timers.add(f);
        return f;
    }

    /** Sends a packet the radio may ask for again. */
    protected void sendTracked(byte[] p) {
        lastTrackedSentAt = System.currentTimeMillis();
        sendRaw(sent.add(p));
    }

    protected void sendControl(int type, int seq) {
        sendRaw(Packets.control(type, seq, myId, radioId));
    }

    protected void sendRaw(byte[] p) {
        try {
            socket.send(new DatagramPacket(p, p.length));
            packetsOut++;
        } catch (IOException e) {
            DiagLog.i(name, "send failed: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Receiving

    private void startReceiver() {
        final DatagramSocket s = socket;
        receiver = new Thread(new Runnable() {
            @Override
            public void run() {
                byte[] buf = new byte[4096];
                DatagramPacket dp = new DatagramPacket(buf, buf.length);
                while (true) {
                    try {
                        dp.setLength(buf.length);
                        s.receive(dp);
                    } catch (IOException e) {
                        return; // socket closed
                    }
                    if (dp.getLength() < Packets.CONTROL_SIZE) {
                        continue;
                    }
                    final byte[] p = Arrays.copyOf(buf, dp.getLength());
                    try {
                        loop.execute(new Runnable() {
                            @Override
                            public void run() {
                                receive(p);
                            }
                        });
                    } catch (RejectedExecutionException e) {
                        return; // the connection is closed
                    }
                }
            }
        }, "lan-" + name);
        receiver.start();
    }

    private void receive(byte[] p) {
        if (!running) {
            return;
        }
        lastHeardAt = System.currentTimeMillis();
        packetsIn++;
        try {
            dispatch(p);
        } catch (RuntimeException e) {
            DiagLog.i(name, "bad packet: " + e);
        }
    }

    private void dispatch(byte[] p) {
        int type = Packets.type(p);
        if (p.length == Packets.CONTROL_SIZE) {
            switch (type) {
                case Packets.RETRANSMIT:
                    resend(Packets.seq(p));
                    return;
                case Packets.I_AM_HERE:
                    radioHere(p);
                    return;
                case Packets.ARE_YOU_READY:
                    radioId = Packets.senderId(p);
                    onRadioReady();
                    return;
                case Packets.DATA:
                    trackIncoming(p);
                    return;
                default:
                    return;
            }
        }
        if (p.length == Packets.PING_SIZE && type == Packets.PING) {
            ping(p);
            return;
        }
        if (type == Packets.RETRANSMIT) {
            // A list of 16 bit sequence numbers after the header
            for (int off = Packets.CONTROL_SIZE; off + 1 < p.length; off += 2) {
                resend(Wire.u16(p, off));
            }
            return;
        }
        trackIncoming(p);
        onPacket(p);
    }

    private void radioHere(byte[] p) {
        radioId = Packets.senderId(p);
        if (discovery != null) {
            discovery.cancel(false);
            discovery = null;
            every(PING_PERIOD_MS, new Runnable() {
                @Override
                public void run() {
                    sendRaw(Packets.pingRequest(pingSeq, myId, radioId, (int) (System.currentTimeMillis() % 86400000L)));
                }
            });
            if (sendsIdle) {
                every(IDLE_AFTER_MS / 2, new Runnable() {
                    @Override
                    public void run() {
                        if (System.currentTimeMillis() - lastTrackedSentAt >= IDLE_AFTER_MS) {
                            sendTracked(Packets.create(Packets.CONTROL_SIZE, Packets.DATA, myId, radioId));
                        }
                    }
                });
            }
            onRadioHere();
        }
        sendControl(Packets.ARE_YOU_READY, 1);
    }

    private void ping(byte[] p) {
        if (Packets.isPingRequest(p)) {
            sendRaw(Packets.pingReply(p, myId, radioId));
        } else if (Packets.seq(p) == pingSeq) {
            pingSeq = (pingSeq + 1) & 0xffff;
        }
    }

    private void resend(int seq) {
        byte[] old = sent.get(seq);
        if (old != null) {
            sendRaw(old);
            resent++;
        } else {
            sendControl(Packets.DATA, seq); // gone: an idle packet fills the gap
        }
    }

    private void trackIncoming(byte[] p) {
        int seq = Packets.seq(p);
        if (Packets.type(p) == Packets.DATA && seq != 0) {
            missing.received(seq);
        }
    }

    private void askForMissing() {
        List<Integer> ask = missing.toAskFor();
        if (ask.isEmpty()) {
            return;
        }
        askedAgain += ask.size();
        if (ask.size() == 1) {
            sendControl(Packets.RETRANSMIT, ask.get(0));
        } else {
            sendRaw(Packets.retransmitRequest(ask, ask.size(), myId, radioId));
        }
    }

    /** Last two octets of our IPv4 address and the local port. */
    private static int idFor(DatagramSocket s) {
        int addr = 0;
        InetAddress local = s.getLocalAddress();
        if (local instanceof Inet4Address) {
            byte[] a = local.getAddress();
            addr = (a[2] & 0xff) << 8 | (a[3] & 0xff);
        }
        return addr << 16 | (s.getLocalPort() & 0xffff);
    }
}
