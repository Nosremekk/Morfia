# Matriz de Funcionalidades — Morfia (`FEATURE_MATRIX.md`)

Classificação honesta das capacidades presentes no repositório, separando funcionalidades estáveis na interface, parciais/experimentais, disponíveis apenas no domínio/backend e itens planejados.

| Módulo / Funcionalidade | Estado | Observações Técnicas |
| :--- | :---: | :--- |
| **Inspeção de Mídia (FFprobe JSON)** | **Estável (UI + Backend)** | Extrai formato, duração, bitrate, vídeo, áudio, legendas, capítulos e outros streams |
| **Conversor Universal (MP4 / MKV / WebM)** | **Estável (UI + Backend)** | Modo Simples + `Opções Avançadas e Logs` recolhível; H.264/H.265, AAC, stream copy, CRF com legenda intuitiva, `Abrir Arquivo` / `Abrir Pasta` |
| **Redução de Tamanho (Compressão)** | **Estável (UI + Backend)** | Perfis por objetivo (*WhatsApp/E-mail*, *Discord/Redes*, *Economizar Espaço*), comparativo antes/depois, controles técnicos em `Opções Avançadas` |
| **Ferramentas de Áudio e `loudnorm`** | **Estável (UI + Backend)** | MP3, AAC, FLAC, WAV, ganho, canais, sample rate, EBU R128 em 1 ou 2 passagens assíncronas |
| **Corte de Vídeo (Instantâneo e Exato)** | **Estável (UI + Backend)** | Stream copy preservando extensão compatível e recodificação exata; validação explícita de timestamps |
| **GIF Animado em 2 Passagens e Captura de Frame** | **Estável (UI + Backend)** | `palettegen`/`paletteuse` ativo por padrão e extração de frame único |
| **Juntar Vídeos (Concatenação)** | **Estável (UI + Backend)** | Detecção automática de compatibilidade (união instantânea vs ajuste automático com normalização e `anullsrc`) |
| **Legendas (Extração, Incorporação e Burn-in)** | **Estável (UI + Backend)** | Controles contextuais dinâmicos por ação, flags e deslocamento temporal |
| **Motor Tipado de Filtros e Preview Antes/Depois** | **Estável (UI + Backend)** | Parâmetros dinâmicos por filtro, debounce com descarte de obsoletos, proteção de RAM em `reverse` |
| **Faixas e Informações (Streams e Metadados)** | **Estável (UI + Backend)** | Seleção/reordenação por índice global e edição/limpeza seletiva de tags sem recodificar |
| **Biblioteca / Workspace Compartilhado** | **Estável (UI + Backend)** | Importação de arquivos/pastas, drag-and-drop, busca e envio para ferramentas |
| **Fila Persistente, Histórico e Recuperação** | **Estável (UI + Backend)** | Progresso normalizado `0..100%`, persistência completa em disco, contador na sidebar, recuperação `INTERRUPTED`, proteção ao fechar app e diagnóstico sanitizado |
| **Assistente de Configuração FFmpeg (9 etapas)** | **Estável (UI + Backend)** | Abre o aplicativo mesmo sem FFmpeg, desabilitando ferramentas dependentes desde a inicialização |
| **Temas Escuro (*Workstation*) e Claro (*Daylight*)** | **Estável (UI + Backend)** | Arquitetura unificada `base.css` + 41 tokens `-mf-*` com paridade completa e tema aplicado em diálogos |
| **Internacionalização (`pt_BR` / `en`)** | **Parcial** | Interface principal unificada em português (`pt_BR`) sem mistura de idiomas; alternância ao vivo atualiza a navegação, enquanto a troca completa de todos os textos internos de FXML para inglês via `ResourceBundle` segue planejada |
| **Aceleração por Hardware (`VAAPI`)** | **Experimental / Dependente de Hardware** | Sondagem real em 3 níveis sem fallback silencioso; no Fedora padrão (`mesa-va-drivers`) reporta `hardwareFunctional=false` com precisão |
| **Extração Periódica de Frames (`PeriodicFramesOperation`)** | **Backend / Domínio (sem tela dedicada na UI)** | Operação implementada e testada no domínio/integração; integração visual em tela dedicada pendente |
| **Conversão em Lote de Imagens (`ImageConversionOperation`)** | **Backend / Domínio (sem tela dedicada na UI)** | Operação implementada e testada para PNG/JPEG/WebP/BMP/TIFF; integração visual pendente |
| **Preview de Vídeo Proxy e Forma de Onda PCM (`MediaPreviewService`)** | **Backend / Serviço (sem tela conectada na UI)** | Serviço implementado e testado via FFmpeg + `SourceDataLine`; ainda não conectado aos controllers de UI |
| **Distribuição Windows e macOS** | **Parcial (CI)** | Windows `x64` possui binários publicados na `v1.0.0-rc.1` (smoke test em CI, validação manual pendente); macOS `arm64` passa em CI de build/testes, mas empacotamento `.dmg`/`.pkg` está pendente |
