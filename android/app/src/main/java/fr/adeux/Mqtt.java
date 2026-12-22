package fr.adeux;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Client MQTT 3.1.1 minimal (QoS 0), sans aucune bibliothèque externe. */
final class Mqtt {
    interface Listener { void up(); void message(String topic, byte[] data) throws Exception; }

    private volatile Socket sock;
    private volatile boolean closed;
    private OutputStream out;

    /** Bloque jusqu'à la fin de la connexion. À lancer dans un fil dédié. */
    void run(String host, int port, boolean tls, String id, String[] topics, Listener l) throws Exception {
        Socket s = new Socket();
        sock = s;
        try {
            if (closed) return;
            s.connect(new InetSocketAddress(host, port), 8000);
            s.setSoTimeout(12000);
            s.setTcpNoDelay(true);
            if (tls) {
                SSLSocket t = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(s, host, port, true);
                SSLParameters p = t.getSSLParameters();
                p.setEndpointIdentificationAlgorithm("HTTPS");
                t.setSSLParameters(p);
                t.startHandshake();
                sock = s = t;
                if (closed) return;
            }
            synchronized (this) { out = s.getOutputStream(); }
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            str(b, "MQTT"); b.write(4); b.write(2); b.write(0); b.write(90); str(b, id);
            packet(0x10, b.toByteArray());
            int idle = 0;
            while (!closed) {
                int h;
                try {
                    h = in.read();
                } catch (SocketTimeoutException e) {
                    if (++idle > 1) throw e;
                    packet(0xC0, new byte[0]);
                    continue;
                }
                if (h < 0) throw new IOException("fin");
                idle = 0;
                int n = 0, m = 1, x;
                do { x = in.readUnsignedByte(); n += (x & 127) * m; m *= 128; } while ((x & 128) != 0);
                if (n > 4_000_000) throw new IOException("trop gros");
                byte[] d = new byte[n];
                in.readFully(d);
                int k = h >> 4;
                if (k == 2) {
                    if (d[1] != 0) throw new IOException("refus " + d[1]);
                    b.reset(); b.write(0); b.write(1);
                    for (String t : topics) { str(b, t); b.write(0); }
                    packet(0x82, b.toByteArray());
                    s.setSoTimeout(40000);
                    l.up();
                } else if (k == 3) {
                    int tl = (d[0] & 255) << 8 | (d[1] & 255), at = 2 + tl + (((h >> 1) & 3) != 0 ? 2 : 0);
                    l.message(new String(d, 2, tl, StandardCharsets.UTF_8), java.util.Arrays.copyOfRange(d, at, d.length));
                }
            }
        } finally {
            close();
        }
    }

    void publish(String topic, byte[] data, boolean retain) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(data.length + 64);
        str(b, topic);
        b.write(data, 0, data.length);
        packet(retain ? 0x31 : 0x30, b.toByteArray());
    }

    void close() {
        closed = true;
        Socket s = sock;
        if (s != null) try { s.close(); } catch (IOException ignored) { }
    }

    private static void str(ByteArrayOutputStream b, String s) {
        byte[] x = s.getBytes(StandardCharsets.UTF_8);
        b.write(x.length >> 8); b.write(x.length); b.write(x, 0, x.length);
    }

    private synchronized void packet(int h, byte[] body) throws IOException {
        if (out == null) throw new IOException("pas connecté");
        ByteArrayOutputStream b = new ByteArrayOutputStream(body.length + 5);
        b.write(h);
        int n = body.length;
        do { int x = n % 128; n >>= 7; b.write(n > 0 ? x | 128 : x); } while (n > 0);
        b.write(body, 0, body.length);
        out.write(b.toByteArray());
        out.flush();
    }
}
