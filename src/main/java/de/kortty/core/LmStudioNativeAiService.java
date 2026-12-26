package de.kortty.core;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.kortty.model.AiInternetAccessMode;
import de.kortty.model.AiModelSelectionMode;
import de.kortty.model.AiReasoningEffort;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * LM Studio native REST service used when per-request MCP integrations are enabled.
 */
public class LmStudioNativeAiService implements AiPromptService, AiSkillUsageTracker, AiRequestTimeoutAware {

    static final Duration SKILL_CLASSIFICATION_TIMEOUT = Duration.ofSeconds(8);
    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(20);
    private static final Duration TEST_REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private static final String CONNECTION_TEST_SYSTEM_PROMPT = "Reply with exactly OK.";
    private static final String CONNECTION_TEST_USER_PROMPT = "Connection test.";
    private static final Gson GSON = new Gson();

    private final String apiUrl;
    private final String model;
    private final AiModelSelectionMode modelSelectionMode;
    private final String apiKey;
    private final AiReasoningEffort reasoningEffort;
    private final AiInternetAccessConfiguration internetConfig;
    private final AiSkillPromptSupport skillPromptSupport;
    private final HttpClient httpClient;
    /** {@code null} lets a request run to completion — see {@link AiRequestTimeoutSupport}. */
    private Duration requestTimeout;

    public LmStudioNativeAiService(
        String apiUrl,
        String model,
        String apiKey,
        AiReasoningEffort reasoningEffort,
        AiInternetAccessConfiguration internetConfig) {

        this(apiUrl, model, apiKey, reasoningEffort, internetConfig, AiSkillPromptSupport.disabled());
    }

    public LmStudioNativeAiService(
        String apiUrl,
        String model,
        AiModelSelectionMode modelSelectionMode,
        String apiKey,
        AiReasoningEffort reasoningEffort,
        AiInternetAccessConfiguration internetConfig,
        AiSkillPromptSupport skillPromptSupport) {

        this(
            apiUrl,
            model,
            modelSelectionMode,
            apiKey,
            reasoningEffort,
            internetConfig,
            HttpClient.newBuilder().connectTimeout(DEFAULT_CONNECT_TIMEOUT).build(),
            skillPromptSupport);
    }

    public LmStudioNativeAiService(
        String apiUrl,
        String model,
        String apiKey,
        AiReasoningEffort reasoningEffort,
        AiInternetAccessConfiguration internetConfig,
        AiSkillPromptSupport skillPromptSupport) {

        this(
            apiUrl,
            model,
            apiKey,
            reasoningEffort,
            internetConfig,
            HttpClient.newBuilder().connectTimeout(DEFAULT_CONNECT_TIMEOUT).build(),
            skillPromptSupport);
    }

    LmStudioNativeAiService(
        String apiUrl,
        String model,
        AiModelSelectionMode modelSelectionMode,
        String apiKey,
        AiReasoningEffort reasoningEffort,
        AiInternetAccessConfiguration internetConfig,
        HttpClient httpClient) {

        this(apiUrl, model, modelSelectionMode, apiKey, reasoningEffort, internetConfig, httpClient, AiSkillPromptSupport.disabled());
    }

    LmStudioNativeAiService(
        String apiUrl,
        String model,
        String apiKey,
        AiReasoningEffort reasoningEffort,
        AiInternetAccessConfiguration internetConfig,
        HttpClient httpClient) {

        this(apiUrl, model, apiKey, reasoningEffort, internetConfig, httpClient, AiSkillPromptSupport.disabled());
    }

    LmStudioNativeAiService(
        String apiUrl,
        String model,
        AiModelSelectionMode modelSelectionMode,
        String apiKey,
        AiReasoningEffort reasoningEffort,
        AiInternetAccessConfiguration internetConfig,
        HttpClient httpClient,
        AiSkillPromptSupport skillPromptSupport) {

        this.apiUrl = apiUrl != null ? apiUrl.trim() : "";
        this.model = model != null ? model.trim() : "";
        this.modelSelectionMode = modelSelectionMode != null ? modelSelectionMode : AiModelSelectionMode.MANUAL;
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.reasoningEffort = reasoningEffort != null ? reasoningEffort : AiReasoningEffort.DISABLED;
        this.internetConfig = internetConfig != null ? internetConfig : AiInternetAccessConfiguration.disabled();
        this.httpClient = httpClient;
        this.skillPromptSupport = skillPromptSupport != null ? skillPromptSupport : AiSkillPromptSupport.disabled();
    }

    LmStudioNativeAiService(
        String apiUrl,
        String model,
        String apiKey,
        AiReasoningEffort reasoningEffort,
        AiInternetAccessConfiguration internetConfig,
        HttpClient httpClient,
        AiSkillPromptSupport skillPromptSupport) {

        this.apiUrl = apiUrl != null ? apiUrl.trim() : "";
        this.model = model != null ? model.trim() : "";
        this.modelSelectionMode = AiModelSelectionMode.MANUAL;
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.reasoningEffort = reasoningEffort != null ? reasoningEffort : AiReasoningEffort.DISABLED;
        this.internetConfig = internetConfig != null ? internetConfig : AiInternetAccessConfiguration.disabled();
        this.httpClient = httpClient;
        this.skillPromptSupport = skillPromptSupport != null ? skillPromptSupport : AiSkillPromptSupport.disabled();
    }

    @Override
    public AiExecutionResult execute(AiRequest request) throws Exception {
        boolean includeInternet = internetConfig.mode().usesLmStudioMcp() && AiInternetPromptSupport.isInternetEligible(request);
        String systemPrompt = skillPromptSupport.appendChatSkills(
            AiPromptBuilder.buildSystemPrompt(request),
            request,
            this::classifyRelevantSkills);
        systemPrompt = AiPromptPipeline.appendAfterSkills(systemPrompt, request);
        if (includeInternet) {
            systemPrompt = AiInternetPromptSupport.appendRules(systemPrompt);
        }
        return executePromptInternal(
            systemPrompt,
            AiPromptBuilder.buildUserPrompt(request),
            includeInternet,
            null,
            AiOutputTokenLimitSupport.resolve(request, null));
    }

    @Override
    public AiExecutionResult executePrompt(String systemPrompt, String userPrompt) throws Exception {
        boolean includeInternet = internetConfig.mode().usesLmStudioMcp();
        String effectiveSystemPrompt = skillPromptSupport.appendAgentSkills(
            systemPrompt,
            userPrompt,
            this::classifyRelevantSkills);
        return executePromptInternal(
            includeInternet ? AiInternetPromptSupport.appendRules(effectiveSystemPrompt) : effectiveSystemPrompt,
            userPrompt,
            includeInternet,
            null,
            null);
    }

    @Override
    public AiExecutionResult executeJsonPrompt(String systemPrompt, String userPrompt) throws Exception {
        boolean includeInternet = internetConfig.mode().usesLmStudioMcp();
        String effectiveSystemPrompt = skillPromptSupport.appendAgentSkills(
            systemPrompt,
            userPrompt,
            this::classifyRelevantSkills);
        return executePromptInternal(
            includeInternet ? AiInternetPromptSupport.appendRules(effectiveSystemPrompt) : effectiveSystemPrompt,
            userPrompt,
            includeInternet,
            null,
            null);
    }

    @Override
    public AiExecutionResult executeJsonPromptWithoutResponseFormat(String systemPrompt, String userPrompt) throws Exception {
        return executeJsonPrompt(systemPrompt, userPrompt);
    }

    @Override
    public void setRequestTimeout(Duration requestTimeout) {
        this.requestTimeout = requestTimeout;
    }

    @Override
    public java.util.List<AiSkillPromptSupport.SkillUsage> drainSkillUsages() {
        return skillPromptSupport.drainSkillUsages();
    }

    @Override
    public boolean testConnection() {
        try {
            AiExecutionResult result = executePromptInternal(
                CONNECTION_TEST_SYSTEM_PROMPT,
                CONNECTION_TEST_USER_PROMPT,
                false,
                TEST_REQUEST_TIMEOUT,
                null);
            return result != null && result.content() != null && !result.content().isBlank();
        } catch (Exception ignored) {
            return false;
        }
    }

    String buildRequestBody(String systemPrompt, String userPrompt, boolean includeInternet) {
        return buildRequestBody(systemPrompt, userPrompt, includeInternet, model, null);
    }

    private String buildRequestBody(
        String systemPrompt,
        String userPrompt,
        boolean includeInternet,
        String effectiveModel,
        Integer maxOutputTokens) {

        JsonObject root = new JsonObject();
        if (effectiveModel != null && !effectiveModel.isBlank()) {
            root.addProperty("model", effectiveModel);
        }
        root.addProperty("system_prompt", systemPrompt != null ? systemPrompt : "");
        root.addProperty("input", userPrompt != null ? userPrompt : "");
        root.addProperty("temperature", 0.2);
        root.addProperty("store", false);
        if (maxOutputTokens != null) {
            root.addProperty("max_output_tokens", maxOutputTokens);
        }
        appendReasoning(root);
        if (includeInternet) {
            root.add("integrations", buildIntegrations());
            root.addProperty("context_length", 8000);
        }
        return GSON.toJson(root);
    }

    private java.util.List<String> classifyRelevantSkills(
        AiSkillRelevanceSelector.SelectionContext context,
        java.util.List<AiSkillRelevanceSelector.SkillMetadata> skills) throws Exception {

        if (skills == null || skills.isEmpty()) {
            return java.util.List.of();
        }
        AiExecutionResult result = executePromptInternal(
            AiSkillRelevanceSelector.classificationSystemPrompt(),
            AiSkillRelevanceSelector.buildClassificationUserPrompt(context, skills),
            false,
            SKILL_CLASSIFICATION_TIMEOUT,
            null);
        return AiSkillRelevanceSelector.parseClassifierResponse(result != null ? result.content() : null);
    }

    private AiExecutionResult executePromptInternal(
        String systemPrompt,
        String userPrompt,
        boolean includeInternet,
        Duration overrideTimeout,
        Integer maxOutputTokens) throws Exception {

        if (apiUrl.isBlank()) {
            throw new IllegalStateException("LM Studio API URL must be configured.");
        }
        if (includeInternet) {
            internetConfig.validate();
        }
        Duration timeout = overrideTimeout != null ? overrideTimeout : requestTimeout;
        String effectiveModel = LocalLmModelResolver.resolve(apiUrl, model, modelSelectionMode, apiKey, httpClient);
        HttpRequest request = buildJsonPostRequest(
            buildRequestBody(systemPrompt, userPrompt, includeInternet, effectiveModel, maxOutputTokens),
            timeout);
        // send() is interruptible (a stop aborts the exchange); a stopped run must not start one.
        AiCancellation.throwIfCancelled();
        HttpResponse<String> response = AiPowerManagementScope.call(
            () -> httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("LM Studio API error " + response.statusCode() + ": " + extractErrorMessage(response.body()));
        }
        AiExecutionResult result = parseResponseBody(response.body(), maxOutputTokens);
        if (result == null || result.content() == null || result.content().isBlank()) {
            // Preserve a capped reasoning-only result for bounded AiRequest actions. The snippet
            // workflow records its usage and maps it to the localized output-limit status (or the
            // Mermaid fallback) without retrying. Unbounded direct prompts remain strict below.
            if (maxOutputTokens != null && result != null && result.outputTruncated()) {
                return result;
            }
            throw new IOException("LM Studio API returned an empty response.");
        }
        return result;
    }

    private HttpRequest buildJsonPostRequest(String body, Duration timeout) {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
            .uri(URI.create(apiUrl))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (timeout != null) {
            builder.timeout(timeout);
        }
        if (!apiKey.isBlank()) {
            builder.header("Authorization", "Bearer " + apiKey);
        }
        return builder.build();
    }

    private JsonArray buildIntegrations() {
        JsonArray integrations = new JsonArray();
        AiInternetAccessMode mode = internetConfig.mode();
        switch (mode) {
            case LM_STUDIO_TAVILY_MCP -> integrations.add(ephemeralMcp(
                internetConfig.tavilyMcpServerLabel(),
                "https://mcp.tavily.com/mcp/?tavilyApiKey=" + urlEncode(internetConfig.tavilyApiKey()),
                "tavily-search",
                "tavily-extract"));
            case BRIGHT_DATA_WEB_MCP -> integrations.add(ephemeralMcp(
                internetConfig.brightDataMcpServerLabel(),
                "https://mcp.brightdata.com/mcp?token=" + urlEncode(internetConfig.brightDataApiToken()),
                "search_engine",
                "scrape_as_markdown",
                "discover"));
            case BRAVE_SEARCH_MCP -> integrations.add(plugin(
                internetConfig.braveSearchMcpPluginId(),
                "brave_web_search"));
            case SEARXNG_MCP -> integrations.add(plugin(
                internetConfig.searxngMcpPluginId(),
                "searxng_web_search",
                "web_url_read"));
            case LM_STUDIO_TOOLPACK -> integrations.add(plugin(internetConfig.lmStudioToolpackMcpPluginId()));
            case DISABLED, KORTTY_TAVILY_TOOL -> {
            }
        }
        return integrations;
    }

    private JsonObject ephemeralMcp(String label, String serverUrl, String... allowedTools) {
        JsonObject integration = new JsonObject();
        integration.addProperty("type", "ephemeral_mcp");
        integration.addProperty("server_label", label);
        integration.addProperty("server_url", serverUrl);
        appendAllowedTools(integration, allowedTools);
        return integration;
    }

    private JsonObject plugin(String pluginId, String... allowedTools) {
        JsonObject integration = new JsonObject();
        integration.addProperty("type", "plugin");
        integration.addProperty("id", pluginId);
        appendAllowedTools(integration, allowedTools);
        return integration;
    }

    private void appendAllowedTools(JsonObject integration, String... allowedTools) {
        JsonArray tools = new JsonArray();
        for (String tool : allowedTools) {
            if (tool != null && !tool.isBlank()) {
                tools.add(tool.trim());
            }
        }
        if (!tools.isEmpty()) {
            integration.add("allowed_tools", tools);
        }
    }

    private AiExecutionResult parseResponseBody(String responseBody, Integer maxOutputTokens) {
        JsonObject root = JsonParser.parseString(responseBody).getAsJsonObject();
        JsonArray output = root.getAsJsonArray("output");
        StringBuilder builder = new StringBuilder();
        StringBuilder reasoning = new StringBuilder();
        java.util.List<AiWebToolCall> webToolCalls = new java.util.ArrayList<>();
        if (output != null) {
            for (JsonElement element : output) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject item = element.getAsJsonObject();
                String type = stringField(item, "type");
                if ("reasoning".equals(type)) {
                    appendReasoningItem(reasoning, item);
                    continue;
                }
                if ("tool_call".equals(type) || "invalid_tool_call".equals(type)) {
                    webToolCalls.add(toWebToolCall(item, "tool_call".equals(type)));
                    continue;
                }
                if (!"message".equals(type) || !item.has("content")) {
                    continue;
                }
                if (builder.length() > 0) {
                    builder.append("\n\n");
                }
                builder.append(item.get("content").getAsString());
            }
        }
        String reasoningText = reasoning.length() > 0 ? reasoning.toString().trim() : null;
        AiTokenUsage usage = parseStats(root);
        boolean outputTruncated = maxOutputTokens != null
            && maxOutputTokens > 0
            && usage != null
            // LM Studio reports one fewer generated token than max_output_tokens when the native
            // endpoint stops at its limit; its response currently carries no separate stop reason.
            && usage.completionTokens() >= Math.max(1L, (long) maxOutputTokens - 1L);
        return new AiExecutionResult(builder.toString().trim(), usage, reasoningText, outputTruncated, false, webToolCalls);
    }

    private static final java.util.regex.Pattern OUTPUT_URL =
        java.util.regex.Pattern.compile("https?://[^\\s\"'<>)\\]}]+");
    private static final int MAX_MCP_SOURCES = 10;

    /**
     * Maps an LM Studio MCP {@code tool_call} / {@code invalid_tool_call} output item to the display
     * record. MCP tools return free-form output, so sources are the URLs found in it.
     */
    static AiWebToolCall toWebToolCall(JsonObject item, boolean success) {
        String tool = stringField(item, "tool");
        JsonElement arguments = item.get("arguments");
        String input = "";
        if (arguments != null && arguments.isJsonObject()) {
            JsonObject args = arguments.getAsJsonObject();
            for (String key : new String[] {"query", "url", "urls", "q"}) {
                JsonElement value = args.get(key);
                if (value == null || value.isJsonNull()) {
                    continue;
                }
                input = value.isJsonPrimitive() ? value.getAsString() : value.toString();
                break;
            }
            if (input.isBlank()) {
                input = args.toString();
            }
        } else if (arguments != null && arguments.isJsonPrimitive()) {
            input = arguments.getAsString();
        }
        String outputText = item.has("output") && item.get("output").isJsonPrimitive()
            ? item.get("output").getAsString()
            : (item.has("output") ? item.get("output").toString() : "");
        java.util.LinkedHashSet<String> urls = new java.util.LinkedHashSet<>();
        java.util.regex.Matcher matcher = OUTPUT_URL.matcher(outputText);
        while (matcher.find() && urls.size() < MAX_MCP_SOURCES) {
            urls.add(matcher.group().replaceAll("[.,;:]+$", ""));
        }
        java.util.List<AiWebToolCall.Source> sources = new java.util.ArrayList<>();
        for (String url : urls) {
            sources.add(new AiWebToolCall.Source("", url));
        }
        AiWebToolCall.Kind kind = AiWebToolCall.kindOfTool(tool);
        if (!success) {
            String reason = firstNonBlank(stringField(item, "reason"), stringField(item, "error"), stringField(item, "message"));
            return AiWebToolCall.failed(kind, tool, input, reason.isBlank() ? "Invalid tool call." : reason);
        }
        return new AiWebToolCall(
            kind, tool, input, true, null, sources, kind == AiWebToolCall.Kind.EXTRACT ? outputText.length() : 0, false);
    }

    private void appendReasoningItem(StringBuilder reasoning, JsonObject item) {
        String text = firstNonBlank(
            stringField(item, "reasoning"),
            stringField(item, "content"),
            stringField(item, "text"),
            stringField(item, "summary"));
        if (text.isBlank()) {
            // Some servers nest the reasoning text inside a content array of {type, text} parts.
            JsonElement content = item.get("content");
            if (content != null && content.isJsonArray()) {
                StringBuilder nested = new StringBuilder();
                for (JsonElement part : content.getAsJsonArray()) {
                    if (!part.isJsonObject()) {
                        continue;
                    }
                    String partText = stringField(part.getAsJsonObject(), "text");
                    if (!partText.isBlank()) {
                        if (nested.length() > 0) {
                            nested.append("\n");
                        }
                        nested.append(partText);
                    }
                }
                text = nested.toString();
            }
        }
        if (!text.isBlank()) {
            if (reasoning.length() > 0) {
                reasoning.append("\n\n");
            }
            reasoning.append(text);
        }
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private AiTokenUsage parseStats(JsonObject root) {
        JsonObject stats = root != null ? root.getAsJsonObject("stats") : null;
        if (stats == null) {
            return null;
        }
        long inputTokens = longField(stats, "input_tokens");
        long outputTokens = longField(stats, "total_output_tokens");
        long totalTokens = inputTokens + outputTokens;
        if (totalTokens <= 0L) {
            return null;
        }
        return new AiTokenUsage(inputTokens, outputTokens, totalTokens);
    }

    private void appendReasoning(JsonObject root) {
        if (!reasoningEffort.isApiEnabled()) {
            return;
        }
        String value = switch (reasoningEffort) {
            case NONE, MINIMAL -> "off";
            case LOW -> "low";
            case MEDIUM -> "medium";
            case HIGH, XHIGH, MAX -> "high";
            case DISABLED -> null;
        };
        if (value != null) {
            root.addProperty("reasoning", value);
        }
    }

    private String extractErrorMessage(String body) {
        try {
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            JsonObject error = root.getAsJsonObject("error");
            if (error != null && error.has("message")) {
                return error.get("message").getAsString();
            }
        } catch (Exception ignored) {
        }
        return body != null && !body.isBlank() ? body : "Unknown error";
    }

    private String urlEncode(String value) {
        return URLEncoder.encode(value != null ? value : "", StandardCharsets.UTF_8);
    }

    private static String stringField(JsonObject object, String name) {
        if (object != null && object.has(name) && object.get(name).isJsonPrimitive()) {
            return object.get(name).getAsString();
        }
        return "";
    }

    private long longField(JsonObject object, String name) {
        if (object != null && object.has(name) && object.get(name).isJsonPrimitive()) {
            try {
                return object.get(name).getAsLong();
            } catch (NumberFormatException ignored) {
            }
        }
        return 0L;
    }
}
