package com.costardrouge.houseair;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class MqttTest {
    private static final byte[] WELCOME = {0x20, 2, 0, 0};
    private static final byte[] SUBSCRIBED = {(byte) 0x90, 3, 0, 1, 0};

    private static byte[] publish(int flags, String topic, String text) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] t = topic.getBytes(StandardCharsets.UTF_8), m = text.getBytes(StandardCharsets.UTF_8);
        body.write(t.length >> 8);
        body.write(t.length);
        body.write(t, 0, t.length);
        if ((flags & 6) != 0) body.write(new byte[] {0, 9}, 0, 2);
        body.write(m, 0, m.length);
        return Mqtt.packet(0x30 | flags, body.toByteArray());
    }

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.write(p, 0, p.length);
        return out.toByteArray();
    }

    private static String talk(byte[] broker, ByteArrayOutputStream sent) throws IOException {
        return Mqtt.exchange(new ByteArrayInputStream(broker), sent, "tv", "pw", "a/b");
    }

    @Test
    public void readsTheRetainedMessageAndSaysGoodbye() throws IOException {
        ByteArrayOutputStream sent = new ByteArrayOutputStream();
        assertEquals("é 21", talk(join(WELCOME, SUBSCRIBED, publish(1, "a/b", "é 21")), sent));
        byte[] connect = {0x10, 20, 0, 4, 'M', 'Q', 'T', 'T', 4, (byte) 0xC2, 0, 30, 0, 0, 0, 2, 't', 'v', 0, 2, 'p', 'w'};
        byte[] subscribe = {(byte) 0x82, 8, 0, 1, 0, 3, 'a', '/', 'b', 0};
        assertArrayEquals(join(connect, subscribe, new byte[] {(byte) 0xE0, 0}), sent.toByteArray());
    }

    @Test
    public void readsAMessageLongerThanOneLengthByte() throws IOException {
        char[] long_ = new char[3000];
        Arrays.fill(long_, 'x');
        String text = new String(long_);
        assertEquals(text, talk(join(WELCOME, publish(1, "a/b", text), SUBSCRIBED), new ByteArrayOutputStream()));
    }

    @Test
    public void saysWhyTheBrokerRefused() {
        Mqtt.Refusal login = assertThrows(Mqtt.Refusal.class,
                () -> talk(new byte[] {0x20, 2, 0, 5}, new ByteArrayOutputStream()));
        assertEquals(Mqtt.REFUSED, login.reason);
        Mqtt.Refusal topic = assertThrows(Mqtt.Refusal.class,
                () -> talk(join(WELCOME, new byte[] {(byte) 0x90, 3, 0, 1, (byte) 0x80}), new ByteArrayOutputStream()));
        assertEquals(Mqtt.NOT_ALLOWED, topic.reason);
    }

    @Test
    public void aSilentTopicIsNothingPublished() {
        InputStream broker = new InputStream() {
            private final byte[] said = join(WELCOME, SUBSCRIBED);
            private int at;

            @Override
            public int read() throws IOException {
                if (at == said.length) throw new SocketTimeoutException();
                return said[at++] & 0xFF;
            }
        };
        Mqtt.Refusal e = assertThrows(Mqtt.Refusal.class,
                () -> Mqtt.exchange(broker, new ByteArrayOutputStream(), "tv", "pw", "a/b"));
        assertEquals(Mqtt.NOTHING, e.reason);
    }

    @Test
    public void refusesWhatIsNotTheFeed() {
        assertThrows(IOException.class, () -> talk("HTTP/1.1 400 Bad Request\r\n\r\n".getBytes(), new ByteArrayOutputStream()));
        assertThrows(IOException.class, () -> talk(join(WELCOME, new byte[] {0x30, (byte) 0xFF, (byte) 0xFF, 0x7F}),
                new ByteArrayOutputStream()));
        assertThrows(IOException.class, () -> talk(join(WELCOME, new byte[] {0x30, 2, 0, 50}), new ByteArrayOutputStream()));
    }
}
