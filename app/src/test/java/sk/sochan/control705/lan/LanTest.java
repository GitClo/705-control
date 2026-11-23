package sk.sochan.control705.lan;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class LanTest {

    @Test
    public void credentials() {
        assertArrayEquals(bytes(0x31, 0x55, 0x58, 0x33, 0x3f), Credentials.encode("wfweb"));
        // At most 16 characters; positions push the codes past '~'
        assertArrayEquals(bytes(0x5b, 0x2b, 0x5c, 0x44, 0x7a, 0x7e, 0x36, 0x77, 0x46, 0x4c, 0x66, 0x23, 0x75,
                0x79, 0x35, 0x48), Credentials.encode("Passw0rd~xyzABCDEFGHI"));
    }

    @Test
    public void sentPacketsAreNumbered() {
        SentPackets sent = new SentPackets();
        byte[] a = sent.add(Packets.create(Packets.CONTROL_SIZE, Packets.DATA, 1, 2));
        byte[] b = sent.add(Packets.create(Packets.CONTROL_SIZE, Packets.DATA, 1, 2));
        assertEquals(1, Packets.seq(a));
        assertEquals(2, Packets.seq(b));
        assertTrue(sent.get(2) == b);
    }

    @Test
    public void missingPacketsAreAskedForFourTimes() {
        MissingPackets missing = new MissingPackets();
        missing.received(10);
        missing.received(13);
        for (int round = 0; round < 4; round++) {
            List<Integer> ask = missing.toAskFor();
            assertEquals(2, ask.size());
            assertEquals(11, (int) ask.get(0));
        }
        assertTrue(missing.toAskFor().isEmpty());
    }

    @Test
    public void lateArrivalIsNotAskedFor() {
        MissingPackets missing = new MissingPackets();
        missing.received(1);
        missing.received(3);
        missing.received(2);
        assertTrue(missing.toAskFor().isEmpty());
    }

    @Test
    public void pingReplyEchoesTime() {
        byte[] request = Packets.pingRequest(7, 0x1111, 0x2222, 0x12345678);
        byte[] reply = Packets.pingReply(request, 0x2222, 0x1111);
        assertEquals(7, Packets.seq(reply));
        assertEquals(1, reply[0x10]);
        assertEquals(0x12345678, Wire.u32(reply, 0x11));
    }

    private static byte[] bytes(int... v) {
        byte[] b = new byte[v.length];
        for (int i = 0; i < v.length; i++) {
            b[i] = (byte) v[i];
        }
        return b;
    }
}
