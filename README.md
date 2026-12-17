# Circadia — App Android (APK)

> *Saúde visual em ritmo com o sol.*

Aplicativo Android do **Circadia** que cuida do seu ciclo circadiano ajustando
automaticamente a **cor** e a **iluminação** da tela ao longo do dia — do
branco-azulado da manhã ao âmbar de vela da madrugada, no estilo f.lux.

📦 **APK pronto:** `dist/app-debug.apk` (6,2 MB — instale direto no celular)

---

## ✨ Funcionalidades

| Recurso | Descrição |
|---|---|
| 🌗 **Curva circadiana automática** | Temperatura de cor de 1 800 K a 6 500 K seguindo a hora do dia (a mesma curva calibrada no protótipo web) |
| ☀️ **Segue o sol real** | Nascer e pôr do sol calculados para a sua localização (NOAA/SunCalc) — com fallback manual de horários |
| 🎛 **Intensidade ajustável** | Slider de 0 a 100 % que interpola a curva até o branco neutro |
| 💡 **Brilho automático** | Opcional: ajusta o brilho do sistema junto com a curva de luz |
| 🌙 **Sombra noturna extra** | Escurecimento adicional entre 22h e 5h |
| 🖐 **Modo manual** | Fixa qualquer Kelvin de 1 800 a 6 500 constantemente |
| 🔔 **Notificação de status** | Foreground service com Kelvin atual, fase do dia e ação de pausar |
| 🚀 **100 % automático** | Reinicia sozinho após boot/atualização do app |
| 🎨 **Dial ao vivo** | Mostrador de 24 h com a cor de cada hora, igual ao site |

## 📱 Requisitos

- Android 7.0 (API 24) ou superior
- Permissão de **sobrepor a tela** (`SYSTEM_ALERT_WINDOW`) — essencial
- Permissão de **notificações** (Android 13+)
- Permissão de **ajustar brilho** (`WRITE_SETTINGS`) — opcional
- Permissão de **localização** — opcional, para seguir o sol real

## 🛠 Como compilar

### Opção A — Instalar o APK pronto

1. Copie `dist/app-debug.apk` para o seu celular
2. Toque no arquivo e permita "fontes desconhecidas" (na primeira vez)
3. Abra o Circadia e conceda a permissão de sobrepor a tela

### Opção B — Android Studio (recomendado para desenvolver)

1. Abra o Android Studio → **File → Open** → selecione a pasta `circadia-android`
2. Aguarde o Gradle sincronizar
3. **Build → Build App Bundle(s) / APK(s) → Build APK(s)**
4. O APK estará em `app/build/outputs/apk/debug/app-debug.apk`

### Opção C — Linha de comando

```bash
# Requer JDK 17+ e o Android SDK (ANDROID_HOME configurado)
cd circadia-android
./gradlew assembleDebug

# APK gerado em app/build/outputs/apk/debug/app-debug.apk
# (ou no diretório de build customizado, se configurado)
```

> **Sem Android SDK?** Instale o [cmdline-tools](https://developer.android.com/studio#command-line-tools-only) e rode:
> ```bash
> sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"
> ```

### APK de release (assine antes de publicar)

```bash
# Gere uma chave uma vez:
keytool -genkey -v -keystore circadia.keystore -alias circadia \
        -keyalg RSA -keysize 2048 -validity 10000

# Configure no gradle.properties:
# CIRCADIA_STORE_FILE=circadia.keystore
# CIRCADIA_STORE_PASSWORD=sua_senha
# CIRCADIA_KEY_ALIAS=circadia
# CIRCADIA_KEY_PASSWORD=sua_senha

./gradlew assembleRelease
```

## 🤖 Build automático (GitHub Actions)

O workflow em `.github/workflows/build-apk.yml` compila o APK em cada push
e publica o artefato baixável na aba **Actions → Artifacts**.

1. Faça push deste repositório para o GitHub
2. Abra a aba **Actions** do repositório
3. Baixe o artefato `circadia-debug-apk`

Para release assinado, adicione os secrets `CIRCADIA_STORE_FILE` (base64 do
`.keystore`), `CIRCADIA_STORE_PASSWORD`, `CIRCADIA_KEY_ALIAS` e
`CIRCADIA_KEY_PASSWORD` em **Settings → Secrets → Actions**.

## 📐 Arquitetura

```
app/src/main/java/com/circadia/app/
├── CircadiaApp.kt              # Application
├── MainActivity.kt             # UI: dial, sliders, permissões
├── core/
│   ├── CircadianCurve.kt       # hora → Kelvin + brilho (curva calibrada)
│   ├── Sun.kt                  # nascer/pôr do sol (NOAA simplificado)
│   └── Prefs.kt                # preferências + resolução de agenda
├── service/
│   └── FilterService.kt        # foreground service + overlay de cor
├── ui/
│   └── DialView.kt             # mostrador circadiano customizado
└── boot/
    └── BootReceiver.kt         # reinicia após reboot/atualização
```

**Como funciona o filtro:** o `FilterService` roda como foreground service e
adiciona uma `View` transparente via `WindowManager` (`TYPE_APPLICATION_OVERLAY`)
por cima de toda a tela. A cada 30 s ele recalcula a curva, interpola a cor
(transição de 400 ms) e repinta a camada — sem tocar no conteúdo dos outros
apps, apenas sobrepondo uma luz colorida, exatamente como o f.lux.

## 🗺 Roadmap (próximas versões)

- [ ] Curva por latitude com época do ano (equação do tempo completa)
- [ ] Widget do dial + tile rápido (Quick Settings)
- [ ] Modo "não incomodar" ao dormir (apagar overlay no horário)
- [ ] Sincronização de preferências entre dispositivos
- [ ] Versão desktop (Windows/macOS/Linux) — já prevista no produto
- [ ] Perfil por dia útil × fim de semana

## 📄 Licença

Projeto de portfólio — Circadia © 2026.
