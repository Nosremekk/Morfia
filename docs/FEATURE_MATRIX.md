# Matriz de Funcionalidades — Morfia (`FEATURE_MATRIX.md`)

Classificação honesta das capacidades presentes no repositório, separando funcionalidades estáveis na interface, parciais/experimentais e itens planejados.

| Módulo / Funcionalidade | Estado | Observações Técnicas |
| :--- | :---: | :--- |
| **Inspeção de Mídia (FFprobe JSON)** | **Estável (UI + Backend)** | Extrai formato, duração, bitrate, vídeo, áudio, legendas, capítulos e outros streams |
| **Conversor Universal (MP4 / MKV / WebM)** | **Estável (UI + Backend)** | Modo Simples + `Opções Avançadas e Logs` recolhível, sticky footer, miniatura de vídeo, resumo legível, ETA formatado, sobrescrita inteligente, salvar preset personalizado e `Abrir Arquivo`/`Abrir Pasta` |
| **Redução de Tamanho (Compressão)** | **Estável (UI + Backend)** | Perfis por objetivo (*WhatsApp/E-mail*, *Discord/Redes*, *Economizar Espaço*), sticky footer, drag-and-drop, miniatura, resumo legível, sobrescrita inteligente e `Reverter Padrão` |
| **Ferramentas de Áudio, `loudnorm` e Forma de Onda PCM** | **Estável (UI + Backend)** | MP3, AAC, FLAC, WAV, ganho, canais, sample rate, EBU R128 em 1 ou 2 passagens assíncronas, forma de onda PCM em `Canvas` e prévia de áudio (`MediaPreviewService`) |
| **Corte de Vídeo (Instantâneo e Exato) + Prévia de Frames** | **Estável (UI + Backend)** | Stream copy preservando extensão compatível e recodificação exata, campo de destino editável, prévia visual de frame de início/fim (`FilterPreviewService`) e geração de proxy rápido 640p (`MediaPreviewService`) |
| **GIF Animado em 2 Passagens, Captura e Extração Periódica de Frames** | **Estável (UI + Backend)** | `palettegen`/`paletteuse` ativo por padrão, prévia do frame inicial, captura única e **Extração Periódica de Frames** (`PeriodicFramesOperation`) por intervalo ou FPS |
| **Conversão em Lote de Imagens (`ImageConversionOperation`)** | **Estável (UI + Backend)** | Aba dedicada **Converter Imagens** em `tools.fxml`: PNG, JPEG, WebP, BMP, TIFF, qualidade, redimensionamento, preservação de transparência e drag-and-drop em lote |
| **Juntar Vídeos (Concatenação)** | **Estável (UI + Backend)** | Detecção automática de compatibilidade (união instantânea vs ajuste automático), reordenação por drag-and-drop e tooltips educativos |
| **Legendas (Extração, Incorporação e Burn-in)** | **Estável (UI + Backend)** | Controles contextuais dinâmicos por ação, drag-and-drop inteligente (vídeo ou legenda), `Reverter Padrão`, flags e deslocamento temporal |
| **Motor Tipado de Filtros e Preview Antes/Depois** | **Estável (UI + Backend)** | Sticky footer, parâmetros dinâmicos por filtro, debounce com descarte de obsoletos, `Limpar / Reverter`, drag-and-drop e proteção de RAM em `reverse` |
| **Faixas e Informações (Streams e Metadados)** | **Estável (UI + Backend)** | Seleção/reordenação por índice global, drag-and-drop, tooltips e edição/limpeza seletiva de tags sem recodificar |
| **Biblioteca / Workspace Compartilhado e Dropzone Inteligente** | **Estável (UI + Backend)** | Dropzone no Início com ações diretas para 1 arquivo ou lote/junção para 2+ arquivos; importação de arquivos/pastas com memória da última pasta (`UiPreferences`) |
| **Fila Persistente, Auto-Início, Histórico e Diagnósticos** | **Estável (UI + Backend)** | Progresso normalizado `0..100%`, opção **Iniciar fila automaticamente**, reordenação por drag-and-drop, drop de arquivos em lote, contador na sidebar, recuperação `INTERRUPTED`, proteção ao fechar app e diagnóstico sanitizado |
| **Produtividade Global (Toasts, Paleta `Ctrl+K`, Atalhos e Janela)** | **Estável (UI + Backend)** | Notificações Toast discretas, Paleta de Comandos `Ctrl+K`, atalhos `Ctrl+1..5`, memória de tamanho/maximização da janela (`UiPreferences`) |
| **Assistente de Configuração FFmpeg (3 etapas)** | **Estável (UI + Backend)** | Fluxo enxuto em 3 etapas (Detecção Automática → Seleção Manual/Instalação → Teste e Conclusão); abre o app mesmo sem FFmpeg |
| **Temas Escuro (*Workstation*) e Claro (*Daylight*)** | **Estável (UI + Backend)** | Arquitetura unificada `base.css` + 41 tokens `-mf-*` com paridade completa e tema aplicado em diálogos |
| **Internacionalização (`pt_BR` / `en`)** | **Parcial** | Interface principal unificada em português (`pt_BR`), `FXMLLoader` integrado a `I18n.getBundle()` com recarga de views (`reloadLocalizedViews()`); migração de todas as strings restantes de FXML para chaves `%...` segue em evolução |
| **Aceleração por Hardware (`VAAPI`)** | **Experimental / Dependente de Hardware** | Sondagem real em 3 níveis sem fallback silencioso; no Fedora padrão (`mesa-va-drivers`) reporta `hardwareFunctional=false` com precisão |
| **Distribuição Windows e macOS** | **Parcial (CI)** | Windows `x64` possui binários publicados na `v1.0.0-rc.1` (smoke test em CI, validação manual pendente); macOS `arm64` passa em CI de build/testes, mas empacotamento `.dmg`/`.pkg` está pendente |
