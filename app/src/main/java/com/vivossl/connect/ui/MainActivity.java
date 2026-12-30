package com.vivossl.connect.ui;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.vivossl.connect.R;
import com.vivossl.connect.data.ConfigManager;
import com.vivossl.connect.data.HistoryManager;
import com.vivossl.connect.data.ProfileStore;
import com.vivossl.connect.databinding.ActivityMainBinding;
import com.vivossl.connect.model.HistoryEntry;
import com.vivossl.connect.model.ServerProfile;
import com.vivossl.connect.util.TrafficFormatter;
import com.vivossl.connect.vpn.ConnectivityTester;
import com.vivossl.connect.vpn.VivoVpnService;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private static final String[] MODES = new String[]{
            ServerProfile.MODE_SSH_SSL,
            ServerProfile.MODE_SSH_PROXY,
            ServerProfile.MODE_SSH_DIRECT,
            ServerProfile.MODE_SSL_DIRECT
    };

    private ActivityMainBinding binding;
    private ProfileStore profileStore;
    private HistoryManager historyManager;
    private ServerProfile currentProfile;
    private boolean isConnectedOrConnecting = false;
    private final StringBuilder logBuffer = new StringBuilder();
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss", Locale.US);

    private final ActivityResultLauncher<Intent> vpnPermLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    launchVpnService();
                } else {
                    appendLog("Permissao VPN recusada pelo usuario.");
                }
            });

    private final ActivityResultLauncher<String> notifPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) {
                    appendLog("Aviso: permissao de notificacao negada.");
                }
            });

    private final ActivityResultLauncher<String[]> importLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                try (InputStream is = getContentResolver().openInputStream(uri);
                     BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line).append('\n');
                    }
                    List<ServerProfile> imported = ConfigManager.importProfiles(sb.toString());
                    List<ServerProfile> existing = profileStore.getAll();
                    existing.addAll(0, imported);
                    profileStore.saveAll(existing);
                    profileStore.setActiveId(imported.get(0).id);
                    currentProfile = imported.get(0);
                    bindProfile(currentProfile);
                    appendLog("Importados " + imported.size() + " perfis com sucesso.");
                    historyManager.add(HistoryEntry.create(currentProfile, "IMPORT", true, imported.size() + " perfil(is)", -1, 0, 0));
                } catch (Exception e) {
                    appendLog("Erro ao importar: " + e.getMessage());
                    Toast.makeText(this, "Falha ao importar: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });

    private final ActivityResultLauncher<String> exportLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"), uri -> {
                if (uri == null) return;
                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    saveFieldsToProfile();
                    List<ServerProfile> all = profileStore.getAll();
                    if (all.isEmpty()) {
                        all = new ArrayList<>();
                        all.add(currentProfile);
                    }
                    String json = ConfigManager.exportProfiles(all, true);
                    os.write(json.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                    appendLog("Exportados " + all.size() + " perfis (senhas omitidas por seguranca).");
                    historyManager.add(HistoryEntry.create(currentProfile, "EXPORT", true, all.size() + " perfil(is)", -1, 0, 0));
                } catch (Exception e) {
                    appendLog("Erro ao exportar: " + e.getMessage());
                }
            });

    private final BroadcastReceiver vpnReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (VivoVpnService.BROADCAST_LOG.equals(action)) {
                appendLog(intent.getStringExtra(VivoVpnService.EXTRA_MESSAGE));
            } else if (VivoVpnService.BROADCAST_STATE.equals(action)) {
                String state = intent.getStringExtra(VivoVpnService.EXTRA_STATE);
                String msg = intent.getStringExtra(VivoVpnService.EXTRA_MESSAGE);
                updateConnectionUi(state, msg);
            } else if (VivoVpnService.BROADCAST_STATS.equals(action)) {
                long rxSpeed = intent.getLongExtra(VivoVpnService.EXTRA_RX_SPEED, 0);
                long txSpeed = intent.getLongExtra(VivoVpnService.EXTRA_TX_SPEED, 0);
                long rxTotal = intent.getLongExtra(VivoVpnService.EXTRA_RX_TOTAL, 0);
                long txTotal = intent.getLongExtra(VivoVpnService.EXTRA_TX_TOTAL, 0);
                binding.tvSpeed.setText("↓ " + TrafficFormatter.formatSpeed(rxSpeed) + "   ↑ " + TrafficFormatter.formatSpeed(txSpeed));
                binding.tvTraffic.setText("RX " + TrafficFormatter.formatBytes(rxTotal) + " · TX " + TrafficFormatter.formatBytes(txTotal));
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        profileStore = new ProfileStore(this);
        historyManager = new HistoryManager(this);

        ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, MODES
        );
        binding.spinnerMode.setAdapter(modeAdapter);

        currentProfile = profileStore.getActiveOrFirst();
        bindProfile(currentProfile);

        binding.btnConnect.setOnClickListener(v -> onConnectClicked());
        binding.btnDisconnect.setOnClickListener(v -> onDisconnectClicked());
        binding.btnTest.setOnClickListener(v -> onTestClicked());
        binding.btnSave.setOnClickListener(v -> {
            saveFieldsToProfile();
            appendLog("Perfil salvo: " + currentProfile.name);
            Toast.makeText(this, "Servidor salvo", Toast.LENGTH_SHORT).show();
        });
        binding.btnServers.setOnClickListener(v -> startActivity(new Intent(this, ServersActivity.class)));
        binding.btnHistory.setOnClickListener(v -> startActivity(new Intent(this, HistoryActivity.class)));
        binding.btnImport.setOnClickListener(v -> importLauncher.launch(new String[]{"application/json", "text/plain", "*/*"}));
        binding.btnExport.setOnClickListener(v -> exportLauncher.launch("vivo-ssl-connect.vsc.json"));

        requestNotificationPermissionIfNeeded();
        appendLog("VIVO SSL CONNECT pronto. Configure um servidor autorizado e teste antes de conectar.");
    }

    @Override
    protected void onResume() {
        super.onResume();
        currentProfile = profileStore.getActiveOrFirst();
        bindProfile(currentProfile);

        IntentFilter filter = new IntentFilter();
        filter.addAction(VivoVpnService.BROADCAST_LOG);
        filter.addAction(VivoVpnService.BROADCAST_STATE);
        filter.addAction(VivoVpnService.BROADCAST_STATS);
        ContextCompat.registerReceiver(this, vpnReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    @Override
    protected void onPause() {
        try {
            unregisterReceiver(vpnReceiver);
        } catch (Exception ignored) {
        }
        super.onPause();
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    private void bindProfile(ServerProfile p) {
        if (p == null) return;
        binding.etName.setText(p.name);
        binding.etHost.setText(p.host);
        binding.etPort.setText(String.valueOf(p.port));
        binding.etSni.setText(p.sni);
        binding.etSshHost.setText(p.sshHost);
        binding.etSshPort.setText(String.valueOf(p.sshPort));
        binding.etSshUser.setText(p.sshUser);
        binding.etSshPassword.setText(p.sshPassword);
        binding.etProxyHost.setText(p.proxyHost);
        binding.etProxyPort.setText(String.valueOf(p.proxyPort));
        binding.etPayload.setText(p.payload);
        binding.cbVerifyTls.setChecked(p.verifyTls);
        for (int i = 0; i < MODES.length; i++) {
            if (MODES[i].equals(p.mode)) {
                binding.spinnerMode.setSelection(i);
                break;
            }
        }
    }

    private void saveFieldsToProfile() {
        if (currentProfile == null) currentProfile = new ServerProfile();
        currentProfile.name = textOf(binding.etName, "Novo Servidor");
        currentProfile.mode = MODES[binding.spinnerMode.getSelectedItemPosition()];
        currentProfile.host = textOf(binding.etHost, "");
        currentProfile.port = parsePort(textOf(binding.etPort, "443"), 443);
        currentProfile.sni = textOf(binding.etSni, "");
        currentProfile.sshHost = textOf(binding.etSshHost, "");
        currentProfile.sshPort = parsePort(textOf(binding.etSshPort, "22"), 22);
        currentProfile.sshUser = textOf(binding.etSshUser, "");
        currentProfile.sshPassword = textOf(binding.etSshPassword, "");
        currentProfile.proxyHost = textOf(binding.etProxyHost, "");
        currentProfile.proxyPort = parsePort(textOf(binding.etProxyPort, "8080"), 8080);
        currentProfile.payload = textOf(binding.etPayload, "");
        currentProfile.verifyTls = binding.cbVerifyTls.isChecked();
        profileStore.upsert(currentProfile);
    }

    private void onConnectClicked() {
        saveFieldsToProfile();
        if (currentProfile.getEffectiveHost().isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Host obrigatorio")
                    .setMessage("Preencha o host/servidor antes de conectar.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        Intent prepare = VpnService.prepare(this);
        if (prepare != null) {
            vpnPermLauncher.launch(prepare);
        } else {
            launchVpnService();
        }
    }

    private void launchVpnService() {
        Intent intent = new Intent(this, VivoVpnService.class).setAction(VivoVpnService.ACTION_CONNECT);
        ContextCompat.startForegroundService(this, intent);
        updateConnectionUi(VivoVpnService.STATE_CONNECTING, "Estabelecendo conexao...");
    }

    private void onDisconnectClicked() {
        Intent intent = new Intent(this, VivoVpnService.class).setAction(VivoVpnService.ACTION_DISCONNECT);
        startService(intent);
        updateConnectionUi(VivoVpnService.STATE_DISCONNECTED, "Desconectado");
    }

    private void onTestClicked() {
        saveFieldsToProfile();
        binding.btnTest.setEnabled(false);
        appendLog("Testando conectividade para " + currentProfile.getEffectiveHost() + ":" + currentProfile.getEffectivePort() + "...");

        ServerProfile snapshot = currentProfile.copy();
        new Thread(() -> {
            ConnectivityTester.TestResult r = ConnectivityTester.run(snapshot);
            historyManager.add(HistoryEntry.create(snapshot, "TEST", r.ok, r.message, r.tcpLatencyMs, 0, 0));
            runOnUiThread(() -> {
                binding.btnTest.setEnabled(true);
                if (r.ok) {
                    appendLog("TESTE OK · TCP " + r.tcpLatencyMs + " ms"
                            + (r.tlsLatencyMs >= 0 ? " · TLS " + r.tlsLatencyMs + " ms (" + r.tlsProtocol + ")" : ""));
                    if (!r.certSubject.isEmpty()) appendLog("Certificado: " + r.certSubject);
                    if (!r.httpStatus.isEmpty()) appendLog("HTTP: " + r.httpStatus);
                } else {
                    appendLog("TESTE FALHOU · " + r.message);
                }
            });
        }).start();
    }

    private void updateConnectionUi(String state, String message) {
        if (VivoVpnService.STATE_CONNECTED.equals(state)) {
            isConnectedOrConnecting = true;
            binding.tvStatus.setText("CONECTADO");
            binding.tvStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_green));
            binding.btnConnect.setEnabled(false);
            binding.btnDisconnect.setEnabled(true);
        } else if (VivoVpnService.STATE_CONNECTING.equals(state)) {
            isConnectedOrConnecting = true;
            binding.tvStatus.setText("CONECTANDO");
            binding.tvStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_amber));
            binding.btnConnect.setEnabled(false);
            binding.btnDisconnect.setEnabled(true);
        } else if (VivoVpnService.STATE_ERROR.equals(state)) {
            isConnectedOrConnecting = false;
            binding.tvStatus.setText("ERRO");
            binding.tvStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_red));
            binding.btnConnect.setEnabled(true);
            binding.btnDisconnect.setEnabled(false);
        } else {
            isConnectedOrConnecting = false;
            binding.tvStatus.setText("DESCONECTADO");
            binding.tvStatus.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            binding.btnConnect.setEnabled(true);
            binding.btnDisconnect.setEnabled(false);
        }
        if (message != null && !message.isEmpty()) {
            binding.tvStatusDetail.setText(message);
        }
    }

    private void appendLog(String msg) {
        if (msg == null) return;
        String line = "[" + timeFmt.format(new Date()) + "] " + msg + "\n";
        logBuffer.append(line);
        if (logBuffer.length() > 16000) {
            logBuffer.delete(0, 4000);
        }
        binding.tvLog.setText(logBuffer.toString());
        binding.scrollLog.post(() -> binding.scrollLog.fullScroll(View.FOCUS_DOWN));
    }

    private static String textOf(android.widget.EditText et, String fallback) {
        CharSequence cs = et.getText();
        String s = cs != null ? cs.toString().trim() : "";
        return s.isEmpty() ? fallback : s;
    }

    private static int parsePort(String s, int fallback) {
        try {
            int p = Integer.parseInt(s);
            return (p >= 1 && p <= 65535) ? p : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
