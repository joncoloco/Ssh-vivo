# VIVO SSL CONNECT (Android Project)

Projeto Android real baseado nos seus arquivos `build.gradle` (AGP 8.7.3), `gradle.properties` e `settings.gradle`, configurado para **Android 16 (API 36)** / Motorola Edge 50 Pro.

## Funcionalidades Implementadas
- Interface escura Material 3 inspirada no HTTP Injector.
- `VivoVpnService` real estendendo `android.net.VpnService` com `foregroundServiceType="specialUse"` (compatível com Android 14–16), `VpnService.protect()`, `addDisallowedApplication()`, notificação persistente e monitoramento de velocidade/tráfego (`TrafficStats`).
- `TunnelConnector` com socket TLS/SSL real e **SNI explícito** (`SNIHostName`), suporte a proxy HTTP `CONNECT` com payload expandido (`[host]`, `[port]`, `[host_port]`, `[sni]`, `[protocol]`, `[ua]`, `[crlf]`, `[lf]`, `[cr]`) e sessão SSH real via `com.github.mwiede:jsch:0.2.21`.
- `ConnectivityTester` real com medição de latência TCP, handshake TLS/SNI, leitura do certificado X.509 e sonda HTTP.
- Cadastro de múltiplos servidores (`ServersActivity` + `ProfileStore`).
- Importação/exportação `.vsc.json` via Storage Access Framework compatível diretamente com o painel web (omite senhas por padrão ao exportar).
- Histórico persistente de conexões, testes, importações e exportações (`HistoryActivity`).

> **Nota técnica importante:** Em VPNs L3 completas (roteamento de pacotes IP de todos os apps do dispositivo para um túnel SOCKS5/SSH), costuma-se integrar um binário nativo NDK como `hev-socks5-tunnel` ou `badvpn-tun2socks`. Este projeto já entrega o `VpnService`, interface TUN, TLS/SNI, Proxy/Payload e sessão SSH autenticada em Java puro para compilar facilmente sem depender de toolchain NDK; caso deseje roteamento L3 completo de outros aplicativos, integre o `hev-socks5-tunnel` dentro de `VivoVpnService`.

## Como gerar o `VIVO_SSL_CONNECT.apk`

### Opção 1 — Android Studio (mais rápido no PC)
1. Extraia o ZIP e abra a pasta no **Android Studio (Ladybug ou mais recente)**.
2. Aguarde a sincronização do Gradle (`Gradle 8.11.1` / `AGP 8.7.3` / `compileSdk 36`).
3. Conecte o Motorola Edge 50 Pro ou clique em **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. O APK gerado estará em `app/build/outputs/apk/debug/app-debug.apk` (renomeie para `VIVO_SSL_CONNECT.apk` se quiser).

### Opção 2 — GitHub Actions (compilação na nuvem, sem Android Studio)
1. Crie um repositório no GitHub e envie todos os arquivos deste ZIP (incluindo a pasta oculta `.github/workflows/build-apk.yml`).
2. Abra a aba **Actions** → selecione **Build VIVO_SSL_CONNECT APK** → **Run workflow**.
3. Ao terminar, baixe o artefato **VIVO_SSL_CONNECT**, contendo o arquivo `VIVO_SSL_CONNECT.apk`.
