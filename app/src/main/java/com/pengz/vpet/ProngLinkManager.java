package com.pengz.vpet;

import org.json.JSONObject;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.UUID;

/**
 * C-Type Prong Connection Manager between Galaxy Watch Ultra and Galaxy S25 Ultra.
 * Supports:
 * 1) Real-time UDP Wi-Fi / Hotspot LAN Auto-Discovery (Port 42770) for synchronized Battle & Mutual Jogress!
 * 2) Offline 4-Hex C-Type Prong Code encoding (Monster Index + Power Bonus + Super Hits) when offline!
 */
public class ProngLinkManager {

    public static final int PORT = 42770;

    public static class PeerPacket {
        public String senderId;
        public String mode; // "BATTLE_PENC", "BATTLE_DMC", "JOGRESS"
        public String slug;
        public String attribute;
        public int power;
        public int superHits;
        public long seed;
    }

    public interface LinkListener {
        void onPeerConnected(PeerPacket peer);
    }

    private final String selfId = UUID.randomUUID().toString().substring(0, 8);
    private volatile boolean active = false;
    private DatagramSocket socket;

    public void startSession(final PeerPacket myOffer, final LinkListener listener) {
        stopSession();
        active = true;
        new Thread(() -> {
            try {
                socket = new DatagramSocket(PORT);
                socket.setBroadcast(true);
                socket.setSoTimeout(450);

                JSONObject json = new JSONObject();
                json.put("id", selfId);
                json.put("mode", myOffer.mode);
                json.put("slug", myOffer.slug);
                json.put("attr", myOffer.attribute);
                json.put("pwr", myOffer.power);
                json.put("sh", myOffer.superHits);
                json.put("seed", myOffer.seed);
                byte[] payload = json.toString().getBytes(StandardCharsets.UTF_8);

                long startMs = System.currentTimeMillis();
                byte[] rxBuf = new byte[1024];
                while (active && (System.currentTimeMillis() - startMs) < 25000L) {
                    // Broadcast offer to all local subnet broadcast addresses
                    broadcastBytes(socket, payload);

                    // Listen for peer offer
                    try {
                        DatagramPacket pkt = new DatagramPacket(rxBuf, rxBuf.length);
                        socket.receive(pkt);
                        String msg = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                        JSONObject rx = new JSONObject(msg);
                        String peerId = rx.optString("id", "");
                        String peerMode = rx.optString("mode", "");
                        if (!peerId.isEmpty() && !selfId.equals(peerId) && myOffer.mode.equals(peerMode)) {
                            // Reply directly 3 times so peer also receives before we close
                            DatagramPacket reply = new DatagramPacket(payload, payload.length, pkt.getAddress(), PORT);
                            for (int k = 0; k < 3; k++) {
                                socket.send(reply);
                            }
                            PeerPacket peer = new PeerPacket();
                            peer.senderId = peerId;
                            peer.mode = peerMode;
                            peer.slug = rx.getString("slug");
                            peer.attribute = rx.optString("attr", "Vaccine");
                            peer.power = rx.optInt("pwr", 100);
                            peer.superHits = rx.optInt("sh", 3);
                            peer.seed = rx.optLong("seed", 12345L);
                            active = false;
                            if (listener != null) {
                                listener.onPeerConnected(peer);
                            }
                            break;
                        }
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception ignored) {
            } finally {
                closeQuietly();
            }
        }).start();
    }

    private void broadcastBytes(DatagramSocket sock, byte[] data) {
        try {
            sock.send(new DatagramPacket(data, data.length, InetAddress.getByName("255.255.255.255"), PORT));
        } catch (Exception ignored) {
        }
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    InetAddress bcast = ia.getBroadcast();
                    if (bcast != null) {
                        try {
                            sock.send(new DatagramPacket(data, data.length, bcast, PORT));
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    public void stopSession() {
        active = false;
        closeQuietly();
    }

    private void closeQuietly() {
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Encodes a 16-bit offline C-Type Prong Code (4 Hex chars: 0..9, A..F):
     * bits 15..10: monster order index (0..57)
     * bits 9..3:   bonus power (0..63)
     * bits 2..0:   superHits (0..5)
     */
    public static String encodeOfflineCode(int monsterOrderIndex, int powerBonus, int superHits) {
        int idx = Math.max(0, Math.min(63, monsterOrderIndex));
        int bns = Math.max(0, Math.min(63, powerBonus));
        int sh = Math.max(0, Math.min(5, superHits));
        int val = (idx << 10) | (bns << 3) | sh;
        return String.format("%04X", val & 0xFFFF);
    }

    public static PeerPacket decodeOfflineCode(GameDatabase db, String hex4, String mode) {
        try {
            int val = Integer.parseInt(hex4.trim(), 16) & 0xFFFF;
            int idx = (val >> 10) & 0x3F;
            int bns = (val >> 3) & 0x3F;
            int sh = val & 0x07;
            if (idx >= db.order.size()) return null;
            String slug = db.order.get(idx);
            GameDatabase.MonsterDef def = db.monsters.get(slug);
            if (def == null) return null;
            PeerPacket p = new PeerPacket();
            p.senderId = "CODE";
            p.mode = mode;
            p.slug = slug;
            p.attribute = def.attribute;
            p.power = def.power + bns;
            p.superHits = Math.min(5, sh);
            p.seed = val * 2654435761L;
            return p;
        } catch (Exception e) {
            return null;
        }
    }
}
