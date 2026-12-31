# Sistema de Design e UI — Morfia

Este documento define a arquitetura visual, os tokens de cor (`-mf-*`), a escala tipográfica, a geometria de componentes e os padrões de acessibilidade da interface desktop do **Morfia** (JavaFX 24).

---

## 1. Arquitetura CSS Unificada (`base.css` + Looked-Up Colors `-mf-*`)

O sistema visual separa rigorosamente **estrutura** e **paleta cromática**:

- **`base.css`** (`src/main/resources/com/ffmpegstudio/css/base.css`): concentra 100% das regras estruturais, espaçamentos, raios de borda, tipografia, estados (`:hover`, `:focused`, `:disabled`) e estilização completa dos controles JavaFX (`ScrollPane`, `TextArea`, `CheckBox`, `RadioButton`, `Separator`, `ContextMenu`, `Tooltip`, `Spinner`, `Slider`, `ProgressBar`, `ProgressIndicator`, `TabPane`, `TitledPane`, `ListView`, `ComboBox`, `ScrollBar`, `DialogPane`).
- **`dark-theme.css`** (*Morfia Workstation*, padrão): define os tokens `-mf-*` no seletor `.root` em paleta técnica verde-musgo/oliva + âmbar.
- **`light-theme.css`** (*Morfia Daylight*): define exatamente o mesmo conjunto de tokens `-mf-*` em variação clara coerente com a identidade Morfia, garantindo 100% de paridade visual e zero salto de layout ao alternar temas.
- **Aplicação em Tempo Real**: `FFmpegStudioApp.applyTheme(scene, theme)` carrega `base.css` + o tema ativo e mantém os stylesheets sincronizados em `FFmpegStudioApp.getActiveStylesheets()` / `FFmpegStudioApp.applyActiveTheme(DialogPane)` para estilizar também diálogos `Alert`.

---

## 2. Tabela de Tokens de Cor (`-mf-*`)

| Token CSS | Dark (*Morfia Workstation*) | Light (*Morfia Daylight*) | Uso |
| :--- | :---: | :---: | :--- |
| `-mf-bg-app` | `#141815` | `#F4F5F2` | Fundo raiz / `content-area` / `ScrollPane` |
| `-mf-bg-sidebar` | `#1A1F1B` | `#EAECE7` | Barra lateral de navegação |
| `-mf-bg-surface` | `#1E241F` | `#FFFFFF` | Cards, painéis, popups, cabeçalhos de diálogo |
| `-mf-bg-surface-alt` | `#252C26` | `#F0F2ED` | Hover sutil, botões padrão, superfícies secundárias |
| `-mf-bg-input` | `#111512` | `#FFFFFF` | `TextField`, `TextArea`, `ComboBox`, `Spinner`, `ListView` |
| `-mf-preview-bg` | `#0E120F` | `#E6E9E2` | Moldura de pré-visualização (`.preview-frame`) |
| `-mf-border-subtle` | `#2D352E` | `#D6DBD1` | Divisores, bordas de cards e listas |
| `-mf-border-strong` | `#3F4A40` | `#B5BEB0` | Bordas de inputs, botões outline, menus e tooltips |
| `-mf-text-primary` | `#ECF1E8` | `#181E19` | Títulos, valores principais, texto padrão |
| `-mf-text-secondary` | `#B8C0B2` | `#4A554C` | Labels, subtítulos, descrições |
| `-mf-text-muted` | `#7E8A7D` | `#6F7A70` | Metadados, placeholders, dicas |
| `-mf-accent` | `#A9C489` | `#4A6741` | Ação primária, item de navegação ativo, foco |
| `-mf-accent-hover` | `#95B373` | `#3D5635` | Hover do acento |
| `-mf-accent-fg` | `#111612` | `#FFFFFF` | Texto e ícone sobre `-mf-accent` (alto contraste WCAG) |
| `-mf-amber` | `#C79A63` | `#9A6B2F` | Badges técnicos, métricas, destaque secundário |
| `-mf-success` | `#22C55E` | `#15803D` | Pronto / Concluído |
| `-mf-warning` | `#EAB308` | `#B45309` | Aviso / Em execução |
| `-mf-danger` | `#EF4444` | `#DC2626` | Erro / Cancelar / Remover |

Tokens derivados (`-mf-*-bg`, `-mf-*-border`, `-mf-*-text`, `-mf-selection-bg`, `-mf-scrollbar-thumb`, etc.) também possuem paridade 1:1 entre ambos os temas.

---

## 3. Geometria, Tipografia e Classes Semânticas

### Raios de Borda
- **`6px`**: contêineres principais — `.card`, `.banner`, `.dropzone`, `.preview-frame`, `.context-menu`.
- **`4px`**: controles e elementos compactos — `.button`, `.nav-button`, `.text-field`, `.text-area`, `.combo-box`, `.spinner`, `.list-view`, `.list-cell`, `.tab`, `.badge`, `.callout`, `.status-footer`, `.shortcut-hint`, `.progress-bar`, `.slider`.

### Classes Tipográficas e Estruturais
- **Cabeçalhos e Seções**: `.view-title` (`22px`, bold), `.view-subtitle` (`13px`), `.card-title` (`15px`, bold), `.section-title` (`14px`, bold), `.section-divider`.
- **Formulários e Dados**: `.field-label` (`12px`, bold), `.metric-label` (`12px`, bold, `-mf-amber`), `.body-text` (`13px`), `.mono-field` (`JetBrains Mono` / `Fira Code`, `11.5px`).
- **Listas, Sidebar e Avisos**: `.cell-title`, `.cell-subtitle`, `.callout-title`, `.sidebar-meta`, `.shortcut-hint`.
- **Cores de Texto**: `.text-primary`, `.text-secondary`, `.text-muted`.
- **Estados Vazios e Preview**: `.empty-state`, `.empty-state-title`, `.empty-state-subtitle`, `.preview-frame`.
- **Botões**: `.button`, `.button-primary`, `.button-outline`, `.button-danger`, `.button-success`, `.button-sm`.

---

## 4. Ícones Vetoriais SVG, Badges, Callouts e Acessibilidade

- **Zero Emojis**: todos os ícones são vetores SVG *stroke-based* (Lucide/Feather) gerados via `IconHelper`.
- **Estilização Stroke-Based**: `.icon-svg`, `.nav-icon`, `.button-icon` e `.dropzone-icon` utilizam `-fx-fill: transparent; -fx-stroke: -mf-text-secondary; -fx-stroke-width: 1.75; -fx-stroke-line-cap: round; -fx-stroke-line-join: round;`.
- **Contraste em Estados Ativos/Primários**: `.nav-button-active .nav-icon` e `.button-primary .button-icon` usam `-fx-stroke: -mf-accent-fg` (escuro sobre oliva no tema escuro; branco sobre oliva escuro no tema claro).
- **Badges Semânticos**: `.badge`, `.badge-success`, `.badge-warning`, `.badge-danger`, `.badge-info`, `.badge-interrupted`, `.badge-neutral` sempre acompanhados de texto explícito.
- **Callouts**: `.callout` combinado com `.callout-info`, `.callout-warning` ou `.callout-danger`.
- **Navegação por Teclado e Estados Desabilitados**: foco visível com borda `1.5px` em `-mf-accent` (`:focused`); controles desabilitados com `-fx-opacity: 0.48` e cursor padrão.
- **Resoluções Alvo**: layouts em `ScrollPane` (`fitToWidth="true"`) responsivos entre `960x620` (mínimo) e `1920x1080`.

---

## 5. Componentes Reutilizáveis e Atalhos

- **`UiComponents`**:
  - `confirmAction(...)` e `showErrorWithDetails(...)`: aplicam automaticamente o tema ativo via `FFmpegStudioApp.applyActiveTheme(alert.getDialogPane())`.
  - `createEmptyState(String title, String subtitle)` e `createEmptyState(Node icon, String title, String subtitle)`: renderizam estados vazios padronizados com `.empty-state`, `.empty-state-title` e `.empty-state-subtitle`.
  - `copyToClipboard(String text)`: cópia segura para a área de transferência do sistema.
- **Atalhos Globais**:
  - `Ctrl+O`: Importar arquivos na Biblioteca Compartilhada.
  - `Ctrl+Shift+O`: Importar pasta na Biblioteca Compartilhada.
  - `Ctrl+F`: Focar pesquisa na Biblioteca.
  - `Ctrl+,`: Abrir Configurações.
  - `Escape`: Retirar foco / retornar ao container principal.
