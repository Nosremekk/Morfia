# 01 — Auditoria de Design, UI e Design System (`design-specialist`)

Auditoria técnica realizada sobre `dark-theme.css`, `light-theme.css`, todos os 14 arquivos FXML em `src/main/resources/com/ffmpegstudio/views/`, `IconHelper.java`, `UiComponents.java`, `FFmpegStudioApp.java`, `MainLayoutController.java`, `DashboardController.java`, `QueueController.java`, `WorkspaceController.java`, `HistoryController.java`, `BRAND_GUIDELINES.md` e `UI_DESIGN_SYSTEM.md`.

---

## 1. Diagnóstico Visual Direto: Por que a UI parece "feia", datada e cansativa

A interface atual possui **cinco defeitos estruturais** que criam imediatamente a impressão de software amador e cansativo:

1. **Esquizofrenia cromática no tema escuro (dois temas colados pela metade):** O rebranding para "Morfia Retro Workstation" alterou apenas ~40% dos seletores de `dark-theme.css` para verde-musgo/oliva + bege (`#171B18`, `#1F2420`, `#B7C99B`, `#D5C7A5`), mas deixou ~60% na paleta azul-marinho/slate/índigo antiga do "FFmpeg Studio" (`#161923`, `#252b3d`, `#12151e`, `#222738`, `#6366f1`, `#a5b4fc`). Na tela real, cards azul-marinho flutuam sobre fundo verde-musgo, botões cinza-azulado viram verde-oliva no hover e o rodapé da sidebar é azul-noite dentro de uma barra verde-escura.
2. **Ícones SVG quebrados, invisíveis ou deformados:** `IconHelper.java` usa paths vetoriais *stroke-based* (Lucide/Feather), mas JavaFX `SVGPath` renderiza apenas `-fx-fill` por padrão (sem `-fx-stroke`). Caminhos abertos (linhas) ficam **invisíveis** (área zero) ou viram **triângulos/polígonos sólidos deformados** (ex.: checkmark, terminal, setas, fila, filtros).
3. **Controles nativos sem CSS (vazamento do tema Modena):** `TextArea`, `CheckBox`, `RadioButton`, `Separator`, `ContextMenu`, `Tooltip` e os diálogos `Alert` (`UiComponents.java`) não possuem estilização em `dark-theme.css` nem `light-theme.css`, exibindo componentes cinza/branco padrão do JavaFX no meio do tema escuro.
4. **Sidebar sobrecarregada e sem hierarquia:** 13 botões empilhados em uma lista plana sem grupos, divisores ou `ScrollPane`, que esmaga o layout na altura mínima (`620px`) e até na altura padrão (`720px`).
5. **Poluição de bordas ("cardite") + geometria inconsistente + mistura de idiomas:** Cards usam `radius: 12px` enquanto botões e inputs usam `4px` (contradição entre estética arredondada moderna e retrô quadrada); `ScrollPane` tem fundo inconsistente; `GridPane` sem `ColumnConstraints` deixa formulários colados à esquerda; e telas inteiras misturam inglês e português na mesma frase.

---

## 2. Problemas Concretos com Evidências Exatas

### 2.1. `dark-theme.css` — Paleta Frankenstein, Contraste Quebrado e Seletores Faltantes
Arquivo: `src/main/resources/com/ffmpegstudio/css/dark-theme.css`

- **Mistura de duas paletas (oliva/bege vs. azul-marinho/índigo):**
  - Fundo e sidebar usam oliva (`#171B18`, `#1F2420`, `#454D40` — linhas 8–33), mas:
    - `.status-footer` (L89): fundo `#11141c` (azul-noite) com borda `#454D40` (oliva).
    - `.view-header` (L128): borda inferior `#1f2433` (azul).
    - `.card` (L149–151): fundo `#161923`, borda `#252b3d` (azul-marinho sobre fundo `#171B18` verde-escuro).
    - `.dropzone` / `.dropzone-hover` (L205–218): `#141722`, `#2b3248`, `#1a2030` (azul).
    - `.button` (L236–241): fundo `#222738` e borda `#313850` (azul), mas `:hover` (L249) muda para `#3B4337` (verde-oliva).
    - `.text-field`, `.spinner`, `.combo-box`, `.list-view` (L290–399): todos em `#12151e` / `#2a3147` / `#22283a` / `#2a324b` (azul-marinho).
    - `.slider .track` (L431): `#252b3d`; `.scroll-bar .thumb` (L377–382): `#2b334a` / `#3f4a6c`.
    - `.badge-info` (L465–468) e `.callout-info` (L485–488): usam índigo `#6366f1` / `#a5b4fc`.
    - `.text-primary` usa `#f8fafc` (L18) em vez do `#EAEFE5` definido em `BRAND_GUIDELINES.md` (L31), e `.text-muted` usa `#64748b` (slate frio, L26) que destoa do bege `#D5C7A5`.
- **Bugs críticos de contraste (WCAG falha grave):**
  - `.nav-button-active` (L68–70): fundo `#B7C99B`, texto `#171B18` (bom), mas `.nav-button-active .nav-icon` (L83–85) define `-fx-fill: #ffffff` → ícone branco sobre verde claro (~1.7:1).
  - `.button-primary` (L253–258): fundo `#B7C99B`, texto `#171B18`, mas `.button-primary .button-icon` (L285–287) define `-fx-fill: #ffffff` → mesmo defeito.
- **Geometria contraditória:**
  - `.card` usa `-fx-background-radius: 12` (L150), `.banner` usa `12` (L179), `.dropzone` usa `14` (L206), `.list-cell` usa `6` (L363), enquanto `.nav-button`, `.button`, `.text-field`, `.combo-box`, `.callout`, `.status-footer` usam `4` (L58, L90, L240, L295, L398, L479).
- **Controles JavaFX sem estilização:**
  - Ausência total de regras para `.text-area` (e `.text-area .content`), `.check-box`, `.radio-button`, `.separator`, `.context-menu`, `.menu-item`, `.tooltip`, `.scroll-pane` (e `.scroll-pane > .viewport`), `.progress-indicator`, `.dialog-pane` e `.spinner .increment-arrow-button` / `.decrement-arrow-button`.
- **Documentação divergente:**
  - `docs/UI_DESIGN_SYSTEM.md` (L7–8, L16) ainda descreve a paleta antiga do "FFmpeg Studio" (`#0f1117`, `#6366f1`, `#818cf8`), contradizendo `docs/branding/BRAND_GUIDELINES.md` (L24–33).

### 2.2. Divergência Crítica entre `dark-theme.css` (553 linhas) e `light-theme.css` (161 linhas)
Arquivo: `src/main/resources/com/ffmpegstudio/css/light-theme.css`

- **Identidade desatualizada:** Cabeçalho ainda diz `FFmpeg Studio - Light Theme` (L2) e usa acento índigo `#4f46e5` em vez de uma variação clara coerente com a identidade Morfia (ex.: oliva escuro `#4A5D3B` / âmbar `#9A6E3A`).
- **~25 classes/componentes existem no dark e FALTAM completamente no light:**
  - `.tab-pane`, `.tab`, `.tab-label`, `.tab:selected` (Tabs em `tools.fxml`, `streams-metadata.fxml`, `history.fxml`, `settings.fxml` ficam com estilo Modena cru no tema claro).
  - `.spinner`, `.slider`, `.scroll-bar`, `.combo-box .list-cell`, `.combo-box-popup .list-view`.
  - `.button-icon`, `.dropzone-icon`, `.mono-field`, `.empty-state`, `.shortcut-hint`, `.status-dot`.
  - `.button:focused`, `.check-box:focused`, `.radio-button:focused`, `.text-field:disabled`, `.combo-box:disabled`, `.slider:disabled`.
  - `.progress-bar` (sem `-fx-pref-height`), `.button-danger:hover`, `.button-success:hover`.
- **Tokens dimensionais divergentes:** `.view-header` (20/28 vs 24/32), `.card` (radius 10/padding 18 vs 12/20), `.button` (radius 8 vs 4), `.nav-button` (radius 8 vs 4), `.text-field` (radius 8 vs 4). Alternar o tema causa "salto" de layout em toda a aplicação.

### 2.3. Estilos Inline Hardcoded (FXML e Java) que Quebram o Design System e o Tema Claro
- `src/main/resources/com/ffmpegstudio/views/converter.fxml`:
  - L52: `lblMediaTitle` com `style="-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #f8fafc;"` → **invisível no tema claro**.
  - L55–56: `lblVideoDetails` e `lblAudioDetails` com `style="-fx-background-color: #1e2436;"`.
  - L128, L168: `style="-fx-font-family: monospace; -fx-font-size: 11px;"` em vez de `styleClass="mono-field"`.
  - L71–167: 16 labels com `style="-fx-font-weight: bold;"` / `-fx-font-size: 11px;` repetidos manualmente.
- `src/main/resources/com/ffmpegstudio/views/compression.fxml`:
  - L116: `style="-fx-font-weight: bold; -fx-text-fill: #a5b4fc;"` → lilás ilegível no tema claro.
  - L136, L162: estilos inline de monospace e padding.
- `src/main/resources/com/ffmpegstudio/views/tools.fxml`:
  - L86, L129: `style="-fx-font-weight: bold; -fx-text-fill: #a5b4fc;"`.
  - L179: `style="-fx-border-color: #232838 transparent transparent transparent;"`.
- `src/main/resources/com/ffmpegstudio/views/streams-metadata.fxml`: L114 (`#a5b4fc`), L41, L45, L63.
- `src/main/resources/com/ffmpegstudio/views/settings.fxml`: 12 estilos inline de fonte/peso (L53–168).
- `src/main/resources/com/ffmpegstudio/views/main-layout.fxml`: L120, L127.
- `src/main/java/com/ffmpegstudio/ui/controller/QueueController.java`:
  - L149–150: `lblFiles.setStyle("-fx-font-weight: bold; -fx-text-fill: #f8fafc;");` e `lblOperation.setStyle("-fx-font-size: 11px; -fx-text-fill: #94a3b8;");` → **quebra totalmente a legibilidade da fila no tema claro**.
  - L141–143: caracteres Unicode crus `"▲"`, `"▼"`, `"✕"` em vez de `IconHelper`.
- `WorkspaceController.java` (L143, L147) e `HistoryController.java` (L148, L152): `setStyle` inline e `"✕"` / `"➔"` hardcoded.
- **Classes CSS fantasma em `setup-wizard.fxml`:** L27 (`page-title`), L37 e L71 (`section-title`), L48 (`field-label`), L19 (`scroll-pane`) **não existem** em nenhum CSS.

### 2.4. `IconHelper.java` e `UiComponents.java` — Falhas Técnicas de Renderização
- `IconHelper.java` (L8–46):
  - Paths stroke-based renderizados com `SVGPath` padrão (`fill` ativo, `stroke` nulo). Exemplos quebrados: `ICON_CHECK`, `ICON_QUEUE`, `ICON_REFRESH`, `ICON_TERMINAL`, `ICON_UPLOAD`, `ICON_STOP`, `ICON_COMPRESS`, `ICON_ARROW_UP`, `ICON_ARROW_DOWN`, `ICON_PLUS`, `ICON_FILTERS`.
  - `createIcon` usa `setScaleX(scale)` / `setScaleY(scale)` diretamente no `SVGPath`, o que não atualiza `layoutBounds` no JavaFX (quando escalado a `1.8x` em `DashboardController.java:81`, o ícone vaza sobre o texto).
- `UiComponents.java` (L27–59):
  - `confirmAction` e `showErrorWithDetails` instanciam `new Alert(...)` sem aplicar o stylesheet ativo, abrindo janelas claras no meio do tema escuro.
  - `createEmptyState` não inclui ícone SVG nem CTA opcional e só é usado em 2 telas.

### 2.5. Layout, Densidade, Sidebar e Responsividade
- **Sidebar (`main-layout.fxml:33-114`):** 13 botões sem `ScrollPane` → overflow vertical garantido em `minHeight=620`. `brandBox` não exibe o logotipo `morfia-logo.svg`/`morfia-32.png`. Bug em `MainLayoutController.setActiveNav()` esquece `btnNavSetupWizard`.
- **Formulários e responsividade:** `GridPane` sem `<columnConstraints>` em `converter.fxml` e `streams-metadata.fxml`; linha de 4 `TextField` em `filters.fxml` (~880px) e `ImageView` lado a lado (`fitWidth="360"`, ~820px) estouram horizontalmente em janelas de `960px`–`1100px`.

---

## 3. Proposta Prática de Redesign Visual em JavaFX 24

### Arquitetura CSS Unificada (`base.css` + Looked-Up Colors `-mf-*`)
Definir todos os tokens de cor no `.root` em `dark-theme.css` e `light-theme.css`, compartilhando todas as regras estruturais em `base.css`:

| Token CSS | Dark (Morfia Workstation) | Light (Morfia Daylight) | Uso |
| :--- | :---: | :---: | :--- |
| `-mf-bg-app` | `#141815` | `#F4F5F2` | Fundo raiz / content-area |
| `-mf-bg-sidebar` | `#1A1F1B` | `#EAECE7` | Barra lateral |
| `-mf-bg-surface` | `#1E241F` | `#FFFFFF` | Cards, painéis, popups |
| `-mf-bg-surface-alt` | `#252C26` | `#F0F2ED` | Hover sutil, headers de seção |
| `-mf-bg-input` | `#111512` | `#FFFFFF` | TextField, ComboBox, ListView, TextArea |
| `-mf-border-subtle` | `#2D352E` | `#D6DBD1` | Divisores, bordas de cards |
| `-mf-border-strong` | `#3F4A40` | `#B5BEB0` | Bordas de inputs, outline buttons |
| `-mf-text-primary` | `#ECF1E8` | `#181E19` | Títulos, valores principais |
| `-mf-text-secondary` | `#B8C0B2` | `#4A554C` | Labels, descrições |
| `-mf-text-muted` | `#7E8A7D` | `#6F7A70` | Metadados, placeholders, hints |
| `-mf-accent` | `#A9C489` | `#4A6741` | Ação primária, item ativo, foco |
| `-mf-accent-hover` | `#95B373` | `#3D5635` | Hover do acento |
| `-mf-accent-fg` | `#111612` | `#FFFFFF` | Texto e ícone sobre `-mf-accent` |
| `-mf-amber` | `#C79A63` | `#9A6B2F` | Badges técnicos, destaque secundário |
| `-mf-success` | `#22C55E` | `#15803D` | Pronto / Concluído |
| `-mf-warning` | `#EAB308` | `#B45309` | Aviso / Em execução |
| `-mf-danger` | `#EF4444` | `#DC2626` | Erro / Cancelar / Remover |

### Priorização
- **P0:** Separar `base.css` + tokens `-mf-*`; estilizar controles órfãos do Modena; corrigir contraste de ícones ativos/primários; corrigir `IconHelper.java` (`StackPane` + `-fx-stroke`); remover todos os estilos inline hardcoded; aplicar stylesheet nos diálogos de `UiComponents.java`.
- **P1:** Redesign da sidebar com logo, `ScrollPane` e seções; `<columnConstraints>` nos `GridPane`; controles dinâmicos e preview responsivo em `filters.fxml`; unificação de idioma.
- **P2:** Estados vazios em todas as `ListView`; sticky footer nas telas longas; preview de comando em `TitledPane` recolhido; atualizar `docs/UI_DESIGN_SYSTEM.md`.
