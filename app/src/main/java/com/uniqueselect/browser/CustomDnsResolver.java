package com.uniqueselect.browser;

import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Queries user-configured DNS-over-HTTPS (RFC 8484) or UDP port-53 DNS servers
 * to verify domain resolution and enforce DNS-level ad/tracker blocking.
 */
public final class CustomDnsResolver {
    public static final String MODE_SYSTEM = "system";
    public static final String DOH_CLOUDFLARE = "https://cloudflare-dns.com/dns-query";
    public static final String DOH_ADGUARD = "https://dns.adguard-dns.com/dns-query";
    public static final String DOH_QUAD9 = "https://dns.quad9.net/dns-query";
    public static final String DOH_GOOGLE = "https://dns.google/dns-query";

    private static final long CACHE_TTL_MS = 5 * 60 * 1000L;
    private static final Map<String, CacheEntry> CACHE = new ConcurrentHashMap<>();

    private static final class CacheEntry {
        final boolean blocked;
        final String resolvedIp;
        final long expiresAt;

        CacheEntry(boolean blocked, String resolvedIp, long expiresAt) {
            this.blocked = blocked;
            this.resolvedIp = resolvedIp;
            this.expiresAt = expiresAt;
        }
    }

    private CustomDnsResolver() {}

    public static void clearCache() {
        CACHE.clear();
    }

    public static String labelForEndpoint(String endpoint) {
        if (endpoint == null || endpoint.trim().isEmpty() || MODE_SYSTEM.equalsIgnoreCase(endpoint.trim())) {
            return "System Default";
        }
        String e = endpoint.trim();
        if (DOH_CLOUDFLARE.equalsIgnoreCase(e) || "1.1.1.1".equals(e)) return "Cloudflare";
        if (DOH_ADGUARD.equalsIgnoreCase(e) || "94.140.14.14".equals(e)) return "AdGuard DNS";
        if (DOH_QUAD9.equalsIgnoreCase(e) || "9.9.9.9".equals(e)) return "Quad9";
        if (DOH_GOOGLE.equalsIgnoreCase(e) || "8.8.8.8".equals(e)) return "Google DNS";
        if (e.startsWith("https://")) {
            try {
                String h = Uri.parse(e).getHost();
                if (h != null && !h.isEmpty()) return h;
            } catch (Exception ignored) {}
        }
        return e;
    }

    /**
     * Checks if the custom DNS server blocks the target host (returns NXDOMAIN or 0.0.0.0 / ::).
     */
    public static boolean isBlockedByCustomDns(String rawUrl, String dnsEndpoint) {
        if (dnsEndpoint == null || dnsEndpoint.trim().isEmpty()
                || MODE_SYSTEM.equalsIgnoreCase(dnsEndpoint.trim())) {
            return false;
        }
        String host = extractHost(rawUrl);
        if (host == null || host.isEmpty() || isSelfOrIp(host, dnsEndpoint)) {
            return false;
        }

        String cacheKey = dnsEndpoint.trim() + "|" + host;
        long now = System.currentTimeMillis();
        CacheEntry cached = CACHE.get(cacheKey);
        if (cached != null && now < cached.expiresAt) {
            return cached.blocked;
        }

        LookupResult res = resolveHost(host, dnsEndpoint.trim());
        CACHE.put(cacheKey, new CacheEntry(res.blocked, res.ip, now + CACHE_TTL_MS));
        return res.blocked;
    }

    public static LookupResult resolveHost(String host, String endpoint) {
        if (endpoint == null || endpoint.trim().isEmpty() || MODE_SYSTEM.equalsIgnoreCase(endpoint.trim())) {
            try {
                InetAddress addr = InetAddress.getByName(host);
                String ip = addr.getHostAddress();
                boolean blocked = isNullIp(ip);
                return new LookupResult(true, blocked, ip, "System Default");
            } catch (Exception e) {
                return new LookupResult(false, false, "", e.getMessage());
            }
        }

        String ep = endpoint.trim();
        byte[] query = buildDnsQueryPacket(host);
        byte[] response = null;
        if (ep.toLowerCase(Locale.US).startsWith("https://")) {
            response = queryDoh(ep, query);
        } else if (isIpLiteral(ep)) {
            response = queryUdpDns(ep, query);
        }
        if (response == null || response.length < 12) {
            return new LookupResult(false, false, "", "No response");
        }
        return parseDnsResponse(response);
    }

    public static final class LookupResult {
        public final boolean ok;
        public final boolean blocked;
        public final String ip;
        public final String note;

        LookupResult(boolean ok, boolean blocked, String ip, String note) {
            this.ok = ok;
            this.blocked = blocked;
            this.ip = ip == null ? "" : ip;
            this.note = note == null ? "" : note;
        }
    }

    private static byte[] queryDoh(String dohUrl, byte[] query) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(dohUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(1500);
            conn.setReadTimeout(1800);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/dns-message");
            conn.setRequestProperty("Accept", "application/dns-message");
            OutputStream os = conn.getOutputStream();
            os.write(query);
            os.flush();
            os.close();
            if (conn.getResponseCode() != 200) return null;
            InputStream is = conn.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[512];
            int n;
            while ((n = is.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            is.close();
            return bos.toByteArray();
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static byte[] queryUdpDns(String dnsIp, byte[] query) {
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            socket.setSoTimeout(1500);
            InetAddress server = InetAddress.getByName(dnsIp);
            DatagramPacket out = new DatagramPacket(query, query.length, server, 53);
            socket.send(out);
            byte[] buf = new byte[512];
            DatagramPacket in = new DatagramPacket(buf, buf.length);
            socket.receive(in);
            byte[] res = new byte[in.getLength()];
            System.arraycopy(buf, 0, res, 0, in.getLength());
            return res;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (socket != null) socket.close();
        }
    }

    private static byte[] buildDnsQueryPacket(String host) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // Transaction ID + standard recursive query flags (0x0100) + 1 question
        out.write(0x12); out.write(0x34);
        out.write(0x01); out.write(0x00);
        out.write(0x00); out.write(0x01);
        out.write(0x00); out.write(0x00);
        out.write(0x00); out.write(0x00);
        out.write(0x00); out.write(0x00);

        String[] labels = host.split("\\.");
        for (String label : labels) {
            if (label.isEmpty() || label.length() > 63) continue;
            byte[] bytes = label.getBytes();
            out.write(bytes.length);
            out.write(bytes, 0, bytes.length);
        }
        out.write(0x00); // root
        out.write(0x00); out.write(0x01); // QTYPE A
        out.write(0x00); out.write(0x01); // QCLASS IN
        return out.toByteArray();
    }

    private static LookupResult parseDnsResponse(byte[] p) {
        int rcode = p[3] & 0x0F;
        if (rcode == 3 || rcode == 5) {
            // NXDOMAIN or REFUSED (common DNS sinkhole responses)
            return new LookupResult(true, true, "0.0.0.0", "Blocked (NXDOMAIN)");
        }
        int qdCount = ((p[4] & 0xFF) << 8) | (p[5] & 0xFF);
        int anCount = ((p[6] & 0xFF) << 8) | (p[7] & 0xFF);
        int pos = 12;

        for (int i = 0; i < qdCount && pos < p.length; i++) {
            pos = skipName(p, pos);
            pos += 4;
        }
        for (int i = 0; i < anCount && pos + 10 < p.length; i++) {
            pos = skipName(p, pos);
            if (pos + 10 > p.length) break;
            int type = ((p[pos] & 0xFF) << 8) | (p[pos + 1] & 0xFF);
            int rdLen = ((p[pos + 8] & 0xFF) << 8) | (p[pos + 9] & 0xFF);
            pos += 10;
            if (pos + rdLen > p.length) break;
            if (type == 1 && rdLen == 4) {
                String ip = (p[pos] & 0xFF) + "." + (p[pos + 1] & 0xFF) + "."
                        + (p[pos + 2] & 0xFF) + "." + (p[pos + 3] & 0xFF);
                return new LookupResult(true, isNullIp(ip), ip, isNullIp(ip) ? "Blocked (0.0.0.0)" : "Resolved");
            }
            pos += rdLen;
        }
        return new LookupResult(true, false, "", "Resolved");
    }

    private static int skipName(byte[] p, int pos) {
        while (pos < p.length) {
            int len = p[pos] & 0xFF;
            if (len == 0) return pos + 1;
            if ((len & 0xC0) == 0xC0) return pos + 2;
            pos += 1 + len;
        }
        return pos;
    }

    private static boolean isNullIp(String ip) {
        return "0.0.0.0".equals(ip) || "127.0.0.1".equals(ip) || "::".equals(ip) || "::1".equals(ip);
    }

    private static String extractHost(String rawUrl) {
        if (rawUrl == null) return "";
        try {
            String h = Uri.parse(rawUrl).getHost();
            return h == null ? "" : h.toLowerCase(Locale.US);
        } catch (Exception e) {
            return "";
        }
    }

    private static boolean isIpLiteral(String s) {
        return s.matches("^\\d{1,3}(\\.\\d{1,3}){3}$");
    }

    private static boolean isSelfOrIp(String host, String endpoint) {
        if (isIpLiteral(host) || "localhost".equals(host)) return true;
        try {
            String epHost = Uri.parse(endpoint).getHost();
            if (epHost != null && host.equalsIgnoreCase(epHost)) return true;
        } catch (Exception ignored) {}
        return false;
    }
}
