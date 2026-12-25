package de.kortty.ui;

import de.kortty.KorTTYApplication;
import de.kortty.core.ThemeManager;
import de.kortty.model.AppDesign;
import de.kortty.model.ConnectionSettings;
import de.kortty.model.GlobalSettings;
import de.kortty.model.Theme;
import javafx.collections.ObservableList;
import javafx.scene.paint.Color;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves the active application theme and exposes a reusable stylesheet for windows and dialogs.
 */
final class ThemeCssSupport {

    private static final Logger logger = LoggerFactory.getLogger(ThemeCssSupport.class);
    private static final Map<String, String> DYNAMIC_STYLESHEET_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, String> AGENT_ACTIVITY_STYLESHEET_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, String> CHAT_STYLESHEET_CACHE = new ConcurrentHashMap<>();

    private ThemeCssSupport() {
    }

    static ThemeColors resolveThemeColors(KorTTYApplication app) {
        if (app == null || app.getGlobalSettingsManager() == null) {
            return null;
        }
        return resolveThemeColors(app.getGlobalSettingsManager().getSettings(), app.getThemeManager());
    }

    static ThemeColors resolveThemeColors(GlobalSettings settings, ThemeManager themeManager) {
        if (settings == null || settings.getDefaultTerminalSettings() == null) {
            return null;
        }

        ConnectionSettings resolvedSettings = new ConnectionSettings(settings.getDefaultTerminalSettings());
        String themeId = resolvedSettings.getThemeId();
        if (themeId != null && !themeId.isBlank() && themeManager != null) {
            resolvedSettings = themeManager.resolveSettings(resolvedSettings, themeId);
        }

        String backgroundColor = normalizeColorOrDefault(resolvedSettings.getBackgroundColor(), "#1f2933");
        String foregroundColor = normalizeColorOrDefault(resolvedSettings.getForegroundColor(), "#d9e2ec");
        return new ThemeColors(backgroundColor, foregroundColor);
    }

    static String getDynamicStylesheetUrl(ThemeColors colors) {
        if (colors == null) {
            return null;
        }
        return getDynamicStylesheetUrl(colors.backgroundColor(), colors.foregroundColor());
    }

    static String getDynamicStylesheetUrl(String backgroundColor, String foregroundColor) {
        if (backgroundColor == null || backgroundColor.isBlank()) {
            return null;
        }
        // A custom app design fully owns the window/dialog chrome. The terminal-theme dynamic
        // stylesheet restyles .menu-bar/.menu-item/.button/.label with the terminal colours and can
        // win over the design (e.g. dark/blue menu text on the DOS chrome, invisible nav arrows), so
        // suppress it entirely while a custom design is active. The AI-agent panel keeps its own
        // stylesheet (getAgentActivityStylesheetUrl), so it is unaffected.
        if (AppDesignStyleSupport.isCustomAppDesignActive()) {
            return null;
        }

        String normalizedBackground = normalizeColorOrDefault(backgroundColor, "#1f2933");
        String normalizedForeground = normalizeColorOrDefault(foregroundColor, "#d9e2ec");
        String cacheKey = normalizedBackground + "|" + normalizedForeground;

        return DYNAMIC_STYLESHEET_CACHE.computeIfAbsent(cacheKey, ignored -> {
            try {
                Path tempCss = Files.createTempFile("kortty-theme-", ".css");
                tempCss.toFile().deleteOnExit();
                Files.writeString(tempCss, buildCss(normalizedBackground, normalizedForeground));
                return tempCss.toUri().toString();
            } catch (Exception e) {
                logger.debug("Could not create dynamic theme stylesheet: {}", e.getMessage());
                return null;
            }
        });
    }

    /**
     * Removes stale terminal-theme chrome CSS from a marked application surface and restores the
     * current dynamic stylesheet only for the Normal design. AtlantaFX and the other app designs
     * own the chrome themselves, while chat and terminal content keep their separate stylesheets.
     */
    static void reconcileDynamicStylesheets(
            ObservableList<String> stylesheets, AppDesign appDesign) {
        reconcileDynamicStylesheets(
                stylesheets,
                appDesign,
                resolveThemeColors(KorTTYApplication.getInstance()));
    }

    static void reconcileDynamicStylesheets(
            ObservableList<String> stylesheets, AppDesign appDesign, ThemeColors themeColors) {
        if (stylesheets == null) {
            return;
        }
        String active = appDesign == AppDesign.NORMAL ? getDynamicStylesheetUrl(themeColors) : null;
        // Mutate only when a stale dynamic sheet is present or the active one is missing: each
        // list change re-registers the stylesheets and invalidates CSS for the whole subtree.
        if (stylesheets.stream().anyMatch(url -> isDynamicStylesheetUrl(url) && !url.equals(active))) {
            stylesheets.removeIf(url -> isDynamicStylesheetUrl(url) && !url.equals(active));
        }
        if (active != null && !stylesheets.contains(active)) {
            stylesheets.add(active);
        }
    }

    static boolean isDynamicStylesheetUrl(String stylesheetUrl) {
        return stylesheetUrl != null && DYNAMIC_STYLESHEET_CACHE.containsValue(stylesheetUrl);
    }

    static String buildCss(String backgroundColor, String foregroundColor) {
        String bg = normalizeColorOrDefault(backgroundColor, "#1f2933");
        String fg = normalizeColorOrDefault(foregroundColor, "#d9e2ec");

        Color bgColor = Color.web(bg);
        Color fgColor = Color.web(fg);
        double luminance = 0.299 * bgColor.getRed() + 0.587 * bgColor.getGreen() + 0.114 * bgColor.getBlue();
        Color blendTarget = luminance < 0.5 ? Color.WHITE : Color.BLACK;

        String bgAlt = toHex(bgColor.interpolate(blendTarget, 0.08));
        String bgHover = toHex(bgColor.interpolate(blendTarget, 0.15));
        String bgHoverSub = toHex(bgColor.interpolate(blendTarget, 0.11));
        String fgBright = toHex(luminance < 0.5
            ? fgColor.interpolate(Color.WHITE, 0.3)
            : fgColor.interpolate(Color.BLACK, 0.3));
        String promptText = toHex(fgColor.interpolate(bgColor, 0.45));
        String border = toHex(bgColor.interpolate(blendTarget, 0.20));
        String accent = "#0066cc";
        String accentHover = "#0077dd";

        return String.join("\n",
            ".root { -fx-background-color: " + bg + "; }",
            ".label { -fx-text-fill: " + fg + "; }",
            ".menu-bar { -fx-background-color: " + bgAlt + "; -fx-padding: 2 8 2 8; }",
            ".menu-bar .menu { -fx-padding: 5 9 5 9; }",
            // Colour only. A font size here would be specific enough to beat the UI font scale's
            // base rule and pin the menu bar — the one piece of chrome users most often call too
            // small. The size lives in terminal.css (.menu-bar .menu .label) as a relative value.
            ".menu-bar .menu .label { -fx-text-fill: " + fg + "; }",
            ".menu-bar .menu:hover, .menu-bar .menu:showing { -fx-background-color: " + bgHover + "; }",
            ".context-menu { -fx-background-color: " + bgAlt + "; -fx-padding: 5; }",
            ".menu-item { -fx-background-color: transparent; }",
            ".menu-item .label { -fx-text-fill: " + fg + "; }",
            ".menu-item:hover, .menu-item:focused { -fx-background-color: " + bgHover + "; }",
            ".separator:horizontal .line { -fx-border-color: " + border + "; }",
            ".tab-pane { -fx-background-color: " + bg + "; }",
            ".kortty-main-root .main-tab-pane { -kortty-tab-edge: " + fgBright + "; }",
            ".tab-pane:focused { -fx-background-color: " + bg + "; }",
            ".tab-pane .tab-header-area { -fx-background-color: " + bgAlt + "; }",
            ".tab-pane .tab-header-background { -fx-background-color: " + bgAlt + "; }",
            ".tab { -fx-background-color: " + bgAlt + "; }",
            ".tab:selected { -fx-background-color: " + bg + "; }",
            ".tab .tab-label { -fx-text-fill: " + fg + "; }",
            ".tab:selected .tab-label { -fx-text-fill: " + fgBright + "; }",
            ".local-model-tile:selected { -fx-border-color: " + accent + "; }",
            ".ai-budget-arc { -fx-stroke: " + accent + "; }",
            ".ai-manager-primary-tab:selected { -fx-border-color: " + accent + "; -fx-border-width: 0 0 3 0; }",
            ".tab-close-button { -fx-background-color: " + border + "; }",
            ".scroll-pane { -fx-background-color: " + bg + "; -fx-background: " + bg + "; }",
            ".scroll-pane .viewport { -fx-background-color: " + bg + "; }",
            ".scroll-bar { -fx-background-color: " + bgAlt + "; }",
            ".scroll-bar .thumb { -fx-background-color: " + border + "; }",
            ".scroll-bar .thumb:hover { -fx-background-color: " + bgHover + "; }",
            ".text-flow { -fx-background-color: " + bg + "; }",
            ".button { -fx-background-color: " + bgHover + "; -fx-text-fill: " + fg + "; }",
            ".button:hover { -fx-background-color: " + border + "; }",
            ".button:pressed { -fx-background-color: " + bgAlt + "; }",
            ".button:default { -fx-background-color: " + accent + "; -fx-text-fill: #ffffff; }",
            ".button:default:hover { -fx-background-color: " + accentHover + "; }",
            ".menu-button { -fx-background-color: " + bgHover + "; -fx-background-radius: 3; -fx-padding: 0; }",
            ".menu-button:hover, .menu-button:showing { -fx-background-color: " + border + "; }",
            ".menu-button:pressed { -fx-background-color: " + bgAlt + "; }",
            ".menu-button .label { -fx-text-fill: " + fg + "; }",
            ".menu-button .arrow-button .arrow { -fx-background-color: " + fg + "; }",
            ".text-input { -fx-prompt-text-fill: " + promptText + "; }",
            ".text-field, .password-field { -fx-background-color: " + bg + "; -fx-text-fill: " + fg + "; -fx-prompt-text-fill: " + promptText + "; -fx-border-color: " + border + "; }",
            ".text-field:focused, .password-field:focused { -fx-border-color: " + accent + "; }",
            ".text-area { -fx-background-color: " + bg + "; -fx-text-fill: " + fg + "; -fx-prompt-text-fill: " + promptText + "; }",
            ".text-area .content { -fx-background-color: " + bg + "; }",
            // The swarm composer must read as an input on dark themes: lighter inner surface than
            // the surrounding panel (inline styles cannot reach the .content child region).
            ".swarm-composer-input { -fx-background-color: " + bgAlt + "; -fx-text-fill: " + fg + "; -fx-prompt-text-fill: " + promptText + "; }",
            ".swarm-composer-input .content { -fx-background-color: " + bgAlt + "; }",
            ".tree-view { -fx-background-color: " + bg + "; }",
            ".tree-cell { -fx-background-color: transparent; -fx-text-fill: " + fg + "; }",
            ".tree-cell .tree-disclosure-node { -fx-background-color: transparent; }",
            ".tree-cell .tree-disclosure-node .arrow { -fx-background-color: " + fg + "; }",
            ".tree-cell:expanded .tree-disclosure-node .arrow { -fx-background-color: " + fg + "; }",
            ".tree-cell:selected { -fx-background-color: " + bgHover + "; }",
            ".tree-cell:hover { -fx-background-color: " + bgAlt + "; }",
            ".table-view { -fx-background-color: " + bgAlt + "; }",
            ".table-view .column-header { -fx-background-color: " + bgHover + "; }",
            ".table-view .column-header .label { -fx-text-fill: " + fg + "; }",
            ".table-row-cell { -fx-background-color: " + bgAlt + "; }",
            ".table-row-cell:selected { -fx-background-color: " + bgHover + "; }",
            ".table-row-cell:hover { -fx-background-color: " + bgHoverSub + "; }",
            ".table-cell { -fx-text-fill: " + fg + "; }",
            // TreeTableView uses its own style classes (.tree-table-view, .tree-table-row-cell,
            // .tree-table-cell) that Modena paints white; without these twins the Session Journal
            // manager renders a white table inside a dark dialog.
            ".tree-table-view { -fx-background-color: " + bgAlt + "; }",
            ".tree-table-view .column-header { -fx-background-color: " + bgHover + "; }",
            ".tree-table-view .column-header-background { -fx-background-color: " + bgHover + "; }",
            ".tree-table-view .filler { -fx-background-color: " + bgHover + "; }",
            ".tree-table-view .column-header .label { -fx-text-fill: " + fg + "; }",
            ".tree-table-row-cell { -fx-background-color: " + bgAlt + "; }",
            ".tree-table-row-cell:selected { -fx-background-color: " + bgHover + "; }",
            ".tree-table-row-cell:hover { -fx-background-color: " + bgHoverSub + "; }",
            ".tree-table-cell { -fx-text-fill: " + fg + "; }",
            ".tree-table-row-cell .tree-disclosure-node .arrow { -fx-background-color: " + fg + "; }",
            ".list-view { -fx-background-color: " + bg + "; }",
            ".list-cell { -fx-background-color: transparent; -fx-text-fill: " + fg + "; }",
            ".list-cell:selected { -fx-background-color: " + bgHover + "; }",
            ".list-cell:hover { -fx-background-color: " + bgAlt + "; }",
            ".check-box { -fx-text-fill: " + fg + "; }",
            ".check-box .box { -fx-background-color: " + bg + "; -fx-border-color: " + border + "; }",
            ".check-box:selected .mark { -fx-background-color: " + fg + "; }",
            ".radio-button { -fx-text-fill: " + fg + "; }",
            ".radio-button .radio { -fx-background-color: " + bg + "; -fx-border-color: " + border + "; }",
            ".radio-button:selected .dot { -fx-background-color: " + fg + "; }",
            ".combo-box { -fx-background-color: " + bgHover + "; }",
            ".combo-box .list-cell { -fx-text-fill: " + fg + "; -fx-background-color: transparent; }",
            ".combo-box-popup .list-view { -fx-background-color: " + bgAlt + "; }",
            ".combo-box-popup .list-cell:hover { -fx-background-color: " + bgHover + "; }",
            ".spinner { -fx-background-color: " + bg + "; }",
            ".spinner .text-field { -fx-background-color: " + bg + "; }",
            ".spinner .increment-arrow-button, .spinner .decrement-arrow-button { -fx-background-color: " + bgHover + "; }",
            ".progress-bar { -fx-background-color: " + bg + "; }",
            ".progress-bar .track { -fx-background-color: " + bg + "; }",
            ".progress-bar .bar { -fx-background-color: " + accent + "; }",
            ".split-pane { -fx-background-color: " + bg + "; }",
            ".split-pane-divider { -fx-background-color: " + border + "; }",
            ".dialog-pane { -fx-background-color: " + bgAlt + "; }",
            ".dialog-pane .header-panel { -fx-background-color: " + bgHover + "; }",
            ".dialog-pane .content { -fx-background-color: " + bgAlt + "; }",
            ".color-picker { -fx-background-color: " + bgHover + "; }",
            ".color-picker .label { -fx-text-fill: " + fg + "; }",
            ".tooltip { -fx-background-color: " + bgHover + "; -fx-text-fill: " + fg + "; }",
            ".titled-pane > .title { -fx-background-color: " + bgAlt + "; }",
            ".titled-pane > .content { -fx-background-color: " + bg + "; }"
        );
    }

    static String getAgentActivityStylesheetUrl(Theme theme) {
        AgentActivityColors colors = resolveAgentActivityColors(theme);
        String cacheKey = String.join("|",
            colors.backgroundColor(),
            colors.borderColor(),
            colors.textColor(),
            colors.mutedTextColor(),
            colors.accentColor(),
            colors.errorColor());
        return AGENT_ACTIVITY_STYLESHEET_CACHE.computeIfAbsent(cacheKey, ignored -> {
            try {
                Path tempCss = Files.createTempFile("kortty-agent-theme-", ".css");
                tempCss.toFile().deleteOnExit();
                Files.writeString(tempCss, buildAgentActivityCss(colors));
                return tempCss.toUri().toString();
            } catch (Exception e) {
                logger.debug("Could not create dynamic terminal-agent stylesheet: {}", e.getMessage());
                return null;
            }
        });
    }

    static String buildAgentActivityCss(Theme theme) {
        return buildAgentActivityCss(resolveAgentActivityColors(theme));
    }

    static AgentActivityColors resolveAgentActivityColors(Theme theme) {
        if (theme == null) {
            return new AgentActivityColors("#0d1218", "#1d344e", "#e6edf5", "#8696ab", "#4f9cf0", "#e36a4d");
        }
        return new AgentActivityColors(
            normalizeColorOrDefault(theme.getAgentPanelBackgroundColor(), "#0d1218"),
            normalizeColorOrDefault(theme.getAgentPanelBorderColor(), "#1d344e"),
            normalizeColorOrDefault(theme.getAgentPanelTextColor(), "#e6edf5"),
            normalizeColorOrDefault(theme.getAgentPanelMutedTextColor(), "#8696ab"),
            normalizeColorOrDefault(theme.getAgentPanelAccentColor(), "#4f9cf0"),
            normalizeColorOrDefault(theme.getAgentPanelErrorColor(), "#e36a4d"));
    }

    private static String buildAgentActivityCss(AgentActivityColors colors) {
        String bg = colors.backgroundColor();
        String border = colors.borderColor();
        String text = colors.textColor();
        String muted = colors.mutedTextColor();
        String accent = colors.accentColor();
        String error = colors.errorColor();

        Color bgColor = Color.web(bg);
        Color textColor = Color.web(text);
        double luminance = 0.299 * bgColor.getRed() + 0.587 * bgColor.getGreen() + 0.114 * bgColor.getBlue();
        Color blendTarget = luminance < 0.5 ? Color.WHITE : Color.BLACK;
        String surface = toHex(bgColor.interpolate(blendTarget, luminance < 0.5 ? 0.08 : 0.04));
        String hover = toHex(bgColor.interpolate(blendTarget, luminance < 0.5 ? 0.14 : 0.08));
        String commandBackground = toHex(bgColor.interpolate(Color.BLACK, luminance < 0.5 ? 0.18 : 0.04));
        String textStrong = toHex(textColor.interpolate(blendTarget, luminance < 0.5 ? 0.16 : 0.10));
        String success = toHex(Color.web("#38a169").interpolate(bgColor, luminance < 0.5 ? 0.10 : 0.0));
        String attention = luminance < 0.5 ? "#e5a84b" : "#b7791f";
        String onAccent = Color.web(accent).getBrightness() > 0.6 && luminance < 0.5 ? "#06121f" : "#ffffff";

        return String.join("\n",
            ".ai-agent-activity-panel { -fx-background-color: " + bg + "; -fx-border-color: " + border + "; }",
            ".ai-agent-activity-title { -fx-text-fill: " + text + "; }",
            ".ai-agent-prompt-viewer { -fx-background-color: " + surface + "; -fx-border-color: " + border + "; -fx-text-fill: " + text + "; -fx-prompt-text-fill: " + muted + "; }",
            ".ai-agent-prompt-viewer .content { -fx-background-color: transparent; }",
            ".ai-agent-prompt-viewer .scroll-pane, .ai-agent-prompt-viewer .scroll-pane .viewport { -fx-background-color: transparent; }",
            ".ai-agent-header-busy-dot { -fx-background-color: " + accent + "; -fx-effect: dropshadow(gaussian, " + accent + ", 10, 0.55, 0, 0); }",
            ".ai-agent-header-busy-label { -fx-text-fill: " + text + "; }",
            ".ai-agent-activity-meta { -fx-text-fill: " + muted + "; }",
            ".ai-agent-resize-handle { -fx-border-color: " + border + "; }",
            ".ai-agent-resize-handle:hover { -fx-background-color: " + hover + "; }",
            ".ai-agent-activity-scroll { -fx-border-color: " + border + "; }",
            ".ai-agent-activity-scroll .viewport { -fx-background-color: transparent; }",
            ".ai-agent-activity-text { -fx-text-fill: " + text + "; }",
            ".ai-agent-detail { -fx-text-fill: " + muted + "; }",
            ".ai-agent-activity-marker { -fx-text-fill: " + muted + "; -fx-font-weight: bold; }",
            ".ai-agent-marker-input { -fx-text-fill: " + accent + "; }",
            ".ai-agent-marker-output { -fx-text-fill: " + success + "; }",
            ".ai-agent-marker-question { -fx-text-fill: " + accent + "; }",
            ".ai-agent-marker-error { -fx-text-fill: " + error + "; }",
            ".ai-agent-marker-cancelled { -fx-text-fill: " + muted + "; }",
            ".ai-agent-marker-info { -fx-text-fill: " + textStrong + "; }",
            ".ai-agent-marker-running { -fx-effect: dropshadow(gaussian, " + accent + ", 8, 0.45, 0, 0); }",
            ".ai-agent-activity-panel .ai-agent-toggle-button, .ai-agent-activity-panel .ai-agent-font-button { -fx-background-color: transparent; -fx-border-color: " + border + "; -fx-text-fill: " + muted + "; }",
            ".ai-agent-activity-panel .ai-agent-toggle-button:hover, .ai-agent-activity-panel .ai-agent-font-button:hover { -fx-background-color: " + hover + "; -fx-text-fill: " + text + "; }",
            ".ai-agent-activity-panel .ai-agent-cancel-button { -fx-background-color: transparent; -fx-border-color: " + border + "; -fx-text-fill: " + muted + "; }",
            ".ai-agent-activity-panel .ai-agent-cancel-button:hover { -fx-background-color: " + hover + "; -fx-border-color: " + accent + "; -fx-text-fill: " + textStrong + "; }",
            ".ai-agent-activity-panel .ai-agent-cancel-button:disabled { -fx-background-color: transparent; -fx-border-color: " + border + "; -fx-text-fill: " + muted + "; }",
            ".ai-agent-activity-panel .ai-agent-collapse-button { -fx-border-color: " + border + "; -fx-text-fill: " + text + "; }",
            ".ai-agent-activity-panel .ai-agent-collapse-button:hover { -fx-background-color: " + hover + "; -fx-text-fill: " + textStrong + "; }",
            ".ai-agent-option-check { -fx-text-fill: " + muted + "; }",
            ".ai-agent-option-check .box { -fx-background-color: transparent; -fx-border-color: " + border + "; }",
            ".ai-agent-option-check:selected .mark { -fx-background-color: " + accent + "; }",
            ".ai-agent-activity-panel .ai-agent-close-button { -fx-background-color: transparent; -fx-border-color: transparent; -fx-text-fill: " + muted + "; }",
            ".ai-agent-activity-panel .ai-agent-close-button:hover { -fx-background-color: " + hover + "; -fx-text-fill: " + text + "; }",
            ".ai-agent-prompt-box { -fx-background-color: " + surface + "; -fx-border-color: " + border + "; }",
            ".ai-agent-prompt-label { -fx-text-fill: " + text + "; }",
            ".ai-agent-command-preview { -fx-background-color: " + commandBackground + "; -fx-border-color: " + border + "; }",
            ".ai-agent-command-line { -fx-text-fill: " + textStrong + "; }",
            // KI-Agent designs: the status bar (08) and the approval row under the terminal.
            ".ai-agent-design-bar, .ai-agent-design-strip { -fx-background-color: " + bg + "; -fx-border-color: " + border + "; -fx-border-width: 1 0 0 0; }",
            ".ai-agent-design-title { -fx-text-fill: " + text + "; -fx-font-weight: bold; }",
            ".ai-agent-design-prompt { -fx-text-fill: " + text + "; }",
            ".ai-agent-design-meta, .ai-agent-design-station { -fx-text-fill: " + muted + "; -fx-font-size: 0.9em; }",
            ".ai-agent-design-station-current { -fx-text-fill: " + text + "; }",
            ".ai-agent-design-attention { -fx-text-fill: " + attention + "; -fx-font-weight: bold; }",
            ".ai-agent-design-chip { -fx-text-fill: " + accent + "; -fx-border-color: " + border + "; -fx-border-radius: 8; -fx-padding: 0 5 0 5; -fx-font-size: 0.85em; }",
            ".ai-agent-design-button { -fx-background-color: " + surface + "; -fx-border-color: " + border + "; -fx-text-fill: " + text + "; -fx-background-radius: 5; -fx-border-radius: 5; -fx-padding: 2 8 2 8; -fx-cursor: hand; }",
            ".ai-agent-design-button:hover { -fx-background-color: " + hover + "; }",
            ".ai-agent-design-button:disabled { -fx-opacity: 0.45; }",
            ".ai-agent-design-icon-button { -fx-padding: 1 6 1 6; -fx-text-fill: " + muted + "; }",
            ".ai-agent-design-primary { -fx-background-color: " + accent + "; -fx-border-color: " + accent + "; -fx-text-fill: " + onAccent + "; -fx-font-weight: bold; }",
            ".ai-agent-design-primary:hover { -fx-background-color: " + accent + "; -fx-opacity: 0.9; }",
            ".ai-agent-design-strip .ai-agent-password-field { -fx-background-color: " + surface + "; -fx-border-color: " + border + "; -fx-text-fill: " + text + "; }",
            ".terminal-agent-busy-overlay { -fx-background-color: " + surface + "; -fx-border-color: " + border + "; }",
            ".terminal-agent-busy-robot { -fx-text-fill: " + accent + "; -fx-effect: dropshadow(gaussian, " + accent + ", 8, 0.35, 0, 0); }",
            ".terminal-agent-busy-text { -fx-text-fill: " + text + "; }"
        );
    }

    /**
     * Returns a cached {@code file:} URL for a stylesheet that themes the AI chat surfaces with the
     * given palette, or {@code null} when the temp file cannot be written. Attach the URL to the chat
     * container's {@code getStylesheets()}; the classes below are applied to the chat nodes.
     */
    static String getChatStylesheetUrl(ChatPalette palette) {
        if (palette == null) {
            return null;
        }
        String cacheKey = String.join("|",
            palette.background(), palette.surface(), palette.foreground(), palette.muted(),
            palette.accent(), palette.border(), palette.codeBackground(),
            palette.userBubbleBackground(), palette.userBubbleBorder());
        return CHAT_STYLESHEET_CACHE.computeIfAbsent(cacheKey, ignored -> {
            try {
                Path tempCss = Files.createTempFile("kortty-chat-", ".css");
                tempCss.toFile().deleteOnExit();
                Files.writeString(tempCss, buildChatCss(palette));
                return tempCss.toUri().toString();
            } catch (Exception e) {
                logger.debug("Could not create dynamic chat stylesheet: {}", e.getMessage());
                return null;
            }
        });
    }

    static String buildChatCss(ChatPalette palette) {
        String bg = normalizeColorOrDefault(palette.background(), "#1e2228");
        String surface = normalizeColorOrDefault(palette.surface(), "#262b33");
        String fg = normalizeColorOrDefault(palette.foreground(), "#d7dee8");
        String muted = normalizeColorOrDefault(palette.muted(), "#8a94a3");
        String accent = normalizeColorOrDefault(palette.accent(), "#4f9cf0");
        String border = normalizeColorOrDefault(palette.border(), "#333a44");
        String codeBg = normalizeColorOrDefault(palette.codeBackground(), "#14181e");
        String userBg = normalizeColorOrDefault(palette.userBubbleBackground(), "#243244");
        String userBorder = normalizeColorOrDefault(palette.userBubbleBorder(), "#3b5273");

        Color bgColor = Color.web(bg);
        double luminance = 0.299 * bgColor.getRed() + 0.587 * bgColor.getGreen() + 0.114 * bgColor.getBlue();
        Color blendTarget = luminance < 0.5 ? Color.WHITE : Color.BLACK;
        String surfaceHover = toHex(Color.web(surface).interpolate(blendTarget, 0.10));
        String scrollThumb = toHex(Color.web(surface).interpolate(Color.web(muted), 0.55));
        String onAccent = luminance < 0.5 ? "#0a1420" : "#ffffff";
        // Current search hit: a stronger wash of the accent so it stands out from other matches.
        String hitFill = toHex(bgColor.interpolate(Color.web(accent), 0.30));

        return String.join("\n",
            ".ai-chat-scroll { -fx-background-color: " + bg + "; -fx-background: " + bg + "; }",
            ".ai-chat-scroll > .viewport { -fx-background-color: " + bg + "; }",
            ".ai-chat-scroll .scroll-bar { -fx-background-color: " + surface + "; }",
            ".ai-chat-scroll .scroll-bar .thumb { -fx-background-color: " + scrollThumb + "; -fx-background-insets: 2; -fx-background-radius: 6; }",
            ".ai-chat-scroll .scroll-bar .thumb:hover, .ai-chat-scroll .scroll-bar .thumb:pressed { -fx-background-color: " + muted + "; }",
            // A wide, opaque bar: AtlantaFX's default (8 px at 50 % opacity until hovered) is hard to grab.
            ".ai-chat-scroll .scroll-bar:vertical { -fx-pref-width: 16; -fx-min-width: 16; -fx-opacity: 1; }",
            ".ai-chat-messages { -fx-background-color: " + bg + "; }",
            ".ai-chat-role { -fx-text-fill: " + muted + "; }",
            ".ai-chat-role-assistant { -fx-text-fill: " + accent + "; }",
            ".ai-chat-assistant { -fx-background-color: transparent; -fx-border-color: " + border + "; -fx-border-radius: 12; -fx-padding: 10 14 10 14; }",
            ".ai-chat-text { -fx-text-fill: " + fg + "; -fx-highlight-fill: " + accent + "; -fx-highlight-text-fill: " + onAccent + "; }",
            ".ai-chat-text .content { -fx-background-color: transparent; }",
            ".ai-chat-markdown .ai-chat-prose { -fx-fill: " + fg + "; }",
            ".ai-chat-markdown .ai-chat-inline-code { -fx-fill: " + accent + "; }",
            ".ai-chat-markdown .ai-chat-text-selection { -fx-fill: " + accent + "; -fx-opacity: 0.35; }",
            ".ai-chat-reasoning .ai-chat-markdown .ai-chat-prose { -fx-fill: " + muted + "; }",
            ".ai-chat-user-row { -fx-background-color: transparent; }",
            ".ai-chat-user-bubble { -fx-background-color: " + userBg + "; -fx-background-radius: 12; -fx-border-color: " + userBorder + "; -fx-border-radius: 12; -fx-padding: 8 12 8 12; }",
            ".ai-chat-code { -fx-background-color: " + codeBg + "; -fx-background-radius: 8; -fx-border-color: " + border + "; -fx-border-radius: 8; -fx-padding: 8; }",
            ".ai-chat-code-lang { -fx-text-fill: " + muted + "; -fx-font-weight: bold; }",
            ".ai-chat-code-area { -fx-control-inner-background: " + codeBg + "; -fx-background-color: " + codeBg + "; -fx-text-fill: " + fg + "; -fx-border-color: " + border + "; -fx-border-radius: 6; -fx-background-radius: 6; }",
            ".ai-chat-code-area .content { -fx-background-color: " + codeBg + "; }",
            ".ai-chat-block-surface { -fx-background-color: " + surface + "; -fx-background-radius: 8; -fx-border-color: " + border + "; -fx-border-radius: 8; -fx-padding: 8; }",
            ".ai-chat-icon-button { -fx-background-color: transparent; -fx-border-color: " + border + "; -fx-border-radius: 4; -fx-text-fill: " + muted + "; }",
            ".ai-chat-icon-button:hover { -fx-background-color: " + surfaceHover + "; -fx-text-fill: " + fg + "; }",
            ".ai-chat-composer-frame { -fx-background-color: " + surface + "; -fx-background-radius: 8; -fx-border-color: " + border + "; -fx-border-radius: 8; }",
            ".ai-chat-composer-frame:focus-within { -fx-border-color: " + accent + "; }",
            ".ai-chat-composer-input { -fx-background-color: transparent; -fx-text-fill: " + fg + "; -fx-prompt-text-fill: " + muted + "; }",
            ".ai-chat-composer-input .content { -fx-background-color: transparent; }",
            ".ai-chat-search-bar { -fx-background-color: " + surface + "; -fx-border-color: " + border + "; -fx-border-width: 0 0 1 0; -fx-padding: 6 10 6 10; }",
            ".ai-chat-search-bar .label { -fx-text-fill: " + muted + "; }",
            ".ai-chat-search-field { -fx-background-color: " + bg + "; -fx-text-fill: " + fg + "; -fx-prompt-text-fill: " + muted + "; -fx-border-color: " + border + "; -fx-border-radius: 4; -fx-background-radius: 4; }",
            ".ai-chat-search-field:focused { -fx-border-color: " + accent + "; }",
            ".ai-chat-search-count { -fx-text-fill: " + muted + "; }",
            ".ai-chat-hit { -fx-border-color: " + border + "; -fx-border-radius: 12; -fx-border-width: 1; }",
            ".ai-chat-hit-current { -fx-border-color: " + accent + "; -fx-border-radius: 12; -fx-border-width: 2; -fx-background-color: " + hitFill + "; -fx-background-radius: 12; }",
            ".ai-chat-reasoning-toggle { -fx-background-color: transparent; -fx-text-fill: " + muted + "; -fx-padding: 2 4 2 0; -fx-border-width: 0; -fx-cursor: hand; }",
            ".ai-chat-reasoning-toggle:hover { -fx-text-fill: " + accent + "; }",
            ".ai-chat-reasoning { -fx-background-color: " + codeBg + "; -fx-background-radius: 8; -fx-border-color: " + border + "; -fx-border-radius: 8; -fx-padding: 8; }",
            ".ai-chat-reasoning .ai-chat-text { -fx-text-fill: " + muted + "; }"
        );
    }

    private static String normalizeColorOrDefault(String color, String fallback) {
        if (color == null || color.isBlank()) {
            return fallback;
        }
        try {
            Color.web(color.trim());
            return color.trim();
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    static String toHex(Color color) {
        return String.format("#%02x%02x%02x",
            (int) (color.getRed() * 255),
            (int) (color.getGreen() * 255),
            (int) (color.getBlue() * 255));
    }

    record ThemeColors(String backgroundColor, String foregroundColor) {
    }

    record ChatPalette(
        String background,
        String surface,
        String foreground,
        String muted,
        String accent,
        String border,
        String codeBackground,
        String userBubbleBackground,
        String userBubbleBorder) {
    }

    record AgentActivityColors(
        String backgroundColor,
        String borderColor,
        String textColor,
        String mutedTextColor,
        String accentColor,
        String errorColor) {
    }
}
