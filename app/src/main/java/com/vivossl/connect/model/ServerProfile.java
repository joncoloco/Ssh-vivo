package com.vivossl.connect.model;

import java.util.UUID;

public class ServerProfile {
    public static final String MODE_SSH_SSL = "SSH_SSL";
    public static final String MODE_SSH_PROXY = "SSH_PROXY";
    public static final String MODE_SSH_DIRECT = "SSH_DIRECT";
    public static final String MODE_SSL_DIRECT = "SSL_DIRECT";

    public String id;
    public String name;
    public String category;
    public String description;
    public String mode;
    public String host;
    public int port;
    public String sni;
    public String sshHost;
    public int sshPort;
    public String sshUser;
    public String sshPassword;
    public String proxyHost;
    public int proxyPort;
    public String udpPort;
    public String primaryDns;
    public String secondaryDns;
    public String payload;
    public boolean verifyTls;
    public long createdAt;
    public long updatedAt;

    public ServerProfile() {
        this.id = UUID.randomUUID().toString();
        this.name = "Novo Servidor";
        this.category = "OPERADORA VIVO";
        this.description = "";
        this.mode = MODE_SSH_SSL;
        this.host = "";
        this.port = 443;
        this.sni = "";
        this.sshHost = "";
        this.sshPort = 22;
        this.sshUser = "";
        this.sshPassword = "";
        this.proxyHost = "";
        this.proxyPort = 443;
        this.udpPort = "7300";
        this.primaryDns = "8.8.8.8";
        this.secondaryDns = "8.8.4.4";
        this.payload = "CONNECT [host_port] [protocol][crlf]Host: [sni][crlf]Connection: Keep-Alive[crlf][crlf]";
        this.verifyTls = true;
        long now = System.currentTimeMillis();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public ServerProfile copy() {
        ServerProfile c = new ServerProfile();
        c.id = this.id;
        c.name = this.name;
        c.category = this.category;
        c.description = this.description;
        c.mode = this.mode;
        c.host = this.host;
        c.port = this.port;
        c.sni = this.sni;
        c.sshHost = this.sshHost;
        c.sshPort = this.sshPort;
        c.sshUser = this.sshUser;
        c.sshPassword = this.sshPassword;
        c.proxyHost = this.proxyHost;
        c.proxyPort = this.proxyPort;
        c.udpPort = this.udpPort;
        c.primaryDns = this.primaryDns;
        c.secondaryDns = this.secondaryDns;
        c.payload = this.payload;
        c.verifyTls = this.verifyTls;
        c.createdAt = this.createdAt;
        c.updatedAt = this.updatedAt;
        return c;
    }

    public String getEffectiveHost() {
        if (MODE_SSH_DIRECT.equals(mode)) {
            return (sshHost != null && !sshHost.trim().isEmpty()) ? sshHost.trim() : safe(host);
        }
        if (MODE_SSH_PROXY.equals(mode) && proxyHost != null && !proxyHost.trim().isEmpty()) {
            return proxyHost.trim();
        }
        String h = safe(host);
        return h.isEmpty() ? safe(proxyHost) : h;
    }

    public int getEffectivePort() {
        if (MODE_SSH_DIRECT.equals(mode)) {
            return sshPort > 0 ? sshPort : port;
        }
        if (MODE_SSH_PROXY.equals(mode) && proxyPort > 0) {
            return proxyPort;
        }
        return port > 0 ? port : (proxyPort > 0 ? proxyPort : 443);
    }

    public String getEffectiveSni() {
        String trimmed = safe(sni);
        return trimmed.isEmpty() ? safe(host) : trimmed;
    }

    private static String safe(String v) {
        return v == null ? "" : v.trim();
    }
}
