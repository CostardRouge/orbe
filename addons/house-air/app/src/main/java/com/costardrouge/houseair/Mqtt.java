package com.costardrouge.houseair;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Reads the retained message of one MQTT topic and hangs up: connect, subscribe, take the message, disconnect.
 * MQTT 3.1.1, TLS only, with the certificate checked against the system's authorities and the broker's name.
 * It never publishes, and nothing stays connected between two reads.
 */
final class Mqtt {
    static final int REFUSED = 1, NOT_ALLOWED = 2, NOTHING = 3;
    private static final int TIMEOUT_MS = 5000;
    /** The feed is under 4 KB; anything much larger is not it. */
    private static final int MAX_PACKET = 16 * 1024;
    /** Packets read before giving up on the message, so a chatty broker cannot hold the read open. */
    private static final int MAX_PACKETS = 8;

    /** The broker answered, but with a no. */
    static final class Refusal extends IOException {
        final int reason;

        Refusal(int reason) {
            super("MQTT refusal " + reason);
            this.reason = reason;
        }
    }

    private Mqtt() {
    }

    static String read(String host, int port, String user, String password, String topic) throws IOException {
        try (Socket plain = new Socket()) {
            plain.connect(new InetSocketAddress(host, port), TIMEOUT_MS);
            plain.setSoTimeout(TIMEOUT_MS);
            SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
            try (SSLSocket socket = (SSLSocket) factory.createSocket(plain, host, port, true)) {
                // An SSLSocket checks the certificate's chain but not its name unless asked to.
                SSLParameters parameters = socket.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                socket.setSSLParameters(parameters);
                socket.startHandshake();
                return exchange(socket.getInputStream(), socket.getOutputStream(), user, password, topic);
            }
        }
    }

    /** The conversation itself, over any pair of streams. */
    static String exchange(InputStream in, OutputStream out, String user, String password, String topic)
            throws IOException {
        out.write(connect(user, password));
        out.flush();
        Packet answer = Packet.read(in);
        if (answer.type != 2 || answer.body.length < 2) throw new IOException("Not an MQTT broker");
        if (answer.body[1] != 0) throw new Refusal(REFUSED);

        out.write(subscribe(topic));
        out.flush();
        String message = null;
        try {
            for (int i = 0; i < MAX_PACKETS && message == null; i++) {
                Packet packet = Packet.read(in);
                if (packet.type == 9) {
                    if (packet.body.length < 3 || (packet.body[2] & 0x80) != 0) throw new Refusal(NOT_ALLOWED);
                } else if (packet.type == 3) {
                    message = message(packet, topic);
                }
            }
        } catch (SocketTimeoutException e) {
            throw new Refusal(NOTHING);   // subscribed, and no retained message came
        }
        if (message == null) throw new Refusal(NOTHING);
        try {
            out.write(new byte[] {(byte) 0xE0, 0});
            out.flush();
        } catch (IOException ignored) {
            // The message is here; how the goodbye went does not matter.
        }
        return message;
    }

    private static String message(Packet packet, String topic) throws IOException {
        byte[] b = packet.body;
        if (b.length < 2) throw new IOException("Short PUBLISH");
        int at = 2 + ((b[0] & 0xFF) << 8 | b[1] & 0xFF);
        if (at > b.length) throw new IOException("Short PUBLISH");
        if (!topic.equals(new String(b, 2, at - 2, StandardCharsets.UTF_8))) return null;
        if ((packet.flags & 0x06) != 0) at += 2;   // the packet id, at QoS 1 or 2
        if (at > b.length) throw new IOException("Short PUBLISH");
        return new String(Arrays.copyOfRange(b, at, b.length), StandardCharsets.UTF_8);
    }

    private static byte[] connect(String user, String password) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(body);
        text(d, "MQTT");
        d.writeByte(4);                         // 3.1.1
        d.writeByte(0x02 | 0x80 | 0x40);        // clean session, user name, password
        d.writeShort(30);
        text(d, "");                            // the broker picks the client id
        text(d, user);
        text(d, password);
        return packet(0x10, body.toByteArray());
    }

    private static byte[] subscribe(String topic) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(body);
        d.writeShort(1);
        text(d, topic);
        d.writeByte(0);                         // QoS 0: the retained copy, once
        return packet(0x82, body.toByteArray());
    }

    private static void text(DataOutputStream out, String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        if (b.length > 0xFFFF) throw new IOException("Too long");
        out.writeShort(b.length);
        out.write(b);
    }

    static byte[] packet(int header, byte[] body) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(header);
        int left = body.length;
        do {
            int digit = left % 128;
            left /= 128;
            out.write(left > 0 ? digit | 0x80 : digit);
        } while (left > 0);
        out.write(body, 0, body.length);
        return out.toByteArray();
    }

    private static final class Packet {
        final int type, flags;
        final byte[] body;

        private Packet(int header, byte[] body) {
            this.type = header >> 4;
            this.flags = header & 0x0F;
            this.body = body;
        }

        static Packet read(InputStream in) throws IOException {
            int header = octet(in), length = 0, shift = 0, digit;
            do {
                if (shift > 21) throw new IOException("Bad length");
                digit = octet(in);
                length |= (digit & 0x7F) << shift;
                shift += 7;
            } while ((digit & 0x80) != 0);
            if (length > MAX_PACKET) throw new IOException("Too large");
            byte[] body = new byte[length];
            for (int at = 0; at < length; ) {
                int n = in.read(body, at, length - at);
                if (n < 0) throw new EOFException();
                at += n;
            }
            return new Packet(header, body);
        }

        private static int octet(InputStream in) throws IOException {
            int b = in.read();
            if (b < 0) throw new EOFException();
            return b;
        }
    }
}
