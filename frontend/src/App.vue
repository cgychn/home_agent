<template>
  <el-config-provider>
    <div class="app-shell">
      <div class="ambient ambient-one" aria-hidden="true"></div>
      <div class="ambient ambient-two" aria-hidden="true"></div>
      <div class="ambient ambient-three" aria-hidden="true"></div>
      <div class="grid-overlay" aria-hidden="true"></div>
      <AppShell :ctx="appContext" />

      <main class="workspace">
        <ModelsView v-show="activeView === 'models'" :ctx="appContext" />
        <ChatView v-show="activeView === 'chat'" ref="chatView" :ctx="appContext" />
        <McpView v-show="activeView === 'mcp'" :ctx="appContext" />
        <SkillsView v-show="activeView === 'skills'" :ctx="appContext" />
        <ServersView v-show="activeView === 'servers'" :ctx="appContext" />
      </main>
    </div>

    <AdminDialogs :ctx="appContext" />
  </el-config-provider>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from "vue";
import AppShell from "./components/AppShell.vue";
import ModelsView from "./components/ModelsView.vue";
import ChatView from "./components/ChatView.vue";
import McpView from "./components/McpView.vue";
import SkillsView from "./components/SkillsView.vue";
import ServersView from "./components/ServersView.vue";
import AdminDialogs from "./components/AdminDialogs.vue";
import { ElMessage, ElMessageBox } from "element-plus";
import MarkdownIt from "markdown-it";

const markdownIt = new MarkdownIt({
  html: false,
  linkify: true,
  breaks: true,
});

markdownIt.renderer.rules.table_open = () => '<div class="markdown-table-wrap"><table class="markdown-table">\n';
markdownIt.renderer.rules.table_close = () => "</table></div>\n";

function makeId() {
  return globalThis.crypto?.randomUUID
    ? globalThis.crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

function escapeHtml(value) {
  return String(value ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}

function renderMarkdown(markdown) {
  return markdownIt.render(String(markdown ?? ""));
}

function renderAssistantContent(content) {
  const text = normalizeResultMarkerJson(String(content ?? ""), "SUBTASK_RESULT:");
  const pattern = /<MCP_CALL>\s*([\s\S]*?)\s*<\/MCP_CALL>|<SUBTASK_CALL>\s*([\s\S]*?)\s*<\/SUBTASK_CALL>|(?:^|\n)MCP_RESULT:\s*([^\n]*)|(?:^|\n)MCP_REJECTED:\s*([^\n]*)|(?:^|\n)SUBTASK_RESULT:\s*([^\n]*)/g;
  const html = [];
  let cursor = 0;
  let match;
  let pendingMcpCall = null;
  let pendingMcpInterstitial = "";
  let pendingSubtaskCall = null;
  let pendingSubtaskInterstitial = "";

  function flushPendingMcpCall() {
    if (pendingMcpCall) {
      html.push(renderMcpHistoryGroup("call", pendingMcpCall));
      if (pendingMcpInterstitial.trim()) {
        html.push(renderMarkdown(pendingMcpInterstitial.trim()));
      }
      pendingMcpCall = null;
      pendingMcpInterstitial = "";
    }
  }

  function flushPendingSubtaskCall() {
    if (pendingSubtaskCall) {
      html.push(renderSubtaskHistoryGroup("call", pendingSubtaskCall));
      if (pendingSubtaskInterstitial.trim()) {
        html.push(renderMarkdown(pendingSubtaskInterstitial.trim()));
      }
      pendingSubtaskCall = null;
      pendingSubtaskInterstitial = "";
    }
  }

  while ((match = pattern.exec(text)) !== null) {
    const before = text.slice(cursor, match.index).trim();
    if (before) {
      if (pendingMcpCall) {
        pendingMcpInterstitial = `${pendingMcpInterstitial}\n\n${before}`;
      } else if (pendingSubtaskCall) {
        pendingSubtaskInterstitial = `${pendingSubtaskInterstitial}\n\n${before}`;
      } else {
        html.push(renderMarkdown(before));
      }
    }

    if (match[1]) {
      flushPendingSubtaskCall();
      flushPendingMcpCall();
      pendingMcpCall = match[1];
    } else if (match[2]) {
      flushPendingMcpCall();
      flushPendingSubtaskCall();
      pendingSubtaskCall = match[2];
    } else if (match[3]) {
      if (pendingMcpCall) {
        html.push(renderMcpHistoryGroup("call", pendingMcpCall, "result", match[3]));
        pendingMcpCall = null;
        pendingMcpInterstitial = "";
      } else {
        html.push(renderMcpHistoryGroup("result", match[3]));
      }
    } else if (match[4]) {
      if (pendingMcpCall) {
        html.push(renderMcpHistoryGroup("call", pendingMcpCall, "rejected", match[4]));
        pendingMcpCall = null;
        pendingMcpInterstitial = "";
      } else {
        html.push(renderMcpHistoryGroup("rejected", match[4]));
      }
    } else if (match[5]) {
      if (pendingSubtaskCall) {
        html.push(renderSubtaskHistoryGroup("call", pendingSubtaskCall, "result", match[5]));
        pendingSubtaskCall = null;
        pendingSubtaskInterstitial = "";
      } else {
        html.push(renderSubtaskHistoryGroup("result", match[5]));
      }
    }
    cursor = match.index + match[0].length;
  }

  flushPendingMcpCall();
  flushPendingSubtaskCall();
  const rest = text.slice(cursor).trim();
  if (rest) {
    html.push(renderMarkdown(rest));
  }
  return html.join("");
}

function normalizeResultMarkerJson(text, marker) {
  let result = "";
  let cursor = 0;

  while (cursor < text.length) {
    const markerIndex = text.indexOf(marker, cursor);
    if (markerIndex < 0) {
      result += text.slice(cursor);
      break;
    }

    result += text.slice(cursor, markerIndex + marker.length);
    let jsonStart = markerIndex + marker.length;
    while (jsonStart < text.length && /\s/.test(text[jsonStart])) {
      jsonStart += 1;
    }

    if (text[jsonStart] !== "{") {
      cursor = markerIndex + marker.length;
      continue;
    }

    const jsonEnd = findJsonObjectEnd(text, jsonStart);
    if (jsonEnd < 0) {
      cursor = markerIndex + marker.length;
      continue;
    }

    const rawJson = text.slice(jsonStart, jsonEnd + 1);
    try {
      result += ` ${JSON.stringify(JSON.parse(rawJson))}`;
      cursor = jsonEnd + 1;
    } catch {
      result += text.slice(markerIndex + marker.length, jsonEnd + 1);
      cursor = jsonEnd + 1;
    }
  }

  return result;
}

function findJsonObjectEnd(text, start) {
  let depth = 0;
  let inString = false;
  let escaped = false;

  for (let index = start; index < text.length; index += 1) {
    const char = text[index];

    if (inString) {
      if (escaped) {
        escaped = false;
      } else if (char === "\\") {
        escaped = true;
      } else if (char === '"') {
        inString = false;
      }
      continue;
    }

    if (char === '"') {
      inString = true;
    } else if (char === "{") {
      depth += 1;
    } else if (char === "}") {
      depth -= 1;
      if (depth === 0) {
        return index;
      }
    }
  }

  return -1;
}

function renderSubtaskHistoryGroup(type, rawPayload, pairedType = null, pairedRawPayload = null) {
  const labels = {
    call: { badge: "子任务", title: "Subtask" },
    result: { badge: "结果", title: "Subtask" },
  };
  const payload = parseMcpPayloadJson(rawPayload);
  const config = labels[type] || labels.result;
  const meta = payload.subtaskType || payload.type || "";
  const body = type === "result" ? payload : (payload.input || payload);
  const pairedPayload = pairedRawPayload ? parseMcpPayloadJson(pairedRawPayload) : null;
  const pairedConfig = pairedPayload ? (labels[pairedType] || labels.result) : null;
  const pairedBody = pairedPayload || null;
  const loading = !pairedConfig && type === "call" && payload.status === "running";

  return `
    <details class="mcp-history subtask-history subtask-history--${type}${pairedType ? ` subtask-history--with-${pairedType}` : ""}${loading ? " mcp-history--loading" : ""}">
      <summary class="mcp-history-head">
        <span class="mcp-history-badge">${pairedConfig ? `${config.badge} + ${pairedConfig.badge}` : config.badge}</span>
        <div>
          <strong>${escapeHtml(config.title)}</strong>
          ${meta ? `<small>${escapeHtml(meta)}</small>` : ""}
        </div>
        ${loading ? `<span class="history-loading"><i></i>分析中</span>` : `<span class="history-state">${pairedConfig ? "已完成" : ""}</span>`}
        <span class="mcp-history-toggle">详情</span>
      </summary>
      <div class="mcp-history-section">
        <span>${config.badge}</span>
        <pre>${escapeHtml(formatJson(body))}</pre>
      </div>
      ${pairedConfig ? `
        <div class="mcp-history-section">
          <span>${pairedConfig.badge}</span>
          <pre>${escapeHtml(formatJson(pairedBody))}</pre>
        </div>
      ` : ""}
    </details>
  `;
}

function renderMcpHistoryCard(type, rawPayload, pairedType = null, pairedRawPayload = null) {
  const payload = parseMcpPayloadJson(rawPayload);
  const labels = {
    call: { badge: "工具", title: "MCP", body: "arguments" },
    result: { badge: "结果", title: "MCP", body: "result" },
    rejected: { badge: "拒绝", title: "MCP", body: "arguments" },
  };
  const config = labels[type] || labels.result;
  const meta = payload.serverName || payload.server || "";
  const body = type === "result" ? payload : (payload.arguments || payload);

  return `
    <details class="mcp-history mcp-history--${type}">
      <summary class="mcp-history-head">
        <span class="mcp-history-badge">${config.badge}</span>
        <div>
          <strong>${escapeHtml(config.title)}</strong>
          ${meta ? `<small>${escapeHtml(meta)}</small>` : ""}
        </div>
        <span class="history-state">${type === "result" ? "已完成" : type === "rejected" ? "已拒绝" : ""}</span>
        <span class="mcp-history-toggle">详情</span>
      </summary>
      <pre>${escapeHtml(formatJson(body))}</pre>
    </details>
  `;
}

function renderMcpHistoryGroup(type, rawPayload, pairedType = null, pairedRawPayload = null) {
  const labels = {
    call: { badge: "工具", title: "MCP" },
    result: { badge: "结果", title: "MCP" },
    rejected: { badge: "拒绝", title: "MCP" },
  };
  const payload = parseMcpPayloadJson(rawPayload);
  const config = labels[type] || labels.result;
  const meta = payload.serverName || payload.server || "";
  const body = type === "result" ? payload : (payload.arguments || payload);
  const pairedPayload = pairedRawPayload ? parseMcpPayloadJson(pairedRawPayload) : null;
  const pairedConfig = pairedPayload ? (labels[pairedType] || labels.result) : null;
  const pairedBody = pairedPayload
    ? (pairedType === "result" ? pairedPayload : (pairedPayload.arguments || pairedPayload))
    : null;
  const loading = !pairedConfig && type === "call" && payload.status === "running";

  return `
    <details class="mcp-history mcp-history--${type}${pairedType ? ` mcp-history--with-${pairedType}` : ""}${loading ? " mcp-history--loading" : ""}">
      <summary class="mcp-history-head">
        <span class="mcp-history-badge">${pairedConfig ? `${config.badge} + ${pairedConfig.badge}` : config.badge}</span>
        <div>
          <strong>${escapeHtml(config.title)}</strong>
          ${meta ? `<small>${escapeHtml(meta)}</small>` : ""}
        </div>
        ${loading ? `<span class="history-loading"><i></i>执行中</span>` : `<span class="history-state">${pairedType === "result" || type === "result" ? "已完成" : pairedType === "rejected" || type === "rejected" ? "已拒绝" : ""}</span>`}
        <span class="mcp-history-toggle">详情</span>
      </summary>
      <div class="mcp-history-section">
        <span>${config.badge}</span>
        <pre>${escapeHtml(formatJson(body))}</pre>
      </div>
      ${pairedConfig ? `
        <div class="mcp-history-section">
          <span>${pairedConfig.badge}</span>
          <pre>${escapeHtml(formatJson(pairedBody))}</pre>
        </div>
      ` : ""}
    </details>
  `;
}

function parseMcpPayloadJson(value) {
  try {
    const parsed = JSON.parse(String(value || "{}"));
    return parsed && typeof parsed === "object" ? parsed : { value: parsed };
  } catch {
    return { value: String(value || "") };
  }
}

function stringifyMcpPayload(value) {
  if (typeof value === "string") {
    const text = value.trim();
    return text || "{}";
  }
  try {
    return JSON.stringify(value ?? {});
  } catch {
    return JSON.stringify({ value: String(value ?? "") });
  }
}

function agentServiceStatusText(status) {
  const normalized = String(status || "MISSING").toUpperCase();
  if (normalized === "SUCCESS") {
    return "已同步";
  }
  if (normalized === "FAILED") {
    return "同步失败";
  }
  if (normalized === "PENDING") {
    return "同步中";
  }
  return "未同步";
}

function agentServiceTagType(status) {
  const normalized = String(status || "").toUpperCase();
  if (normalized === "SUCCESS") {
    return "success";
  }
  if (normalized === "FAILED") {
    return "danger";
  }
  if (normalized === "PENDING") {
    return "warning";
  }
  return "info";
}

function nextPaint() {
  return new Promise((resolve) => {
    requestAnimationFrame(() => resolve());
  });
}

function updateSpotlight(event) {
  const target = event.target?.closest?.(
    ".conversation-list, .chat-panel, .composer, .table-surface, .server-form, .active-model, .conversation-item, .bubble, .mcp-history, .connection-panel, .el-dialog, .el-message-box",
  );
  if (!target) {
    return;
  }
  const rect = target.getBoundingClientRect();
  target.style.setProperty("--spot-x", `${event.clientX - rect.left}px`);
  target.style.setProperty("--spot-y", `${event.clientY - rect.top}px`);
}

function compactPayload(payload) {
  return Object.fromEntries(
    Object.entries(payload).map(([key, value]) => {
      if (typeof value !== "string") {
        return [key, value];
      }
      const trimmed = value.trim();
      return [key, trimmed === "" ? null : trimmed];
    }),
  );
}

function blankProviderForm() {
  return {
    name: "",
    type: "ollama",
    code: "",
    baseUrl: "",
    apiKey: "",
    remark: "",
  };
}

function blankModelForm() {
  return {
    name: "",
    modelKey: "",
    type: "CHAT",
    enabled: false,
    extraParamsText: "{}",
    remark: "",
  };
}

function blankMcpForm() {
  return {
    name: "",
    code: "",
    transportType: "streamable_http",
    endpointUrl: "",
    authToken: "",
    command: "",
    argsText: "[]",
    envText: "{}",
    headersText: "{}",
    toolsText: "[]",
    enabled: false,
    remark: "",
  };
}

function blankSkillForm() {
  return {
    key: "",
    directoryName: "",
    skillMarkdown: "",
    openAiYaml: "",
  };
}

function initialMessages() {
  return [
    {
      id: makeId(),
      role: "assistant",
      title: "Home Agent",
      content: "直接描述服务器问题或运维目标，我会结合目标服务器上下文完成分析和处理；涉及敏感操作时会先请求你的授权。",
      html: "直接描述服务器问题或运维目标，我会结合目标服务器上下文完成分析和处理；涉及敏感操作时会先请求你的授权。",
    },
  ];
}

const activeView = ref("models");
const baseUrl = ref(localStorage.getItem("home-agent-base-url") || "");
const modelTypes = ["CHAT", "EMBEDDING", "RERANK"];
const catalog = ref({ providers: [], activeModels: {} });
const servers = ref([]);
const mcpServers = ref([]);
const skills = ref([]);
const conversations = ref([]);
const conversationHasMore = ref(true);
const conversationPageSize = 15;
const currentConversationId = ref(localStorage.getItem("home-agent-current-conversation") || "");
const messages = ref(initialMessages());
const chatDraft = ref("");
const targetServerId = ref(null);
const serverTagsText = ref("");
const chatView = ref(null);

const serverForm = reactive({
  name: "",
  host: "",
  agentServiceAuthToken: "",
  sshPort: 22,
  sshUser: "root",
});

const providerDialog = reactive({
  visible: false,
  editing: null,
  form: blankProviderForm(),
});

const modelDialog = reactive({
  visible: false,
  provider: null,
  editing: null,
  form: blankModelForm(),
});

const mcpDialog = reactive({
  visible: false,
  editing: null,
  form: blankMcpForm(),
});

const skillDialog = reactive({
  visible: false,
  title: "编辑 Skill",
  editing: null,
  form: blankSkillForm(),
});

const loading = reactive({
  bootstrap: false,
  catalog: false,
  providerSave: false,
  modelSave: false,
  mcp: false,
  mcpSave: false,
  skills: false,
  skillSave: false,
  skillUpload: false,
  servers: false,
  conversations: false,
  conversationsMore: false,
  messages: false,
  chat: false,
});

const canRegenerate = computed(() => Boolean(
  currentConversationId.value
  && !loading.chat
  && messages.value.some((message) => message.role === "user"),
));

function canRegenerateMessage(message) {
  if (!canRegenerate.value || message?.role !== "user") {
    return false;
  }
  const lastUserIndex = messages.value.map((item) => item.role).lastIndexOf("user");
  return lastUserIndex >= 0 && messages.value[lastUserIndex]?.id === message.id;
}

const providers = computed(() => catalog.value.providers || []);
const enabledMcpCount = computed(() => mcpServers.value.filter((server) => server.enabled).length);
const mcpToolCount = computed(() => mcpServers.value.reduce((total, server) => total + ((server.tools || []).length), 0));

watch(baseUrl, (value) => {
  localStorage.setItem("home-agent-base-url", value);
});

watch(currentConversationId, (value) => {
  if (value) {
    localStorage.setItem("home-agent-current-conversation", value);
  } else {
    localStorage.removeItem("home-agent-current-conversation");
  }
});

async function api(path, options = {}) {
  const requestBaseUrl = baseUrl.value.trim().replace(/\/$/, "");
  const response = await fetch(`${requestBaseUrl}${path}`, {
    headers: { "Content-Type": "application/json" },
    ...options,
  });
  const result = await response.json().catch(() => ({
    success: false,
    message: `HTTP ${response.status}`,
  }));
  if (!response.ok || !result.success) {
    throw new Error(result.message || `请求失败: HTTP ${response.status}`);
  }
  return result.data;
}

async function bootstrap() {
  loading.bootstrap = true;
  try {
    await Promise.all([loadCatalog(), loadMcpServers(), loadSkills(), refreshServers(), loadConversations()]);
  } finally {
    loading.bootstrap = false;
  }
}

async function loadConversations() {
  loading.conversations = true;
  try {
    await loadConversationsOnly();
    if (conversations.value.length === 0) {
      await createConversation(false);
      return;
    }
    const exists = conversations.value.some((item) => item.id === currentConversationId.value);
    const nextId = exists ? currentConversationId.value : conversations.value[0].id;
    if (nextId) {
      await selectConversation(nextId);
    }
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.conversations = false;
  }
}

async function loadMoreConversations() {
  if (loading.conversations || loading.conversationsMore || !conversationHasMore.value) {
    return;
  }
  loading.conversationsMore = true;
  try {
    await loadConversationPage(conversations.value.length, false);
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.conversationsMore = false;
  }
}

async function createConversation(showMessage = true) {
  loading.conversations = true;
  try {
    const conversation = await api("/api/command/chat/conversations", {
      method: "POST",
      body: JSON.stringify({ title: "新会话" }),
    });
    currentConversationId.value = conversation.id;
    messages.value = initialMessages();
    await loadConversationsOnly();
    if (showMessage) {
      ElMessage.success("会话已创建");
    }
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.conversations = false;
  }
}

async function loadConversationsOnly() {
  await loadConversationPage(0, true);
}

async function loadConversationPage(offset = 0, reset = false) {
  const page = await api(`/api/command/chat/conversations?offset=${offset}&limit=${conversationPageSize}`) || [];
  conversationHasMore.value = page.length === conversationPageSize;
  if (reset) {
    conversations.value = page;
    return;
  }
  const existingIds = new Set(conversations.value.map((conversation) => conversation.id));
  conversations.value = conversations.value.concat(page.filter((conversation) => !existingIds.has(conversation.id)));
}

async function deleteConversation(conversation) {
  try {
    await ElMessageBox.confirm(`删除会话「${conversation.title || "新会话"}」及其全部消息？`, "删除确认", {
      type: "warning",
    });
    await api(`/api/command/chat/conversations/${encodeURIComponent(conversation.id)}`, { method: "DELETE" });
    ElMessage.success("会话已删除");
    await loadConversationsOnly();
    if (conversation.id === currentConversationId.value) {
      const nextConversation = conversations.value[0];
      if (nextConversation) {
        await selectConversation(nextConversation.id);
      } else {
        currentConversationId.value = "";
        messages.value = initialMessages();
      }
    }
  } catch (error) {
    if (error !== "cancel" && error !== "close") {
      ElMessage.error(error.message);
    }
  }
}

async function selectConversation(conversationId) {
  if (!conversationId) {
    return;
  }
  currentConversationId.value = conversationId;
  loading.messages = true;
  try {
    const persistedMessages = await api(`/api/command/chat/conversations/${conversationId}/messages`) || [];
    messages.value = persistedMessages.length ? persistedMessages.map(toViewMessage) : initialMessages();
    await scrollChatToBottom();
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.messages = false;
  }
}

async function loadCatalog() {
  loading.catalog = true;
  try {
    catalog.value = await api("/api/admin/models") || { providers: [], activeModels: {} };
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.catalog = false;
  }
}

function activeModelName(type) {
  return catalog.value.activeModels?.[type]?.name || "未启用";
}

function activeModelMeta(type) {
  const model = catalog.value.activeModels?.[type];
  return model ? `${model.providerName || "unknown"} / ${model.modelKey}` : "当前类型没有可用模型";
}

function openProviderDialog(provider) {
  providerDialog.editing = provider || null;
  providerDialog.form = provider
    ? {
        name: provider.name || "",
        type: provider.type || "ollama",
        code: provider.code || "",
        baseUrl: provider.baseUrl || "",
        apiKey: provider.apiKey || "",
        remark: provider.remark || "",
      }
    : blankProviderForm();
  providerDialog.visible = true;
}

async function saveProvider() {
  const form = compactPayload(providerDialog.form);
  if (!form.name || !form.type) {
    ElMessage.warning("请填写提供商名称和类型");
    return;
  }
  loading.providerSave = true;
  try {
    const editing = providerDialog.editing;
    await api(editing ? `/api/admin/models/providers/${editing.id}` : "/api/admin/models/providers", {
      method: editing ? "PUT" : "POST",
      body: JSON.stringify(form),
    });
    providerDialog.visible = false;
    ElMessage.success("提供商已保存");
    await loadCatalog();
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.providerSave = false;
  }
}

async function deleteProvider(provider) {
  try {
    await ElMessageBox.confirm(`删除提供商「${provider.name}」会同步删除其下模型，是否继续？`, "删除确认", {
      type: "warning",
    });
    await api(`/api/admin/models/providers/${provider.id}`, { method: "DELETE" });
    ElMessage.success("提供商已删除");
    await loadCatalog();
  } catch (error) {
    if (error !== "cancel" && error !== "close") {
      ElMessage.error(error.message || "删除已取消");
    }
  }
}

function openModelDialog(provider, model) {
  modelDialog.provider = provider;
  modelDialog.editing = model || null;
  modelDialog.form = model
    ? {
        name: model.name || "",
        modelKey: model.modelKey || "",
        type: model.type || "CHAT",
        enabled: Boolean(model.enabled),
        extraParamsText: formatJson(model.extraParams || {}),
        remark: model.remark || "",
      }
    : blankModelForm();
  modelDialog.visible = true;
}

async function saveModel() {
  const provider = modelDialog.provider;
  const form = compactPayload(modelDialog.form);
  if (!provider || !form.name || !form.modelKey || !form.type) {
    ElMessage.warning("请填写模型名称、标识和类型");
    return;
  }
  let extraParams;
  try {
    extraParams = parseExtraParams(form.extraParamsText);
  } catch (error) {
    ElMessage.warning(error.message);
    return;
  }
  const payload = {
    name: form.name,
    modelKey: form.modelKey,
    type: form.type,
    enabled: Boolean(form.enabled),
    extraParams,
    remark: form.remark,
  };
  loading.modelSave = true;
  try {
    const editing = modelDialog.editing;
    await api(
      editing ? `/api/admin/models/items/${editing.id}` : `/api/admin/models/providers/${provider.id}/items`,
      {
        method: editing ? "PUT" : "POST",
        body: JSON.stringify(payload),
      },
    );
    modelDialog.visible = false;
    ElMessage.success("模型已保存");
    await loadCatalog();
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.modelSave = false;
  }
}

function formatJsonArray(value) {
  if (!value || value.length === 0) {
    return "[]";
  }
  return JSON.stringify(value);
}

function formatJson(value) {
  if (!value || Object.keys(value).length === 0) {
    return "{}";
  }
  return JSON.stringify(value, null, 2);
}

function parseExtraParams(value) {
  const text = String(value || "").trim();
  if (!text) {
    return {};
  }
  const parsed = JSON.parse(text);
  if (!parsed || Array.isArray(parsed) || typeof parsed !== "object") {
    throw new Error("额外参数必须是 JSON 对象");
  }
  return parsed;
}

function parseJsonObject(value, label) {
  const text = String(value || "").trim();
  if (!text) {
    return {};
  }
  const parsed = JSON.parse(text);
  if (!parsed || Array.isArray(parsed) || typeof parsed !== "object") {
    throw new Error(`${label} 必须是 JSON 对象`);
  }
  return parsed;
}

function parseJsonArray(value, label) {
  const text = String(value || "").trim();
  if (!text) {
    return [];
  }
  const parsed = JSON.parse(text);
  if (!Array.isArray(parsed)) {
    throw new Error(`${label} 必须是 JSON 数组`);
  }
  return parsed;
}

function hasExtraParams(model) {
  return Boolean(model?.extraParams && Object.keys(model.extraParams).length > 0);
}

async function toggleModel(model) {
  try {
    await api(`/api/admin/models/items/${model.id}/${model.enabled ? "disable" : "enable"}`, {
      method: "POST",
    });
    ElMessage.success(model.enabled ? "模型已停用" : "模型已启用");
    await loadCatalog();
  } catch (error) {
    ElMessage.error(error.message);
  }
}

async function deleteModel(model) {
  try {
    await ElMessageBox.confirm(`删除模型「${model.name}」？`, "删除确认", { type: "warning" });
    await api(`/api/admin/models/items/${model.id}`, { method: "DELETE" });
    ElMessage.success("模型已删除");
    await loadCatalog();
  } catch (error) {
    if (error !== "cancel" && error !== "close") {
      ElMessage.error(error.message || "删除已取消");
    }
  }
}

async function loadMcpServers() {
  loading.mcp = true;
  try {
    mcpServers.value = await api("/api/admin/mcp/servers") || [];
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.mcp = false;
  }
}

async function loadSkills() {
  loading.skills = true;
  try {
    skills.value = await api("/api/command/chat/skills") || [];
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.skills = false;
  }
}

async function openSkillDialog(skill) {
  loading.skills = true;
  try {
    const detail = await api(`/api/command/chat/skills/${encodeURIComponent(skill.key)}`);
    skillDialog.editing = skill;
    skillDialog.title = `编辑 Skill · ${detail.name || detail.key}`;
    skillDialog.form = {
      key: detail.key || "",
      directoryName: detail.directoryName || "",
      skillMarkdown: detail.skillMarkdown || "",
      openAiYaml: detail.openAiYaml || "",
    };
    skillDialog.visible = true;
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.skills = false;
  }
}

async function saveSkill() {
  const key = skillDialog.form.key;
  if (!key || !skillDialog.form.skillMarkdown.trim()) {
    ElMessage.warning("SKILL.md 内容不能为空");
    return;
  }
  loading.skillSave = true;
  try {
    const detail = await api(`/api/command/chat/skills/${encodeURIComponent(key)}`, {
      method: "PUT",
      body: JSON.stringify({
        skillMarkdown: skillDialog.form.skillMarkdown,
        openAiYaml: skillDialog.form.openAiYaml,
      }),
    });
    skillDialog.form = {
      key: detail.key || "",
      directoryName: detail.directoryName || "",
      skillMarkdown: detail.skillMarkdown || "",
      openAiYaml: detail.openAiYaml || "",
    };
    skillDialog.visible = false;
    ElMessage.success("Skill 已保存");
    await loadSkills();
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.skillSave = false;
  }
}

async function uploadSkillPackage(uploadFile) {
  const raw = uploadFile?.raw;
  if (!raw) {
    return;
  }
  if (!raw.name.toLowerCase().endsWith(".zip")) {
    ElMessage.warning("仅支持上传 zip 格式的 skill 包");
    return;
  }
  const formData = new FormData();
  formData.append("file", raw);
  loading.skillUpload = true;
  try {
    const requestBaseUrl = baseUrl.value.trim().replace(/\/$/, "");
    const response = await fetch(`${requestBaseUrl}/api/command/chat/skills/upload`, {
      method: "POST",
      body: formData,
    });
    const result = await response.json().catch(() => ({
      success: false,
      message: `HTTP ${response.status}`,
    }));
    if (!response.ok || !result.success) {
      throw new Error(result.message || `上传失败: HTTP ${response.status}`);
    }
    skills.value = result.data || [];
    ElMessage.success("Skill 包已导入");
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.skillUpload = false;
  }
}

function openMcpDialog(server) {
  mcpDialog.editing = server || null;
  mcpDialog.form = server
    ? {
        name: server.name || "",
        code: server.code || "",
        transportType: server.transportType || "streamable_http",
        endpointUrl: server.endpointUrl || "",
        authToken: server.authToken || "",
        command: server.command || "",
        argsText: formatJsonArray(server.args || []),
        envText: formatJson(server.env || {}),
        headersText: formatJson(server.headers || {}),
        toolsText: formatJson(server.tools || []),
        enabled: Boolean(server.enabled),
        remark: server.remark || "",
      }
    : blankMcpForm();
  mcpDialog.visible = true;
}

async function saveMcp() {
  const form = compactPayload(mcpDialog.form);
  if (!form.name || !form.code || !form.transportType) {
    ElMessage.warning("请填写 MCP 名称、编码和传输类型");
    return;
  }
  let args;
  let env;
  let headers;
  let tools;
  try {
    args = parseJsonArray(form.argsText, "Args");
    env = parseJsonObject(form.envText, "Env");
    headers = parseJsonObject(form.headersText, "Headers");
    tools = parseJsonArray(form.toolsText, "Tools");
  } catch (error) {
    ElMessage.warning(error.message);
    return;
  }
  const payload = {
    name: form.name,
    code: form.code,
    transportType: form.transportType,
    endpointUrl: form.endpointUrl,
    authToken: form.authToken,
    command: form.command,
    args,
    env,
    headers,
    tools,
    enabled: Boolean(form.enabled),
    remark: form.remark,
  };
  loading.mcpSave = true;
  try {
    const editing = mcpDialog.editing;
    await api(editing ? `/api/admin/mcp/servers/${editing.id}` : "/api/admin/mcp/servers", {
      method: editing ? "PUT" : "POST",
      body: JSON.stringify(payload),
    });
    mcpDialog.visible = false;
    ElMessage.success("MCP 服务已保存");
    await loadMcpServers();
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.mcpSave = false;
  }
}

async function toggleMcp(server) {
  try {
    await api(`/api/admin/mcp/servers/${server.id}/${server.enabled ? "disable" : "enable"}`, { method: "POST" });
    ElMessage.success(server.enabled ? "MCP 服务已停用" : "MCP 服务已启用");
    await loadMcpServers();
  } catch (error) {
    ElMessage.error(error.message);
  }
}

async function syncMcpTools(server) {
  try {
    await api(`/api/admin/mcp/servers/${server.id}/sync-tools`, { method: "POST" });
    ElMessage.success("MCP tools 已同步");
    await loadMcpServers();
  } catch (error) {
    ElMessage.error(error.message);
  }
}

async function deleteMcp(server) {
  try {
    await ElMessageBox.confirm(`删除 MCP 服务「${server.name}」？`, "删除确认", { type: "warning" });
    await api(`/api/admin/mcp/servers/${server.id}`, { method: "DELETE" });
    ElMessage.success("MCP 服务已删除");
    await loadMcpServers();
  } catch (error) {
    if (error !== "cancel" && error !== "close") {
      ElMessage.error(error.message || "删除已取消");
    }
  }
}

async function refreshServers() {
  loading.servers = true;
  try {
    servers.value = await api("/api/servers");
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    loading.servers = false;
  }
}

async function createServer() {
  const payload = {
    ...compactPayload(serverForm),
    tags: serverTagsText.value.split(",").map((item) => item.trim()).filter(Boolean),
    authType: "password",
  };
  if (!payload.name || !payload.host || !payload.sshUser) {
    ElMessage.warning("请填写服务器名称、Host 和 SSH 用户");
    return false;
  }
  loading.servers = true;
  try {
    await api("/api/servers", {
      method: "POST",
      body: JSON.stringify(payload),
    });
    ElMessage.success("服务器已新增");
    Object.assign(serverForm, { name: "", host: "", agentServiceAuthToken: "", sshPort: 22, sshUser: "root" });
    serverTagsText.value = "";
    await refreshServers();
    return true;
  } catch (error) {
    ElMessage.error(error.message);
    return false;
  } finally {
    loading.servers = false;
  }
}

async function syncAgentService(server) {
  server.agentSyncing = true;
  try {
    const updated = await api(`/api/servers/${server.id}/agent-service/sync`, { method: "POST" });
    Object.assign(server, updated || {});
    ElMessage.success(server.agentServiceStatus === "SUCCESS" ? "Agent 已同步" : "Agent 同步失败，已保持停用");
  } catch (error) {
    ElMessage.error(error.message);
  } finally {
    server.agentSyncing = false;
  }
}

function appendMessage(role, title, content, options = {}) {
  const markdown = Boolean(options.markdown);
  const message = {
    id: makeId(),
    role,
    title,
    content,
    html: markdown ? renderAssistantContent(content) : escapeHtml(content),
    markdown,
    pendingMcp: null,
    streaming: Boolean(options.streaming),
  };
  messages.value.push(message);
  nextTick(() => {
    chatView.value?.scrollToBottom();
  });
  return message;
}

function toViewMessage(message) {
  const role = message.role === "user" ? "user" : "assistant";
  const title = role === "user" ? "You" : "Home Agent";
  const markdown = role === "assistant";
  const content = message.content || "";
  return {
    id: message.id || makeId(),
    role,
    title,
    content,
    html: markdown ? renderAssistantContent(content) : escapeHtml(content),
    markdown,
    pendingMcp: null,
    streaming: false,
  };
}

async function scrollChatToBottom() {
  await nextTick();
  chatView.value?.scrollToBottom();
}

async function appendToMessage(message, content) {
  const reactiveMessage = messages.value.find((item) => item.id === message.id);
  if (!reactiveMessage) {
    return;
  }
  reactiveMessage.content += content;
  reactiveMessage.html = reactiveMessage.markdown ? renderAssistantContent(reactiveMessage.content) : escapeHtml(reactiveMessage.content);
  await nextTick();
  chatView.value?.scrollToBottom();
  await nextPaint();
}

function setPendingMcp(message, payload) {
  const payloadJSON = typeof payload === "string" ? parseMcpPayloadJson(payload) : (payload || {});
  const reactiveMessage = messages.value.find((item) => item.id === message.id);
  if (!reactiveMessage) {
    return;
  }
  reactiveMessage.pendingMcp = {
    confirmationId: payloadJSON.confirmationId,
    serverName: payloadJSON.serverName,
    arguments: payloadJSON.arguments || {},
    status: "pending",
  };
  const callPayload = stringifyMcpPayload(payloadJSON);
  reactiveMessage.content = `${reactiveMessage.content || ""}\n\n<MCP_CALL>${callPayload}</MCP_CALL>\n\n检测到需要执行服务器 Agent 操作，请确认是否执行。`;
  reactiveMessage.html = renderAssistantContent(reactiveMessage.content);
}

async function appendMcpCall(message, payload) {
  const payloadJSON = typeof payload === "string" ? parseMcpPayloadJson(payload) : (payload || {});
  const reactiveMessage = messages.value.find((item) => item.id === message.id);
  if (!reactiveMessage) {
    return;
  }
  if (reactiveMessage.pendingMcp) {
    reactiveMessage.pendingMcp.status = "running";
    return;
  }
  payloadJSON.status = "running";
  const callPayload = stringifyMcpPayload(payloadJSON);
  reactiveMessage.content = `${reactiveMessage.content || ""}\n\n<MCP_CALL>${callPayload}</MCP_CALL>\n\n`;
  reactiveMessage.html = renderAssistantContent(reactiveMessage.content);
  await nextTick();
  chatView.value?.scrollToBottom();
}

function markPendingMcp(message, status) {
  const reactiveMessage = messages.value.find((item) => item.id === message.id);
  if (reactiveMessage?.pendingMcp) {
    reactiveMessage.pendingMcp.status = status;
  }
}

function clearPendingMcp(message) {
  const reactiveMessage = messages.value.find((item) => item.id === message.id);
  if (reactiveMessage) {
    reactiveMessage.pendingMcp = null;
  }
}

function resetAssistantMessage(message) {
  const reactiveMessage = messages.value.find((item) => item.id === message.id);
  if (!reactiveMessage) {
    return;
  }
  reactiveMessage.pendingMcp = null;
  reactiveMessage.content = "";
  reactiveMessage.html = "";
  reactiveMessage.streaming = false;
}

function setMessageStreaming(message, streaming) {
  const reactiveMessage = messages.value.find((item) => item.id === message.id);
  if (reactiveMessage) {
    reactiveMessage.streaming = Boolean(streaming);
  }
}

async function appendMcpResult(message, payload) {
  const resultPayload = stringifyMcpPayload(payload);
  const reactiveMessage = messages.value.find((item) => item.id === message.id);
  if (reactiveMessage) {
    reactiveMessage.pendingMcp = null;
  }
  await appendToMessage(message, `\n\nMCP_RESULT: ${resultPayload}\n\n`);
}

async function appendMcpRejected(message, payload) {
  const rejectedPayload = stringifyMcpPayload(payload);
  const reactiveMessage = messages.value.find((item) => item.id === message.id);
  if (reactiveMessage) {
    reactiveMessage.pendingMcp = null;
  }
  await appendToMessage(message, `\n\nMCP_REJECTED: ${rejectedPayload}\n\n`);
}

async function appendSubtaskCall(message, payload) {
  const payloadJSON = typeof payload === "string" ? parseMcpPayloadJson(payload) : (payload || {});
  payloadJSON.status = "running";
  const callPayload = stringifyMcpPayload(payloadJSON);
  const reactiveMessage = messages.value.find((item) => item.id === message.id);
  if (!reactiveMessage) {
    return;
  }
  reactiveMessage.content = `${reactiveMessage.content || ""}\n\n<SUBTASK_CALL>${callPayload}</SUBTASK_CALL>\n\n`;
  reactiveMessage.html = renderAssistantContent(reactiveMessage.content);
  await nextTick();
  chatView.value?.scrollToBottom();
}

async function appendSubtaskResult(message, payload) {
  const resultPayload = stringifyMcpPayload(payload);
  await appendToMessage(message, `\n\nSUBTASK_RESULT: ${resultPayload}\n\n`);
}

async function confirmPendingMcp(message, approved) {
  const reactiveMessage = messages.value.find((item) => item.id === message.id);
  const pending = reactiveMessage?.pendingMcp;
  if (!pending || pending.status !== "pending") {
    return;
  }
  pending.status = approved ? "approving" : "rejecting";
  try {
    await api("/api/command/chat/mcp-confirm", {
      method: "POST",
      body: JSON.stringify({
        confirmationId: pending.confirmationId,
        approved,
      }),
    });
    pending.status = approved ? "approved" : "rejected";
    reactiveMessage.content = `${reactiveMessage.content || ""}\n\n${approved ? "已确认执行服务器 Agent 操作，等待结果。" : "已拒绝执行服务器 Agent 操作，等待替代方案。"}`;
    reactiveMessage.html = renderAssistantContent(reactiveMessage.content);
  } catch (error) {
    pending.status = "pending";
    ElMessage.error(error.message);
  }
}

function updateMessageTitle(message, title) {
  const reactiveMessage = messages.value.find((item) => item.id === message.id);
  if (reactiveMessage) {
    reactiveMessage.title = title;
  }
}

function chatStreamHandlers(assistantMessage) {
  return {
    onSession: (conversation) => {
      if (conversation?.id) {
        currentConversationId.value = conversation.id;
      }
    },
    onToken: (token) => appendToMessage(assistantMessage, token),
    onModel: (model) => {
      updateMessageTitle(assistantMessage, model?.name ? `Home Agent · ${model.name}` : "Home Agent");
    },
    onMcp: (servers) => {
      if (Array.isArray(servers) && servers.length > 0) {
        updateMessageTitle(assistantMessage, `Home Agent · MCP ${servers.length}`);
      }
    },
    onPendingMcpCall: (payload) => {
      updateMessageTitle(assistantMessage, "Home Agent · 等待确认");
      setPendingMcp(assistantMessage, payload);
    },
    onMcpCall: async (payload) => {
      await appendMcpCall(assistantMessage, payload);
      updateMessageTitle(assistantMessage, "Home Agent · MCP 执行中");
    },
    onMcpResult: async (payload) => {
      await appendMcpResult(assistantMessage, payload);
      updateMessageTitle(assistantMessage, "Home Agent · 工具结果已返回");
    },
    onMcpRejected: async (payload) => {
      await appendMcpRejected(assistantMessage, payload);
      updateMessageTitle(assistantMessage, "Home Agent · 已拒绝工具调用");
    },
    onSubtaskCall: async (payload) => {
      await appendSubtaskCall(assistantMessage, payload);
      updateMessageTitle(assistantMessage, "Home Agent · 子任务分析中");
    },
    onSubtaskResult: async (payload) => {
      await appendSubtaskResult(assistantMessage, payload);
      updateMessageTitle(assistantMessage, "Home Agent · 子任务结果已返回");
    },
  };
}

async function sendMessage() {
  const message = chatDraft.value.trim();
  if (!message) {
    return;
  }
  if (!currentConversationId.value) {
    await createConversation(false);
  }
  appendMessage("user", "You", message);
  chatDraft.value = "";
  loading.chat = true;
  const assistantMessage = appendMessage("assistant", "Home Agent", "", { markdown: true, streaming: true });
  try {
    await postChatStream({
      message: buildChatMessage(message),
      displayMessage: message,
      conversationId: currentConversationId.value,
      ...chatStreamHandlers(assistantMessage),
    });
  } catch (error) {
    ElMessage.error(error.message);
    await appendToMessage(assistantMessage, `\n\n处理请求失败：${error.message}`);
  } finally {
    setMessageStreaming(assistantMessage, false);
    loading.chat = false;
    await loadConversationsOnly();
  }
}

async function regenerateLastAnswer() {
  if (!currentConversationId.value || loading.chat) {
    return;
  }
  const lastUserIndex = messages.value.map((message) => message.role).lastIndexOf("user");
  if (lastUserIndex < 0) {
    ElMessage.warning("当前会话没有可重新回答的用户消息");
    return;
  }
  messages.value = messages.value.slice(0, lastUserIndex + 1);
  loading.chat = true;
  const assistantMessage = appendMessage("assistant", "Home Agent", "", { markdown: true, streaming: true });
  try {
    await postChatStream({
      endpoint: `/api/command/chat/conversations/${encodeURIComponent(currentConversationId.value)}/regenerate`,
      ...chatStreamHandlers(assistantMessage),
    });
  } catch (error) {
    ElMessage.error(error.message);
    await appendToMessage(assistantMessage, `\n\n重新回答失败：${error.message}`);
  } finally {
    setMessageStreaming(assistantMessage, false);
    loading.chat = false;
    await loadConversationsOnly();
  }
}

function buildChatMessage(message) {
  const server = servers.value.find((item) => item.id === targetServerId.value);
  if (!server) {
    return message;
  }
  const tags = (server.tags || []).join(",");
  return `目标服务器上下文：${server.name}(${server.host})，SSH 用户 ${server.sshUser || "unknown"}${tags ? `，标签 ${tags}` : ""}。\n\n用户运维目标：${message}`;
}

async function postChatStream({
  endpoint = "/api/command/chat",
  message,
  displayMessage,
  conversationId,
  onSession,
  onToken,
  onModel,
  onMcp,
  onPendingMcpCall,
  onMcpCall,
  onMcpResult,
  onMcpRejected,
  onSubtaskCall,
  onSubtaskResult,
}) {
  const requestBaseUrl = baseUrl.value.trim().replace(/\/$/, "");
  const requestBody = message == null && displayMessage == null && conversationId == null
    ? undefined
    : JSON.stringify({ message, displayMessage, conversationId });
  const response = await fetch(`${requestBaseUrl}${endpoint}`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "Accept": "text/event-stream",
    },
    body: requestBody,
  });

  if (!response.ok || !response.body) {
    throw new Error(`聊天流请求失败: HTTP ${response.status}`);
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder("utf-8");
  const parser = createSseParser({
    onSession,
    onToken,
    onModel,
    onMcp,
    onPendingMcpCall,
    onMcpCall,
    onMcpResult,
    onMcpRejected,
    onSubtaskCall,
    onSubtaskResult,
  });
  let buffer = "";

  while (true) {
    const { value, done } = await reader.read();
    if (done) {
      break;
    }
    buffer += decoder.decode(value, { stream: true });
    buffer = await parser.feed(buffer);
  }

  buffer += decoder.decode();
  if (buffer.trim()) {
    await parser.feed(`${buffer}\n`);
  }
  await parser.flush();
}

function createSseParser(handlers) {
  let eventName = "message";
  const dataLines = [];

  const dispatch = async () => {
    const data = dataLines.join("\n");
    dataLines.length = 0;

    if (!data) {
      eventName = "message";
      return;
    }

    if (eventName === "token") {
      await handlers.onToken(parseTokenData(data));
    } else if (eventName === "session") {
      try {
        handlers.onSession?.(JSON.parse(data));
      } catch {
        handlers.onSession?.(null);
      }
    } else if (eventName === "model") {
      try {
        handlers.onModel(JSON.parse(data));
      } catch {
        handlers.onModel(null);
      }
    } else if (eventName === "mcp") {
      try {
        handlers.onMcp?.(JSON.parse(data));
      } catch {
        handlers.onMcp?.([]);
      }
    } else if (eventName === "pending_mcp_call") {
      try {
        handlers.onPendingMcpCall?.(JSON.parse(data));
      } catch {
        handlers.onPendingMcpCall?.(null);
      }
    } else if (eventName === "mcp_call") {
      try {
        handlers.onMcpCall?.(JSON.parse(data));
      } catch {
        handlers.onMcpCall?.(null);
      }
    } else if (eventName === "mcp_result") {
      try {
        handlers.onMcpResult?.(JSON.parse(data));
      } catch {
        handlers.onMcpResult?.(data);
      }
    } else if (eventName === "mcp_rejected") {
      try {
        handlers.onMcpRejected?.(JSON.parse(data));
      } catch {
        handlers.onMcpRejected?.(null);
      }
    } else if (eventName === "subtask_call") {
      try {
        handlers.onSubtaskCall?.(JSON.parse(data));
      } catch {
        handlers.onSubtaskCall?.(null);
      }
    } else if (eventName === "subtask_result") {
      try {
        handlers.onSubtaskResult?.(JSON.parse(data));
      } catch {
        handlers.onSubtaskResult?.(data);
      }
    } else if (eventName === "error") {
      throw new Error(data);
    }

    eventName = "message";
  };

  const handleLine = async (line) => {
    if (line === "") {
      await dispatch();
      return;
    }
    if (line.startsWith("event:")) {
      eventName = line.slice("event:".length).trim();
    } else if (line.startsWith("data:")) {
      const data = line.slice("data:".length).replace(/^ /, "");
      dataLines.push(data);
    }
  };

  return {
    async feed(chunk) {
      const normalized = chunk.replace(/\r\n/g, "\n");
      const lines = normalized.split("\n");
      const remainder = lines.pop() || "";
      for (const line of lines) {
        await handleLine(line);
      }
      return remainder;
    },
    async flush() {
      await dispatch();
    },
  };
}

function parseTokenData(data) {
  try {
    const parsed = JSON.parse(data);
    if (parsed && typeof parsed === "object" && typeof parsed.token === "string") {
      return parsed.token;
    }
    return typeof parsed === "string" ? parsed : data;
  } catch {
    return data;
  }
}

const appContext = reactive({
  activeView,
  baseUrl,
  modelTypes,
  catalog,
  providers,
  servers,
  mcpServers,
  skills,
  conversations,
  conversationHasMore,
  currentConversationId,
  messages,
  chatDraft,
  targetServerId,
  serverTagsText,
  serverForm,
  providerDialog,
  modelDialog,
  mcpDialog,
  skillDialog,
  loading,
  enabledMcpCount,
  mcpToolCount,
  bootstrap,
  loadCatalog,
  activeModelName,
  activeModelMeta,
  openProviderDialog,
  saveProvider,
  deleteProvider,
  openModelDialog,
  saveModel,
  formatJson,
  hasExtraParams,
  toggleModel,
  deleteModel,
  loadMcpServers,
  loadSkills,
  openSkillDialog,
  saveSkill,
  uploadSkillPackage,
  openMcpDialog,
  saveMcp,
  toggleMcp,
  syncMcpTools,
  deleteMcp,
  refreshServers,
  createServer,
  syncAgentService,
  agentServiceStatusText,
  agentServiceTagType,
  loadConversations,
  loadMoreConversations,
  createConversation,
  deleteConversation,
  selectConversation,
  canRegenerateMessage,
  confirmPendingMcp,
  sendMessage,
  regenerateLastAnswer,
});

onMounted(() => {
  document.addEventListener("pointermove", updateSpotlight, { passive: true });
  bootstrap();
});

onBeforeUnmount(() => {
  document.removeEventListener("pointermove", updateSpotlight);
});
</script>
