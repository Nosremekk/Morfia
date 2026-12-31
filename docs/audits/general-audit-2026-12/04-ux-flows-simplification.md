# 04 — Auditoria de Fluxos de Usuário Final e Simplificação de UX (`ux-simplifier`)

Auditoria baseada na inspeção direta dos 14 FXMLs em `src/main/resources/com/ffmpegstudio/views/` e seus respectivos Controllers/ViewModels/Models sob a ótica de um usuário final comum.

---

## 1. Mapeamento das 6 Jornadas Mais Comuns do Usuário Final

### Jornada 1: Converter um vídeo (ex.: MKV/MOV → MP4 compatível)
- **Arquivos:** `dashboard.fxml`, `converter.fxml`, `ConverterController.java`, `VideoCodecOption.java`.
- **Fricções:**
  1. Arrastar um vídeo no Dashboard abre o `converter.fxml` diretamente sem perguntar o objetivo.
  2. Mistura de inglês e português na tela (`"Target Container"`, `"Quality / CRF"`, `"Convert Now"` ao lado de `"Carregar Preset..."` e `"Adicionar à Fila"`).
  3. 6 seletores técnicos visíveis ao mesmo tempo; **armadilha do CRF (`0` a `51`)** sem explicação (leigo arrasta para a direita achando que é melhor qualidade e destrói o vídeo).
  4. Preview de comando FFmpeg e console de logs ficam abertos permanentemente consumindo a tela.
  5. **Sem botão "Abrir Pasta" ou "Abrir Arquivo"** após concluir a conversão.

### Jornada 2: Comprimir vídeo para enviar (WhatsApp/Discord) ou economizar espaço
- **Arquivos:** `compression.fxml`, `CompressionController.java`, `ConversionPreset.java`.
- **Fricções:**
  1. Duplicidade confusa com `converter.fxml` (que também oferece presets de compressão).
  2. Perfis falam em jargão (`"Leve (Alta Qualidade, CRF 22)"`) em vez de objetivo real (WhatsApp/Discord/Espaço).
  3. Excesso de controles avançados expostos logo abaixo dos perfis + caixa de comando FFmpeg.
  4. **Ponto positivo a manter:** o bloco `resultBox` (Tamanho Original → Comprimido, badge `-50%` e `Abrir Pasta...`) deve virar padrão em todas as telas.

### Jornada 3: Cortar um trecho de vídeo (Trim)
- **Arquivos:** `tools.fxml`, `ToolsController.java`, `ToolsViewModel.java`.
- **Fricções:**
  1. Escondido dentro de `Ferramentas` → aba `Corte de Vídeo (Trim)`.
  2. **Corte "no escuro":** sem prévia de frame nem timeline (exige abrir o vídeo em player externo e digitar `00:00:00.000` manualmente).
  3. Empurra jargão (`Stream Copy (-c copy)` vs `keyframe (I-frame)`).
  4. **Sem campo de destino (`txtOutputPath`)** — grava silenciosamente na pasta padrão.

### Jornada 4: Extrair áudio / MP3 de um vídeo
- **Arquivos:** `tools.fxml`, `converter.fxml`, `queue.fxml`.
- **Fricções:** tripla redundância (Converter, Ferramentas e Fila); aba Áudio expõe 7 parâmetros técnicos simultâneos (incluindo `EBU R128 Loudnorm`) para uma tarefa simples; sem campo de destino.

### Jornada 5: Criar um GIF animado
- **Arquivos:** `tools.fxml`.
- **Fricções:** escondido na 3ª aba dividindo espaço vertical com `Captura de Frame Estático`; jargão `palettegen/paletteuse` exposto em subtítulo e checkbox (quando deveria ser padrão invisível); sem prévia do instante inicial e sem campo de destino.

### Jornada 6: Juntar vídeos (Concatenação)
- **Arquivos:** `main-layout.fxml`, `concat.fxml`, `ConcatOperation.java`.
- **Fricções:** nome técnico `"Concatenação"` em vez de `"Juntar Vídeos"`; obriga o usuário a escolher entre `Stream Copy` e `Normalização + Recodificação` quando `ConcatOperation.validateFastCompatibility()` já sabe detectar automaticamente e decidir pelo usuário.

---

## 2. Principais Geradores de Confusão na Interface Atual

1. **Menu lateral inflado com 13 itens planos** sem hierarquia e com "portuglês" nas telas internas.
2. **Tela inicial (`dashboard.fxml`) voltada para diagnóstico de sistema** (`VIDEO ENCODERS`, `AUDIO ENCODERS`, `HW ACCELERATION`, `AV FILTERS`) em vez de ações do usuário.
3. **Telas com UX de protótipo técnico:**
   - `tools.fxml` como "gaveta" de 4 ferramentas sem destino nem prévia.
   - `filters.fxml` com 4 campos genéricos (`Param 1..4`) para 28 filtros.
   - `subtitles.fxml` exibindo todos os campos simultaneamente, mesmo os irrelevantes para a ação selecionada.
   - `settings.fxml` misturando preferências básicas com listas de encoders/filtros e `/dev/dri`; `setup-wizard.fxml` com 9 etapas burocráticas fixas no menu.
4. **Dualidade confusa `Biblioteca` vs seletores individuais** (com 3 ações visíveis e outras escondidas em menu de botão direito).
5. **Confusão entre "Executar Agora" e "Adicionar à Fila"** (sem badge contador na sidebar, sem feedback de próximo passo e sem opção de auto-início).
6. **Jargão técnico e console/comando FFmpeg expostos por padrão.**

---

## 3. Proposta Concreta de Nova Arquitetura de Informação e Simplificação

### A. Nova Navegação (de 13 itens planos para 3 grupos claros)
```text
[ Início ]                    <- Hub orientado a objetivo ("O que você quer fazer?")

TAREFAS RÁPIDAS
  • Converter                 <- Vídeo e Áudio com presets por objetivo
  • Reduzir Tamanho           <- Compressão guiada (WhatsApp, Discord, Economizar espaço)
  • Cortar & GIF              <- Recorte de trecho com prévia de frame, GIF e captura
  • Juntar Vídeos             <- Antiga "Concatenação" (escolha automática de modo)

AVANÇADO
  • Áudio & Volume            <- Extração avançada, ganho, nivelamento de volume
  • Filtros & Ajustes         <- Rotação, recorte de tela, cor, velocidade
  • Legendas                  <- Extrair, adicionar, fixar no vídeo
  • Faixas & Informações      <- Antigo "Streams & Metadados"

ATIVIDADE
  • Fila  [badge: N]          <- Com contador visível e opção de auto-início
  • Histórico                 <- Com "Abrir pasta" e "Repetir"

RODAPÉ
  • Configurações             <- Absorve "Reconfigurar FFmpeg" (3 etapas) e Diagnóstico
  • Status do FFmpeg (dot)    <- Verde = Pronto; se erro, clique abre o assistente
```

- **Assistente FFmpeg:** sai da sidebar fixa; abre automaticamente apenas no 1º uso sem FFmpeg e simplifica de 9 para **3 etapas** (1. Detectar automaticamente → 2. Selecionar/Instalar só se falhar → 3. Pronto).
- **Biblioteca (`workspace.fxml`):** vira seletor **"Arquivos Recentes / Da Sessão"** integrado ao bloco de entrada de cada tela (ou drawer opcional).
- **Novo `Início`:** Dropzone Inteligente que pergunta *"O que deseja fazer com `video.mp4`?"* + 6 cards de ação rápida em português claro.

### B. Separação "Modo Simples" (padrão) vs "Opções Avançadas" (`TitledPane` recolhido)
- Manter 100% do poder do FFmpeg atrás de um `TitledPane` recolhido **"Opções Avançadas"** em cada tela (com preferência global em Configurações para usuários avançados que queiram sempre expandido).
- **Padrão de tela unificado em 3 blocos + rodapé fixo:**
  1. **Passo 1 — Arquivo(s):** dropzone compacta + resumo legível (`video.mp4 • 02:15 • 84 MB • Full HD`).
  2. **Passo 2 — Configuração:** opções simples orientadas a objetivo + `TitledPane` recolhido `Opções Avançadas` (onde ficam CRF, codecs, comando FFmpeg e logs).
  3. **Passo 3 — Salvar e Executar (rodapé padronizado em TODAS as telas):** campo de destino editável + botão primário com verbo específico + `Adicionar à fila` (com toast de confirmação e link `[Ver Fila]`).
  4. **Card de Conclusão Unificado:** resumo (`Pronto em 8s • 84 MB → 21 MB (-75%)`) + botões **`Abrir Arquivo`** e **`Abrir Pasta`**.

### C. Correções Cirúrgicas nas Telas Técnicas
- **`filters.fxml`:** eliminar `Param 1..4` e renderizar controles específicos por filtro, agrupados em categorias.
- **`subtitles.fxml`:** mostrar dinamicamente apenas os campos aplicáveis à operação selecionada.
- **`concat.fxml`:** escolha automática entre modo rápido e compatível com aviso humano em 1 frase.
- **`tools.fxml` (Cortar & GIF):** reaproveitar `FilterPreviewService` para prévia visual de frame no início/fim do corte e GIF.
- **`settings.fxml`:** organizar em 3 abas limpas (**Geral**, **Desempenho**, **FFmpeg & Diagnóstico**).

### D. Guia Rápido de Microcopy (De → Para)

| Atual na UI | Proposta para Usuário Final |
| :--- | :--- |
| `Concatenação` | `Juntar Vídeos` |
| `Streams & Metadados` | `Faixas & Informações` |
| `Target Container` | `Formato do Arquivo` |
| `Quality / CRF (Constant Rate Factor)` | `Qualidade do Vídeo` (*Melhor qualidade ← → Menor arquivo*) |
| `Corte Rápido (Stream Copy)` | `Corte Instantâneo (sem perda de qualidade)` |
| `Corte Preciso (Recodificação)` | `Corte Exato (no segundo exato)` |
| `Ativar Normalização EBU R128 (Loudnorm)` | `Nivelar volume automaticamente` |
| `Otimizar cores com paleta personalizada (palettegen)` | `Melhorar cores do GIF` (ativo por padrão) |
| `Remuxar (Stream Copy)` | `Salvar faixas sem reconverter (rápido)` |
| `Queimar (burn-in)` | `Fixar legenda permanentemente no vídeo` |
| `Limpar todas as tags globais (-map_metadata -1)` | `Remover todas as informações do arquivo` |
| `Hardware Acceleration / Testar /dev/dri` | `Aceleração por placa de vídeo (GPU)` |
