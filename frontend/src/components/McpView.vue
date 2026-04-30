<template>
  <section class="view">
  <header class="view-header">
    <div>
      <p class="eyebrow">Tool Runtime</p>
      <h2>MCP 服务</h2>
    </div>
    <div class="header-actions">
      <el-button :icon="Refresh" @click="loadMcpServers">刷新</el-button>
      <el-button type="primary" :icon="Plus" @click="openMcpDialog()">新增 MCP</el-button>
    </div>
  </header>

  <section class="mcp-summary">
    <div class="active-model">
      <span>已配置</span>
      <strong>{{ mcpServers.length }}</strong>
      <small>MCP 服务总数</small>
    </div>
    <div class="active-model">
      <span>已启用</span>
      <strong>{{ enabledMcpCount }}</strong>
      <small>会注入聊天上下文</small>
    </div>
    <div class="active-model">
      <span>工具数</span>
      <strong>{{ mcpToolCount }}</strong>
      <small>来自已同步 tools</small>
    </div>
  </section>

  <section class="table-surface">
    <el-table v-loading="loading.mcp" :data="mcpServers" row-key="id" empty-text="暂无 MCP 服务">
      <el-table-column type="expand">
        <template #default="{ row }">
          <div class="model-list">
            <div class="model-list-head">
              <span>工具清单</span>
              <el-button size="small" :icon="Refresh" @click="syncMcpTools(row)">同步 tools</el-button>
            </div>
            <el-table :data="row.tools || []" size="small" empty-text="暂无工具，请先同步或手动配置">
              <el-table-column prop="name" label="工具名" min-width="180" show-overflow-tooltip />
              <el-table-column prop="description" label="描述" min-width="260" show-overflow-tooltip />
            </el-table>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="name" label="名称" min-width="150" />
      <el-table-column prop="code" label="编码" min-width="150" show-overflow-tooltip />
      <el-table-column prop="transportType" label="传输" width="150">
        <template #default="{ row }">
          <el-tag effect="plain">{{ row.transportType }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="endpointUrl" label="Endpoint" min-width="260" show-overflow-tooltip />
      <el-table-column label="工具" width="90">
        <template #default="{ row }">{{ (row.tools || []).length }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '已启用' : '未启用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
      <el-table-column label="操作" width="300" fixed="right">
        <template #default="{ row }">
          <el-button size="small" :type="row.enabled ? 'warning' : 'success'" @click="toggleMcp(row)">
            {{ row.enabled ? '停用' : '启用' }}
          </el-button>
          <el-button size="small" @click="openMcpDialog(row)">编辑</el-button>
          <el-button size="small" @click="syncMcpTools(row)">同步</el-button>
          <el-button size="small" type="danger" plain @click="deleteMcp(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</section>

</template>

<script setup>
import { toRefs } from "vue";
import { Plus, Refresh } from "@element-plus/icons-vue";

const props = defineProps({ ctx: { type: Object, required: true } });
const { loading, mcpServers, enabledMcpCount, mcpToolCount } = toRefs(props.ctx);
const loadMcpServers = props.ctx.loadMcpServers;
const openMcpDialog = props.ctx.openMcpDialog;
const syncMcpTools = props.ctx.syncMcpTools;
const toggleMcp = props.ctx.toggleMcp;
const deleteMcp = props.ctx.deleteMcp;
</script>
