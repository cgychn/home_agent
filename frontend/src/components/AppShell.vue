<template>
  <aside class="side-nav">
    <div class="brand">
      <div class="brand-mark">HA</div>
      <div>
        <p>CPS Console</p>
        <h1>Home Agent</h1>
      </div>
    </div>

    <el-menu :default-active="activeView" class="nav-menu" @select="activeView = $event">
      <el-menu-item index="models">
        <el-icon><Cpu /></el-icon>
        <span>模型管理</span>
      </el-menu-item>
      <el-menu-item index="chat">
        <el-icon><ChatDotRound /></el-icon>
        <span>运维助手</span>
      </el-menu-item>
      <el-menu-item index="mcp">
        <el-icon><Connection /></el-icon>
        <span>MCP 服务</span>
      </el-menu-item>
      <el-menu-item index="skills">
        <el-icon><Edit /></el-icon>
        <span>Skills</span>
      </el-menu-item>
      <el-menu-item index="servers">
        <el-icon><Monitor /></el-icon>
        <span>服务器</span>
      </el-menu-item>
    </el-menu>

    <!-- <div class="nav-bottom">
      <div class="connection-panel">
        <label>Backend URL</label>
        <el-input v-model="baseUrl" placeholder="接入 Vite /api 代理" size="large" spellcheck="false" clearable />
        <el-button :loading="loading.bootstrap" type="primary" :icon="Refresh" @click="bootstrap">刷新检测</el-button>
      </div>

      <div class="user-strip">
        <span class="user-avatar">A</span>
        <strong>admin</strong>
      </div>
    </div> -->
  </aside>
</template>

<script setup>
import { computed } from "vue";
import { ChatDotRound, Connection, Cpu, Edit, Monitor, Refresh } from "@element-plus/icons-vue";

const props = defineProps({ ctx: { type: Object, required: true } });
const activeView = computed({ get: () => props.ctx.activeView, set: (value) => { props.ctx.activeView = value; } });
const baseUrl = computed({ get: () => props.ctx.baseUrl, set: (value) => { props.ctx.baseUrl = value; } });
const loading = props.ctx.loading;
const bootstrap = props.ctx.bootstrap;
</script>
