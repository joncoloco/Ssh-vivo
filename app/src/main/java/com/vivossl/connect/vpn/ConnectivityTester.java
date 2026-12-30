package com.vivossl.connect.vpn;

import com.vivossl.connect.model.ServerProfile;
import com.vivossl.connect.util.PayloadFormatter;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Collections;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

public class ConnectivityTester {
    public static class TestResult {
        public boolean ok;
        public long tcpLatencyMs = -1;
        public long tlsLatencyMs = -1;
        public String tlsProtocol = "";
        public String cipherSuite = "";
        public String certSubject = "";
        public String certIssuer = "";
        public String httpStatus = "";
        public String message = "";
    }

    public static TestResult run(ServerProfile profile) {
        TestResult result = new TestResult();
        String targetHost = profile.getEffectiveHost();
        int targetPort = profile.getEffectivePort();
        String sni = profile.getEffectiveSni();

        if (targetHost.isEmpty()) {
            result.ok = false;
            result.message = "Informe um host ou endereco de proxy valido.";
            return result;
        }

        long t0 = System.currentTimeMillis();
        try (Socket raw = new Socket()) {
            raw.connect(new InetSocketAddress(targetHost, targetPort), 7000);
            raw.setSoTimeout(7000);
            result.tcpLatencyMs = System.currentTimeMillis() - t0;

            boolean useTls = ServerProfile.MODE_SSH_SSL.equals(profile.mode)
                    || ServerProfile.MODE_SSL_DIRECT.equals(profile.mode);

            if (useTls) {
                long t1 = System.currentTimeMillis();
                SSLSocketFactory factory = createSocketFactory(profile.verifyTls);
                try (SSLSocket ssl = (SSLSocket) factory.createSocket(raw, sni, targetPort, true)) {
                    SSLParameters params = ssl.getSSLParameters();
                    if (!sni.isEmpty()) {
                        params.setServerNames(Collections.singletonList(new SNIHostName(sni)));
                    }
                    if (profile.verifyTls) {
                        params.setEndpointIdentificationAlgorithm("HTTPS");
                    }
                    ssl.setSSLParameters(params);
                    ssl.setSoTimeout(7000);
                    ssl.startHandshake();
                    result.tlsLatencyMs = System.currentTimeMillis() - t1;

                    SSLSession session = ssl.getSession();
                    result.tlsProtocol = session.getProtocol();
                    result.cipherSuite = session.getCipherSuite();
                    Certificate[] certs = session.getPeerCertificates();
                    if (certs.length > 0 && certs[0] instanceof X509Certificate) {
                        X509Certificate x509 = (X509Certificate) certs[0];
                        result.certSubject = x509.getSubjectX500Principal().getName();
                        result.certIssuer = x509.getIssuerX500Principal().getName();
                    }
                    result.ok = true;
                    result.message = "TCP + TLS/SNI estabelecido com sucesso.";
                }
            } else if (ServerProfile.MODE_SSH_PROXY.equals(profile.mode)) {
                String payload = PayloadFormatter.expand(profile.payload, profile);
                if (!payload.isEmpty()) {
                    OutputStream out = raw.getOutputStream();
                    out.write(payload.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    BufferedReader reader = new BufferedReader(new InputStreamReader(raw.getInputStream(), StandardCharsets.UTF_8));
                    String statusLine = reader.readLine();
                    result.httpStatus = statusLine != null ? statusLine : "";
                }
                result.ok = true;
                result.message = result.httpStatus.isEmpty()
                        ? "Proxy TCP alcancavel."
                        : "Proxy respondeu: " + result.httpStatus;
            } else {
                result.ok = true;
                result.message = "Servidor TCP/SSH alcancavel.";
            }
        } catch (Exception e) {
            result.ok = false;
            result.message = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        return result;
    }

    public static SSLSocketFactory createSocketFactory(boolean verifyTls) throws Exception {
        if (verifyTls) {
            return (SSLSocketFactory) SSLSocketFactory.getDefault();
        }
        TrustManager[] insecure = new TrustManager[]{
                new X509TrustManager() {
                    @Override public void checkClientTrusted(X509Certificate[] c, String a) {}
                    @Override public void checkServerTrusted(X509Certificate[] c, String a) {}
                    @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                }
        };
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(null, insecure, new java.security.SecureRandom());
        return ctx.getSocketFactory();
    }
}
