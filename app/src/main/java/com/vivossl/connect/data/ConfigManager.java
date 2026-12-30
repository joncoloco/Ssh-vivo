package com.vivossl.connect.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vivossl.connect.model.ServerProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Compativel com o formato nativo .vsc.json E com APIs DTunnel/Conecta4G (config_mode: ssl_proxy).
 */
public class ConfigManager {
    public static final int FORMAT_VERSION = 1;
    public static final String FORMAT_ID = "vivo-ssl-connect-config";

    public static class ExportBundle {
        public String format = FORMAT_ID;
        public int version = FORMAT_VERSION;
        public long exportedAt = System.currentTimeMillis();
        public List<ServerProfile> profiles = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static String exportProfiles(List<ServerProfile> profiles, boolean stripSecrets) {
        ExportBundle bundle = new ExportBundle();
        for (ServerProfile p : profiles) {
            ServerProfile copy = p.copy();
            if (stripSecrets) {
                copy.sshPassword = "";
            }
            bundle.profiles.add(copy);
        }
        return GSON.toJson(bundle);
    }

    public static List<ServerProfile> importProfiles(String rawJson) throws IllegalArgumentException {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            throw new IllegalArgumentException("Arquivo de configuracao vazio.");
        }
        try {
            JsonElement root = JsonParser.parseString(rawJson.trim());
            if (!root.isJsonObject()) {
                throw new IllegalArgumentException("Formato JSON nao reconhecido.");
            }
            JsonObject obj = root.getAsJsonObject();

            // Formato DTunnel / API: { "status": 200, "data": { "results": [...] } }
            JsonArray results = null;
            if (obj.has("data") && obj.get("data").isJsonObject()) {
                JsonObject data = obj.getAsJsonObject("data");
                if (data.has("results") && data.get("results").isJsonArray()) {
                    results = data.getAsJsonArray("results");
                }
            } else if (obj.has("results") && obj.get("results").isJsonArray()) {
                results = obj.getAsJsonArray("results");
            }

            if (results != null && results.size() > 0) {
                List<ServerProfile> out = new ArrayList<>();
                for (JsonElement el : results) {
                    if (!el.isJsonObject()) continue;
                    out.add(fromDtunnelObject(el.getAsJsonObject()));
                }
                if (!out.isEmpty()) return sanitizeList(out);
            }

            // Formato nativo .vsc.json
            ExportBundle bundle = GSON.fromJson(obj, ExportBundle.class);
            if (bundle != null && bundle.profiles != null && !bundle.profiles.isEmpty()) {
                return sanitizeList(bundle.profiles);
            }

            // Objeto unico
            if (obj.has("proxy_hostname") || obj.has("config_mode")) {
                List<ServerProfile> single = new ArrayList<>();
                single.add(fromDtunnelObject(obj));
                return sanitizeList(single);
            }

            ServerProfile singleProfile = GSON.fromJson(obj, ServerProfile.class);
            if (singleProfile != null && singleProfile.host != null) {
                List<ServerProfile> out = new ArrayList<>();
                out.add(singleProfile);
                return sanitizeList(out);
            }
        } catch (Exception ex) {
            throw new IllegalArgumentException("JSON invalido: " + ex.getMessage());
        }
        throw new IllegalArgumentException("Nenhum perfil valido encontrado no arquivo.");
    }

    private static ServerProfile fromDtunnelObject(JsonObject o) {
        ServerProfile p = new ServerProfile();
        p.id = UUID.randomUUID().toString();
        p.name = str(o, "name", "Servidor Importado");
        p.description = str(o, "description", "");
        if (o.has("category") && o.get("category").isJsonObject()) {
            p.category = str(o.getAsJsonObject("category"), "name", "GERAL");
        } else {
            p.category = "GERAL";
        }
        String cfgMode = str(o, "config_mode", "ssl_proxy").toLowerCase();
        if ("ssl_proxy".equals(cfgMode) || "ssh_ssl".equals(cfgMode)) {
            p.mode = ServerProfile.MODE_SSH_SSL;
        } else if ("ssh_proxy".equals(cfgMode)) {
            p.mode = ServerProfile.MODE_SSH_PROXY;
        } else if ("ssh_direct".equals(cfgMode)) {
            p.mode = ServerProfile.MODE_SSH_DIRECT;
        } else if ("ssl_direct".equals(cfgMode)) {
            p.mode = ServerProfile.MODE_SSL_DIRECT;
        } else {
            p.mode = ServerProfile.MODE_SSH_SSL;
        }

        String serverHost = str(o, "server_hostname", "");
        String proxyHost = str(o, "proxy_hostname", "");
        String sni = str(o, "sni", "");
        int serverPort = port(o, "server_port", 443);
        int proxyPort = port(o, "proxy_port", serverPort);

        p.host = !proxyHost.isEmpty() ? proxyHost : (!serverHost.isEmpty() ? serverHost : sni);
        p.port = proxyPort;
        p.proxyHost = proxyHost;
        p.proxyPort = proxyPort;
        p.sshHost = serverHost;
        p.sshPort = serverPort;
        p.sshUser = str(o, "username", "");
        p.sshPassword = str(o, "password", "");
        p.sni = !sni.isEmpty() ? sni : serverHost;
        p.udpPort = str(o, "udp_port", "7300");
        p.primaryDns = str(o, "primary_dns_server", "8.8.8.8");
        p.secondaryDns = str(o, "secondary_dns_server", "8.8.4.4");
        p.payload = str(o, "payload", "").replace("Upgrade: websockt", "Upgrade: websocket");
        p.verifyTls = true;
        return p;
    }

    private static String str(JsonObject o, String key, String fallback) {
        if (o.has(key) && !o.get(key).isJsonNull()) {
            return o.get(key).getAsString().trim();
        }
        return fallback;
    }

    private static int port(JsonObject o, String key, int fallback) {
        try {
            if (o.has(key) && !o.get(key).isJsonNull()) {
                int v = o.get(key).getAsInt();
                if (v >= 1 && v <= 65535) return v;
            }
        } catch (Exception ignored) {}
        return fallback;
    }

    private static List<ServerProfile> sanitizeList(List<ServerProfile> input) {
        List<ServerProfile> valid = new ArrayList<>();
        for (ServerProfile p : input) {
            if (p == null) continue;
            if (p.id == null || p.id.trim().isEmpty()) {
                p.id = UUID.randomUUID().toString();
            }
            if (p.name == null || p.name.trim().isEmpty()) {
                p.name = "Servidor Importado";
            }
            if (p.category == null || p.category.trim().isEmpty()) {
                p.category = "GERAL";
            }
            if (p.mode == null || p.mode.trim().isEmpty()) {
                p.mode = ServerProfile.MODE_SSH_SSL;
            }
            if (p.port <= 0 || p.port > 65535) p.port = 443;
            if (p.sshPort <= 0 || p.sshPort > 65535) p.sshPort = 22;
            if (p.proxyPort <= 0 || p.proxyPort > 65535) p.proxyPort = 443;
            if (p.primaryDns == null || p.primaryDns.trim().isEmpty()) p.primaryDns = "8.8.8.8";
            if (p.secondaryDns == null || p.secondaryDns.trim().isEmpty()) p.secondaryDns = "8.8.4.4";
            valid.add(p);
        }
        return valid;
    }
}
