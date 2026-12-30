package com.vivossl.connect.data;

import com.vivossl.connect.model.ServerProfile;

import java.util.ArrayList;
import java.util.List;

/**
 * Modelos ssl_proxy enviados pelo usuario (sem senhas).
 * Substitua o host de destino no payload/SSH pelo seu servidor autorizado antes de conectar.
 */
public final class PresetProfiles {
    private PresetProfiles() {}

    public static List<ServerProfile> defaults() {
        List<ServerProfile> list = new ArrayList<>();
        list.add(make("preset-vivo-1", "VIVO EASY OBRIGATORIO", "OPERADORA VIVO", "FUNCIONA EM ALGUNS DDS",
                "104.18.6.80", 443, "vivo360.vivo.com.br", "vivo360.vivo.com.br",
                "GET wss://vivo360.vivo.com.br/ HTTP/1.1[crlf]Host: js.netdoscria.online[crlf]Upgrade: Websocket[crlf]Connection: Keep-Alive[crlf][crlf]"));
        list.add(make("preset-vivo-2", "VIVO 02", "OPERADORA VIVO", "",
                "104.18.6.80", 443, "vivo360.vivo.com.br", "vivo360.vivo.com.br",
                "GET wss://vivo360.vivo.com.br/ HTTP/1.1[lf]Host: js.netdoscria.online[lf]Proxy-Connection: Keep-Alive[lf]User-Agent: [ua][lf]Connection: upgrade[lf]Upgrade: websocket[lf]Sec-Websocket-Extensions: superspeed[lf][lf]"));
        list.add(make("preset-vivo-3", "VIVO 03", "OPERADORA VIVO", "",
                "104.18.6.80", 443, "web.vivo.com.br", "web.vivo.com.br",
                "GET wss://web.vivo.com.br/ HTTP/1.1[crlf]Host: js.netdoscria.online[crlf]Upgrade: websocket[crlf][crlf]"));
        list.add(make("preset-vivo-4", "VIVO 04", "OPERADORA VIVO", "",
                "104.18.7.80", 443, "equipamentos01.vivo.com.br", "equipamentos01.vivo.com.br",
                "GET wss://equipamentos01.vivo.com.br/ HTTP/1.1[crlf]Host: js.netdoscria.online[crlf]Upgrade: websocket[crlf][crlf]"));

        list.add(make("preset-claro-1", "CLARO 01", "OPERADORA CLARO", "",
                "ct.livestream.com", 443, "ct.livestream.com", "",
                "GET wss://ct.livestream.com/ HTTP/1.1[crlf]Host: js.netdoscria.online[crlf]Upgrade: websocket[crlf][crlf]"));
        list.add(make("preset-claro-2", "CLARO 02", "OPERADORA CLARO", "",
                "br.corp.kaltura.com", 443, "br.corp.kaltura.com", "",
                "GET wss://br.corp.kaltura.com/ HTTP/1.1[crlf]Host: js.netdoscria.online[crlf]Upgrade: websocket[crlf][crlf]"));
        list.add(make("preset-claro-3", "CLARO 03", "OPERADORA CLARO", "",
                "communitystaging.kaltura.com", 443, "communitystaging.kaltura.com", "",
                "GET wss://communitystaging.kaltura.com/ HTTP/1.1[crlf]Host: js.netdoscria.online[crlf]Upgrade: websocket[crlf][crlf]"));

        list.add(make("preset-tim-1", "TIM 01", "OPERADORA TIM", "",
                "172.67.188.168", 443, "www.alura.com.br", "",
                "GET wss://www.alura.com.br HTTP/1.1[lf]Host: js.netdoscria.online[crlf]Upgrade: websocket[crlf][crlf]"));
        list.add(make("preset-tim-2", "TIM 02", "OPERADORA TIM", "",
                "172.64.147.215", 443, "empresas.alura.com.br", "js.netdoscria.online",
                "GET wss://empresas.alura.com.br HTTP/1.1[lf]Host: [app_host][crlf]Upgrade: websocket[crlf][crlf]"));
        list.add(make("preset-tim-3", "TIM 03", "OPERADORA TIM", "",
                "static.r4you.co", 443, "static.r4you.co", "js.netdoscria.online",
                "GET wss://static.r4you.co HTTP/1.1[lf]Host: [app_host][crlf]Upgrade: websocket[crlf][crlf]"));

        list.add(make("preset-oi-1", "OI 01", "OPERADORA OI", "",
                "104.16.53.91", 443, "www.hbogo.com.br", "",
                "GET wss://www.hbogo.com.br/ HTTP/1.1[lf]Host: js.netdoscria.online[lf]Proxy-Connection: Keep-Alive[lf]User-Agent: [ua][lf]Connection: upgrade[lf]Upgrade: websocket[lf]Sec-Websocket-Extensions: superspeed[lf][lf]"));
        list.add(make("preset-oi-2", "OI 02", "OPERADORA OI", "",
                "104.16.51.91", 443, "www.hbogo.com.br", "",
                "GET wss://www.hbogo.com.br/ HTTP/1.1[lf]Host: js.netdoscria.online[lf]Proxy-Connection: Keep-Alive[lf]User-Agent: [ua][lf]Connection: upgrade[lf]Upgrade: websocket[lf]Sec-Websocket-Extensions: superspeed[lf][lf]"));
        return list;
    }

    private static ServerProfile make(
            String id, String name, String category, String description,
            String proxyHost, int port, String sni, String sshHost, String payload
    ) {
        ServerProfile p = new ServerProfile();
        p.id = id;
        p.name = name;
        p.category = category;
        p.description = description;
        p.mode = ServerProfile.MODE_SSH_SSL;
        p.host = proxyHost;
        p.port = port;
        p.proxyHost = proxyHost;
        p.proxyPort = port;
        p.sni = sni;
        p.sshHost = sshHost;
        p.sshPort = port;
        p.udpPort = "7300";
        p.primaryDns = "8.8.8.8";
        p.secondaryDns = "8.8.4.4";
        p.payload = payload;
        p.verifyTls = true;
        return p;
    }
}
