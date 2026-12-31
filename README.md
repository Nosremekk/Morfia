<p align="center">
  <img src="docs/branding/logo/morfia-logo.svg" alt="Morfia Logo" width="96" height="96"/>
</p>

# Morfia — Multimedia Processing Studio

> **Última Release Pública:** [`v1.0.0-rc.1`](https://github.com/Nosremekk/Morfia/releases/tag/v1.0.0-rc.1) (Pre-release) · **Branch `main`:** melhorias pós-RC1 (estabilização de UI/fila, design system unificado e simplificação de fluxos)  
> **Projeto independente:** Morfia utiliza executáveis externos do FFmpeg e FFprobe e não é afiliado ou endossado pelo projeto FFmpeg.

---

## Português (Brasil)

### 1. Apresentação
**Morfia** é uma estação de trabalho multimídia desktop de código aberto (licença **MIT**), construída em **Java 25** e **JavaFX 24**, que oferece uma interface gráfica moderna, **local-first e 100% offline** para processamento de vídeo, áudio e imagens utilizando **FFmpeg** e **FFprobe** externos — sem telemetria e sem exigir interação direta com a linha de comando.

### 2. Principais Funcionalidades
Consulte a matriz detalhada em [docs/FEATURE_MATRIX.md](docs/FEATURE_MATRIX.md):

- **Hub Início e Produtividade Global:** tela inicial orientada ao objetivo com **Dropzone Inteligente** (oferece ações diretas ao soltar 1 arquivo ou *Juntar Vídeos* / *Fila em Lote* para 2+ arquivos), 6 atalhos rápidos, **Paleta de Comandos (`Ctrl+K`)**, atalhos `Ctrl+1..5`, notificações **Toast**, memória de janela/última pasta e barra lateral agrupada com contador dinâmico na Fila.
- **Modo Simples vs. Opções Avançadas:** configurações comuns em linguagem clara com **sticky footer** nas telas longas, **miniatura de vídeo**, **resumo legível de 1 linha**, **confirmação de sobrescrita inteligente** (`Salvar como (1)` / `Substituir` / `Cancelar`), tooltips educativos, salvar presets personalizados e `Opções Avançadas` recolhível.
- **Conversão e Compressão:** MP4, MKV e WebM com H.264 (`libx264`), H.265 (`libx265`), AAC, stream copy, perfis por objetivo (*WhatsApp/E-mail*, *Discord/Redes*, *Economizar Espaço*), comparativo antes/depois, ETA legível e botões `Abrir Arquivo` / `Abrir Pasta`.
- **Corte, Áudio, GIFs, Frames e Imagens:** corte instantâneo ou exato com **prévia visual de frames de início/fim** e **geração de proxy 640p**; extração/conversão de áudio com `loudnorm` EBU R128 em 1 ou 2 passagens assíncronas, **forma de onda PCM** e **prévia de áudio**; GIFs otimizados em 2 passagens com prévia do frame inicial; **extração periódica de frames** (por intervalo ou FPS); e aba dedicada **Converter Imagens** em lote (PNG, JPEG, WebP, BMP, TIFF).
- **Juntar Vídeos, Filtros, Legendas e Faixas/Informações:** detecção automática de modo em Juntar Vídeos com reordenação por drag-and-drop; motor tipado de filtros com campos dinâmicos, prévia Antes/Depois e sticky footer; legendas com controles contextuais e drag-and-drop inteligente; inspeção e remux de streams/metadados.
- **Fila Persistente, Histórico e Assistente em 3 Etapas:** opção **Iniciar fila automaticamente**, reordenação por drag-and-drop, drop de arquivos em lote, recuperação segura de tarefas `INTERRUPTED`, proteção ao fechar o aplicativo, central de diagnóstico sanitizada e assistente de configuração do FFmpeg enxuto em 3 etapas.
- **Design System Unificado:** temas escuro (*Morfia Workstation*) e claro (*Morfia Daylight*) com paridade completa via tokens CSS (`base.css` + Looked-Up Colors `-mf-*`), ícones vetoriais SVG (`IconHelper`) e zero emojis na interface.

### 3. Download e Instalação
Os pacotes da primeira Release Candidate ([`v1.0.0-rc.1`](https://github.com/Nosremekk/Morfia/releases/tag/v1.0.0-rc.1)) incluem runtime Java 25 e JavaFX 24 integrados:

- **Linux (`x86_64`):** `.tar.gz` portátil, `.rpm` (Fedora/RHEL) e `.deb` (Ubuntu 24.04/Debian).
- **Windows (`x86_64`):** `.zip` portátil, `.exe` e `.msi` (sem assinatura Authenticode).
- **macOS (`arm64`/`x86_64`):** compilação e testes aprovados em CI, mas instaladores `.dmg`/`.pkg` ficaram fora da RC1.

Para executar a distribuição portátil Linux:
```bash
tar -xzf morfia-1.0.0-rc.1-linux-x64.tar.gz
./morfia/bin/morfia
```
Verifique a integridade dos downloads usando o arquivo `SHA256SUMS` anexado à release:
```bash
sha256sum -c --ignore-missing SHA256SUMS
```

### 4. Configuração do FFmpeg
**Morfia não inclui nem baixa executáveis do FFmpeg ou FFprobe.** Instale-os no sistema conforme [docs/INSTALLATION.md](docs/INSTALLATION.md) e utilize o **Assistente FFmpeg** para detectar automaticamente ou apontar os binários. O aplicativo abre normalmente mesmo sem FFmpeg instalado, desabilitando apenas as ferramentas dependentes.

### 5. Build a partir do Código-Fonte
Pré-requisitos: **JDK 25+**, **Maven 3.9+**, **FFmpeg** e **FFprobe** (necessários para os testes de integração).
```bash
mvn clean compile
mvn clean test
mvn javafx:run
```

### 6. Arquitetura e Qualidade
- **Arquitetura Hexagonal Simplificada + MVVM** (`domain`, `application`, `infrastructure`, `ui`): domínio puro isolado de JavaFX; invocação de subprocessos exclusivamente via `ProcessBuilder(List<String>)` sem shell; operações de I/O e FFmpeg executadas fora da `JavaFX Application Thread`. Consulte [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) e [docs/UI_DESIGN_SYSTEM.md](docs/UI_DESIGN_SYSTEM.md).
- **Testes automatizados:** suíte JUnit 5 com **159 testes em 43 classes** (testes unitários de domínio e ViewModels, testes de integração com mídias sintéticas FFmpeg/FFprobe, testes de ciclo de vida/regressão e carregamento de todas as 14 telas FXML no toolkit real do JavaFX).

### 7. Limitações Conhecidas
- **macOS:** sem instalador nativo `.dmg`/`.pkg` distribuído na `v1.0.0-rc.1`.
- **Windows:** instaladores sem assinatura Authenticode comercial (Windows SmartScreen pode exibir aviso de editor desconhecido).
- **Aceleração por Hardware (`VAAPI`):** sondagem real em 3 níveis sem fallback silencioso; disponibilidade depende dos drivers e encoders do FFmpeg instalados no host.
- **Screenshots:** capturas de tela interativas ainda não foram adicionadas a `docs/screenshots/`.
- **Testes manuais multiplataforma:** validação interativa humana em Windows e Ubuntu permanece pendente conforme [docs/MULTIPLATFORM_VALIDATION.md](docs/MULTIPLATFORM_VALIDATION.md).

### 8. Contribuições, Licença e Avisos de Terceiros
- **Contribuições:** consulte [CONTRIBUTING.md](CONTRIBUTING.md) e [AGENTS.md](AGENTS.md).
- **Licença:** distribuído sob a **Licença MIT** (`Copyright (c) 2026 Emerson Vinicius Santos de Santana`). Consulte [LICENSE](LICENSE) e [docs/LICENSING.md](docs/LICENSING.md).
- **Terceiros:** consulte [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) para o inventário de dependências (OpenJDK 25, JavaFX 24, Jackson, SLF4J, Logback) e a separação jurídica dos executáveis externos FFmpeg/FFprobe.

---

## English

**Morfia** (*Multimedia Processing Studio*) is an open-source, local-first, 100% offline desktop multimedia workstation built with **Java 25** and **JavaFX 24** (Simplified Hexagonal Architecture + MVVM) for converting, compressing, trimming, merging, filtering, inspecting and batch-processing local media files using external **FFmpeg** and **FFprobe**.

- **Public Release Candidate:** [`v1.0.0-rc.1`](https://github.com/Nosremekk/Morfia/releases/tag/v1.0.0-rc.1) — Linux (`tar.gz`, `rpm`, `deb`) and Windows (`zip`, `exe`, `msi`) binaries with bundled Java 25 / JavaFX 24 runtime and `SHA256SUMS`.
- **No Bundled FFmpeg Binaries:** Users configure local FFmpeg and FFprobe binaries through the built-in Setup Wizard ([docs/INSTALLATION.md](docs/INSTALLATION.md)).
- **Unified Design System & Simple/Advanced UX:** Shared `base.css` with `-mf-*` tokens across dark (*Morfia Workstation*) and light (*Morfia Daylight*) themes, grouped navigation, goal-oriented home hub, and collapsible advanced controls.
- **Build & Test:** `mvn clean test` (159 automated tests across 43 test classes, including all 14 FXML views) and `mvn javafx:run`.
- **License:** [MIT License](LICENSE) (`Copyright (c) 2026 Emerson Vinicius Santos de Santana`). See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
