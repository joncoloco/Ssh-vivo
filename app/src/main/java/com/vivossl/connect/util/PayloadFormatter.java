package com.vivossl.connect.util;

import com.vivossl.connect.model.ServerProfile;

public final class PayloadFormatter {
    private static final String DEFAULT_UA = "VivoSSLConnect/1.0 (Android)";

    private PayloadFormatter() {}

    public static String expand(String template, ServerProfile profile) {
        if (template == null || template.isEmpty()) {
            return "";
        }
        String host = profile.sshHost != null && !profile.sshHost.trim().isEmpty()
                ? profile.sshHost.trim()
                : safe(profile.host);
        int targetPort = profile.sshPort > 0 ? profile.sshPort : profile.port;
        String hostPort = host + ":" + targetPort;
        String sni = profile.getEffectiveSni();

        return template
                .replace("[host_port]", hostPort)
                .replace("[app_host]", host)
                .replace("[host]", host)
                .replace("[port]", String.valueOf(targetPort))
                .replace("[sni]", sni)
                .replace("[protocol]", "HTTP/1.1")
                .replace("[ua]", DEFAULT_UA)
                .replace("[crlf]", "\r\n")
                .replace("[lf]", "\n")
                .replace("[cr]", "\r");
    }

    private static String safe(String v) {
        return v == null ? "" : v.trim();
    }
}
