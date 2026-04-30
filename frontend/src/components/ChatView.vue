<template>
  <section class="view chat-view">
    <header class="view-header chat-header">
      <div class="title-group">
        <span class="header-menu-dot">
          <el-icon><ChatDotRound /></el-icon>
        </span>
        <div>
          <p class="eyebrow">Ops Agent</p>
          <h2>服务器运维 Agent</h2>
        </div>
      </div>
      <div class="header-actions">
        <el-button :icon="Refresh" @click="loadConversations">刷新会话</el-button>
        <el-button type="primary" :icon="Plus" @click="createConversation">新会话</el-button>
      </div>
    </header>

    <div class="chat-layout">
      <aside class="conversation-list" v-loading="loading.conversations">
        <div class="conversation-tools">
          <el-input placeholder="搜索会话..." disabled>
            <template #prefix>
              <el-icon><Search /></el-icon>
            </template>
          </el-input>
        </div>

        <div class="conversation-scroll" @scroll.passive="handleConversationScroll">
          <div
            v-for="conversation in conversations"
            :key="conversation.id"
            class="conversation-item"
            :class="{ active: conversation.id === currentConversationId }"
            @click="selectConversation(conversation.id)"
          >
            <button class="conversation-main" type="button">
              <strong>{{ conversation.title || '新会话' }}</strong>
              <span>{{ conversation.topicSummary || conversation.lastMessage || '暂无消息' }}</span>
            </button>
            <el-button
              class="conversation-delete"
              size="small"
              type="danger"
              plain
              @click.stop="deleteConversation(conversation)"
            >
              删除
            </el-button>
          </div>
          <div v-if="loading.conversationsMore" class="conversation-list-state">加载更多会话...</div>
          <div v-else-if="conversations.length && !conversationHasMore" class="conversation-list-state">没有更多会话</div>
          <el-empty v-if="!conversations.length && !loading.conversations" description="暂无会话" :image-size="72" />
        </div>
      </aside>

      <section class="chat-panel">
        <div ref="chatStream" class="chat-stream" v-loading="loading.messages">
          <article v-for="message in messages" :key="message.id" class="message" :class="message.role">
            <div class="avatar">{{ message.role === 'user' ? 'YOU' : 'HA' }}</div>
            <div class="message-body">
              <div class="bubble">
                <p class="message-role">{{ message.title }}</p>
                <div v-html="message.html"></div>
                <span v-if="message.streaming" class="stream-cursor" aria-hidden="true"></span>
                <div v-if="message.pendingMcp" class="mcp-confirm">
                  <div>
                    <strong>确认执行服务器 Agent 操作</strong>
                    <span>{{ message.pendingMcp.serverName || '目标服务器' }}</span>
                  </div>
                  <div v-if="message.pendingMcp.status === 'approving' || message.pendingMcp.status === 'running'" class="inline-loading">
                    <i></i>
                    <span>{{ message.pendingMcp.status === 'running' ? '执行中' : '提交确认中' }}</span>
                  </div>
                  <pre>{{ formatJson(message.pendingMcp.arguments || {}) }}</pre>
                  <div class="mcp-confirm-actions">
                    <el-button
                      size="small"
                      type="primary"
                      :loading="message.pendingMcp.status === 'approving'"
                      :disabled="message.pendingMcp.status !== 'pending'"
                      @click="confirmPendingMcp(message, true)"
                    >
                      执行
                    </el-button>
                    <el-button
                      size="small"
                      :loading="message.pendingMcp.status === 'rejecting'"
                      :disabled="message.pendingMcp.status !== 'pending'"
                      @click="confirmPendingMcp(message, false)"
                    >
                      拒绝
                    </el-button>
                  </div>
                </div>
              </div>
              <div v-if="canRegenerateMessage(message)" class="message-actions">
                <el-tooltip content="重新回答" placement="bottom">
                  <el-button
                    class="regenerate-message-button"
                    size="small"
                    :icon="Refresh"
                    circle
                    :loading="loading.chat"
                    aria-label="重新回答"
                    @click.stop="regenerateLastAnswer"
                  />
                </el-tooltip>
              </div>
            </div>
          </article>
        </div>

        <div class="composer">
          <el-input
            v-model="chatDraft"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 6 }"
            placeholder="直接描述服务器问题或运维目标，例如：帮我看一下 8003 端口为什么不可用"
            @keydown.enter.exact.prevent="sendMessage"
          />
          <div class="composer-actions">
            <el-select v-model="targetServerId" placeholder="选择上下文服务器" filterable clearable>
              <el-option v-for="server in servers" :key="server.id" :label="`${server.name} · ${server.host}`" :value="server.id" />
            </el-select>
            <el-button type="primary" :loading="loading.chat" :icon="Promotion" @click="sendMessage">发送</el-button>
          </div>
        </div>
      </section>
    </div>
  </section>
</template>

<script setup>
import { computed, ref, toRefs } from "vue";
import { ChatDotRound, Plus, Promotion, Refresh, Search } from "@element-plus/icons-vue";

const props = defineProps({ ctx: { type: Object, required: true } });
const chatStream = ref(null);
const { loading, conversations, conversationHasMore, messages, servers } = toRefs(props.ctx);
const currentConversationId = computed(() => props.ctx.currentConversationId);
const chatDraft = computed({ get: () => props.ctx.chatDraft, set: (value) => { props.ctx.chatDraft = value; } });
const targetServerId = computed({ get: () => props.ctx.targetServerId, set: (value) => { props.ctx.targetServerId = value; } });
const loadConversations = props.ctx.loadConversations;
const loadMoreConversations = props.ctx.loadMoreConversations;
const createConversation = props.ctx.createConversation;
const selectConversation = props.ctx.selectConversation;
const deleteConversation = props.ctx.deleteConversation;
const formatJson = props.ctx.formatJson;
const confirmPendingMcp = props.ctx.confirmPendingMcp;
const canRegenerateMessage = props.ctx.canRegenerateMessage;
const regenerateLastAnswer = props.ctx.regenerateLastAnswer;
const sendMessage = props.ctx.sendMessage;

function scrollToBottom() {
  if (chatStream.value) {
    chatStream.value.scrollTop = chatStream.value.scrollHeight;
  }
}

function handleConversationScroll(event) {
  const target = event.currentTarget;
  if (!target || target.scrollTop + target.clientHeight < target.scrollHeight - 24) {
    return;
  }
  loadMoreConversations();
}

defineExpose({ scrollToBottom });
</script>
