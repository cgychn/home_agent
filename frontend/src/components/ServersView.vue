<template>
  <section class="view">
    <header class="view-header">
      <div>
        <p class="eyebrow">Server Scope</p>
        <h2>服务器</h2>
      </div>
      <div class="header-actions">
        <el-button :icon="Refresh" @click="refreshServers">刷新</el-button>
        <el-button type="primary" :icon="Plus" @click="openServerDialog">新增服务器</el-button>
      </div>
    </header>

    <section class="table-surface">
      <el-table v-loading="loading.servers" :data="servers" row-key="id" empty-text="暂无服务器">
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="name" label="名称" min-width="140" />
        <el-table-column prop="host" label="Host" min-width="160" />
        <!-- <el-table-column prop="sshUser" label="SSH 用户" width="120" /> -->
        <!-- <el-table-column prop="sshPort" label="端口" width="90" /> -->
        <el-table-column label="Agent" min-width="220">
          <template #default="{ row }">
            <div class="agent-service-cell">
              <el-tag :type="agentServiceTagType(row.agentServiceStatus)" effect="plain">
                {{ agentServiceStatusText(row.agentServiceStatus) }}
              </el-tag>
              <small>{{ row.agentServiceEndpoint }}</small>
              <small v-if="row.agentServiceLastError" class="agent-service-error">{{ row.agentServiceLastError }}</small>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="标签" min-width="180">
          <template #default="{ row }">
            <el-tag v-for="tag in row.tags || []" :key="tag" class="tag-gap" effect="plain">{{ tag }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button size="small" :loading="row.agentSyncing" @click="syncAgentService(row)">重新同步 Agent</el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog v-model="serverDialogVisible" title="新增服务器" width="560px">
      <el-form class="server-dialog-form" :model="serverForm" label-position="top">
        <el-form-item label="名称" required>
          <el-input v-model="serverForm.name" placeholder="prod-gpu-01" />
        </el-form-item>
        <el-form-item label="Host" required>
          <el-input v-model="serverForm.host" placeholder="192.168.1.10 / example.com" />
        </el-form-item>
        <el-form-item label="Agent Service Token（可选）">
          <el-input v-model="serverForm.agentServiceAuthToken" type="password" show-password placeholder="用于访问该服务器的 http://host:8000/sse" />
        </el-form-item>
        <!-- <div class="form-row">
          <el-form-item label="SSH 端口">
            <el-input-number v-model="serverForm.sshPort" :min="1" :max="65535" controls-position="right" />
          </el-form-item>
          <el-form-item label="SSH 用户" required>
            <el-input v-model="serverForm.sshUser" />
          </el-form-item>
        </div> -->
        <el-form-item label="标签">
          <el-input v-model="serverTagsText" placeholder="gpu,prod" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="serverDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="loading.servers" @click="confirmCreateServer">确定</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup>
import { computed, ref, toRefs } from "vue";
import { Plus, Refresh } from "@element-plus/icons-vue";

const props = defineProps({ ctx: { type: Object, required: true } });
const { loading, serverForm, servers } = toRefs(props.ctx);
const serverDialogVisible = ref(false);
const serverTagsText = computed({ get: () => props.ctx.serverTagsText, set: (value) => { props.ctx.serverTagsText = value; } });
const refreshServers = props.ctx.refreshServers;
const createServer = props.ctx.createServer;
const syncAgentService = props.ctx.syncAgentService;
const agentServiceTagType = props.ctx.agentServiceTagType;
const agentServiceStatusText = props.ctx.agentServiceStatusText;

function openServerDialog() {
  Object.assign(serverForm.value, { name: "", host: "", agentServiceAuthToken: "", sshPort: 22, sshUser: "root" });
  serverTagsText.value = "";
  serverDialogVisible.value = true;
}

async function confirmCreateServer() {
  const saved = await createServer();
  if (saved) {
    serverDialogVisible.value = false;
  }
}
</script>
