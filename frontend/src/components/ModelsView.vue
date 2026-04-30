<template>
  <section class="view">
    <header class="view-header">
      <div>
        <p class="eyebrow">Model Catalog</p>
        <h2>模型管理</h2>
      </div>
      <div class="header-actions">
        <el-button :icon="Refresh" @click="loadCatalog">刷新</el-button>
        <el-button type="primary" :icon="Plus" @click="openProviderDialog()">新增提供商</el-button>
      </div>
    </header>

    <section class="active-models">
      <div v-for="type in modelTypes" :key="type" class="active-model">
        <span>{{ type }}</span>
        <strong>{{ activeModelName(type) }}</strong>
        <small>{{ activeModelMeta(type) }}</small>
      </div>
    </section>

    <section class="table-surface">
      <el-table v-loading="loading.catalog" :data="providers" row-key="id" empty-text="暂无模型提供商">
        <el-table-column type="expand">
          <template #default="{ row }">
            <div class="model-list">
              <div class="model-list-head">
                <span>提供商模型</span>
                <el-button size="small" type="primary" :icon="Plus" @click="openModelDialog(row)">新增模型</el-button>
              </div>
              <el-table :data="row.models || []" size="small" empty-text="该提供商下暂无模型">
                <el-table-column prop="name" label="名称" min-width="140" />
                <el-table-column prop="modelKey" label="模型标识" min-width="180" />
                <el-table-column prop="type" label="类型" width="120">
                  <template #default="{ row: model }">
                    <el-tag effect="plain">{{ model.type }}</el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="额外参数" width="110">
                  <template #default="{ row: model }">
                    <el-tag :type="hasExtraParams(model) ? 'success' : 'info'" effect="plain">
                      {{ hasExtraParams(model) ? '已配置' : '未配置' }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="状态" width="110">
                  <template #default="{ row: model }">
                    <el-tag :type="model.enabled ? 'success' : 'info'">{{ model.enabled ? '已启用' : '未启用' }}</el-tag>
                  </template>
                </el-table-column>
                <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
                <el-table-column label="操作" width="260" fixed="right">
                  <template #default="{ row: model }">
                    <el-button size="small" :type="model.enabled ? 'warning' : 'success'" @click="toggleModel(model)">
                      {{ model.enabled ? '停用' : '启用' }}
                    </el-button>
                    <el-button size="small" @click="openModelDialog(row, model)">编辑</el-button>
                    <el-button size="small" type="danger" plain @click="deleteModel(model)">删除</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="提供商" min-width="150" />
        <el-table-column prop="type" label="类型" width="120">
          <template #default="{ row }">
            <el-tag>{{ row.type }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="code" label="编码" min-width="120" show-overflow-tooltip />
        <el-table-column prop="baseUrl" label="Base URL" min-width="220" show-overflow-tooltip />
        <el-table-column label="API Key" width="120">
          <template #default="{ row }">{{ row.apiKey ? '已配置' : '未配置' }}</template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openProviderDialog(row)">编辑</el-button>
            <el-button size="small" type="danger" plain @click="deleteProvider(row)">删除</el-button>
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
const { loading, modelTypes, providers } = toRefs(props.ctx);
const activeModelName = props.ctx.activeModelName;
const activeModelMeta = props.ctx.activeModelMeta;
const hasExtraParams = props.ctx.hasExtraParams;
const loadCatalog = props.ctx.loadCatalog;
const openProviderDialog = props.ctx.openProviderDialog;
const openModelDialog = props.ctx.openModelDialog;
const toggleModel = props.ctx.toggleModel;
const deleteModel = props.ctx.deleteModel;
const deleteProvider = props.ctx.deleteProvider;
</script>
