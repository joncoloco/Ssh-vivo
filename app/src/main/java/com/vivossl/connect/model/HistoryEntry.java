package com.vivossl.connect.model;

import java.util.UUID;

public class HistoryEntry {
    public String id;
    public String profileName;
    public String host;
    public int port;
    public String sni;
    public String mode;
    public String action;
    public boolean success;
    public String detail;
    public long latencyMs;
    public long bytesIn;
    public long bytesOut;
    public long timestamp;

    public HistoryEntry() {
        this.id = UUID.randomUUID().toString();
        this.timestamp = System.currentTimeMillis();
    }

    public static HistoryEntry create(
            ServerProfile profile,
            String action,
            boolean success,
            String detail,
            long latencyMs,
            long bytesIn,
            long bytesOut
    ) {
        HistoryEntry e = new HistoryEntry();
        e.profileName = profile != null ? profile.name : "Sem nome";
        e.host = profile != null ? profile.getEffectiveHost() : "";
        e.port = profile != null ? profile.getEffectivePort() : 0;
        e.sni = profile != null ? profile.getEffectiveSni() : "";
        e.mode = profile != null ? profile.mode : "";
        e.action = action;
        e.success = success;
        e.detail = detail == null ? "" : detail;
        e.latencyMs = latencyMs;
        e.bytesIn = bytesIn;
        e.bytesOut = bytesOut;
        return e;
    }
}
