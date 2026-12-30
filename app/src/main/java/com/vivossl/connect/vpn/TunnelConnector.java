package com.vivossl.connect.vpn;

import android.net.VpnService;

import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import com.vivossl.connect.model.ServerProfile;
import com.vivossl.connect.util.PayloadFormatter;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Estabelece conexoes reais SSL/TLS + SNI, Proxy HTTP CONNECT com payload e sessao SSH (JSch).
 */
public class TunnelConnector {
    public interface Logger {
        void log(String message);
    }

    private final VpnService vpnService;
    private final Logger logger;
    private final AtomicBoolean active = new AtomicBoolean(false);
    public final AtomicLong bytesIn = new AtomicLong(0);
    public final AtomicLong bytesOut = new AtomicLong(0);

    private Socket upstreamSocket;
    private ServerSocket bridgeServer;
    private Thread bridgeThread;
    private Session sshSession;
    private int localSocksPort = -1;

    public TunnelConnector(VpnService vpnService, Logger logger) {
        this.vpnService = vpnService;
        this.logger = logger;
    }

    public int getLocalSocksPort() {
        return localSocksPort;
    }

    public boolean connect(ServerProfile profile) throws Exception {
        active.set(true);
        String targetHost = profile.getEffectiveHost();
        int targetPort = profile.getEffectivePort();
        String sni = profile.getEffectiveSni();

        if (targetHost.isEmpty()) {
            throw new IllegalArgumentException("Host de destino vazio.");
        }

        logger.log("Abrindo socket TCP para " + targetHost + ":" + targetPort + "...");
        Socket raw = new Socket();
        if (!vpnService.protect(raw)) {
            logger.log("Aviso: VpnService.protect() retornou false.");
        }
        raw.connect(new InetSocketAddress(targetHost, targetPort), 10000);
        raw.setSoTimeout(30000);
        raw.setTcpNoDelay(true);

        boolean useTls = ServerProfile.MODE_SSH_SSL.equals(profile.mode)
                || ServerProfile.MODE_SSL_DIRECT.equals(profile.mode);

        if (useTls) {
            if (!profile.verifyTls) {
                logger.log("Aviso: verificacao estrita de certificado TLS desativada pelo usuario.");
            }
            logger.log("Iniciando handshake TLS com SNI: " + (sni.isEmpty() ? targetHost : sni));
            SSLSocketFactory factory = ConnectivityTester.createSocketFactory(profile.verifyTls);
            SSLSocket ssl = (SSLSocket) factory.createSocket(raw, sni.isEmpty() ? targetHost : sni, targetPort, true);
            SSLParameters params = ssl.getSSLParameters();
            if (!sni.isEmpty()) {
                params.setServerNames(Collections.singletonList(new SNIHostName(sni)));
            }
            if (profile.verifyTls) {
                params.setEndpointIdentificationAlgorithm("HTTPS");
            }
            ssl.setSSLParameters(params);
            ssl.startHandshake();
            logger.log("TLS OK: " + ssl.getSession().getProtocol() + " (" + ssl.getSession().getCipherSuite() + ")");
            upstreamSocket = ssl;
        } else {
            upstreamSocket = raw;
        }

        if (ServerProfile.MODE_SSH_PROXY.equals(profile.mode)
                || (ServerProfile.MODE_SSH_SSL.equals(profile.mode)
                && profile.payload != null && !profile.payload.trim().isEmpty()
                && profile.payload.contains("CONNECT"))) {
            sendPayloadHandshake(upstreamSocket, profile);
        }

        boolean useSsh = !ServerProfile.MODE_SSL_DIRECT.equals(profile.mode);
        if (useSsh) {
            if (profile.sshUser == null || profile.sshUser.trim().isEmpty()) {
                throw new IllegalArgumentException("Usuario SSH obrigatorio para este modo.");
            }
            int bridgePort = startLocalBridge(upstreamSocket);
            logger.log("Ponte loopback local iniciada em 127.0.0.1:" + bridgePort);

            JSch jsch = new JSch();
            sshSession = jsch.getSession(profile.sshUser.trim(), "127.0.0.1", bridgePort);
            sshSession.setPassword(profile.sshPassword == null ? "" : profile.sshPassword);
            sshSession.setConfig("StrictHostKeyChecking", "no");
            sshSession.setConfig("PreferredAuthentications", "password,keyboard-interactive");
            sshSession.setTimeout(15000);
            logger.log("Autenticando sessao SSH...");
            sshSession.connect(15000);
            logger.log("Sessao SSH autenticada: " + sshSession.getServerVersion());
        } else {
            logger.log("Canal SSL/TLS direto estabelecido.");
        }

        return true;
    }

    private void sendPayloadHandshake(Socket socket, ServerProfile profile) throws IOException {
        String expanded = PayloadFormatter.expand(profile.payload, profile);
        if (expanded.isEmpty()) return;

        logger.log("Enviando payload/cabecalhos HTTP...");
        OutputStream out = socket.getOutputStream();
        byte[] payloadBytes = expanded.getBytes(StandardCharsets.UTF_8);
        out.write(payloadBytes);
        out.flush();
        bytesOut.addAndGet(payloadBytes.length);

        BufferedInputStream in = new BufferedInputStream(socket.getInputStream());
        StringBuilder headerBuf = new StringBuilder();
        int prev = -1;
        int cur;
        while ((cur = in.read()) != -1 && headerBuf.length() < 4096) {
            headerBuf.append((char) cur);
            bytesIn.addAndGet(1);
            if (headerBuf.length() >= 4 && headerBuf.toString().endsWith("\r\n\r\n")) {
                break;
            }
            if (prev == '\n' && cur == '\n') {
                break;
            }
            prev = cur;
        }
        String firstLine = headerBuf.toString().split("\r?\n")[0];
        logger.log("Resposta do servidor: " + firstLine);
        if (!firstLine.contains("200") && !firstLine.contains("101")) {
            throw new IOException("Handshake HTTP rejeitado: " + firstLine);
        }
    }

    private int startLocalBridge(Socket remote) throws IOException {
        bridgeServer = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        int port = bridgeServer.getLocalPort();
        bridgeThread = new Thread(() -> {
            try (Socket local = bridgeServer.accept()) {
                Thread t1 = new Thread(() -> pipe(local, remote, bytesOut), "vivo-tx");
                Thread t2 = new Thread(() -> pipe(remote, local, bytesIn), "vivo-rx");
                t1.start();
                t2.start();
                t1.join();
                t2.join();
            } catch (Exception ignored) {
            }
        }, "vivo-ssh-bridge");
        bridgeThread.setDaemon(true);
        bridgeThread.start();
        return port;
    }

    private void pipe(Socket src, Socket dst, AtomicLong counter) {
        byte[] buf = new byte[16384];
        try {
            InputStream in = src.getInputStream();
            OutputStream out = dst.getOutputStream();
            int n;
            while (active.get() && (n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                out.flush();
                counter.addAndGet(n);
            }
        } catch (IOException ignored) {
        }
    }

    public void close() {
        active.set(false);
        try { if (sshSession != null) sshSession.disconnect(); } catch (Exception ignored) {}
        try { if (bridgeServer != null) bridgeServer.close(); } catch (Exception ignored) {}
        try { if (upstreamSocket != null) upstreamSocket.close(); } catch (Exception ignored) {}
        sshSession = null;
        bridgeServer = null;
        upstreamSocket = null;
        localSocksPort = -1;
    }
}
