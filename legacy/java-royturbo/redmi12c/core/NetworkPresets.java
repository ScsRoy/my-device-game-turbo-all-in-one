package com.royturbo.redmi12c.core;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/**
 * Curated low-latency DNS providers and real non-root TCP port 53 RTT probe.
 */
public final class NetworkPresets {

    public static class DnsServer {
        public final String name;
        public final String ipv4;
        public final String hostname;
        public int lastPingMs = -1;

        public DnsServer(String name, String ipv4, String hostname) {
            this.name = name;
            this.ipv4 = ipv4;
            this.hostname = hostname;
        }
    }

    private NetworkPresets() {}

    public static List<DnsServer> createServers() {
        List<DnsServer> list = new ArrayList<>();
        list.add(new DnsServer("Cloudflare Gaming", "1.1.1.1", "1dot1dot1dot1.cloudflare-dns.com"));
        list.add(new DnsServer("Google DNS", "8.8.8.8", "dns.google"));
        list.add(new DnsServer("Quad9 Secured", "9.9.9.9", "dns.quad9.net"));
        list.add(new DnsServer("OpenDNS Fast", "208.67.222.222", "dns.opendns.com"));
        list.add(new DnsServer("AdGuard DNS", "94.140.14.14", "dns.adguard-dns.com"));
        return list;
    }

    /**
     * Measures real TCP handshake latency to port 53 (DNS) without root or ICMP issues.
     * Returns -1 on timeout/offline.
     */
    public static int probeLatencyMs(String ip, int timeoutMs) {
        Socket socket = null;
        try {
            long start = System.nanoTime();
            socket = new Socket();
            socket.connect(new InetSocketAddress(ip, 53), timeoutMs);
            long elapsedNs = System.nanoTime() - start;
            return (int) Math.max(1, elapsedNs / 1_000_000L);
        } catch (Exception e) {
            return -1;
        } finally {
            if (socket != null) {
                try {
                    socket.close();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
