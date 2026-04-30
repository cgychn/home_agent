<template>
  <section class="view">
  <header class="view-header">
    <div>
      <p class="eyebrow">Agent Skills</p>
      <h2>Skills 自定义</h2>
    </div>
    <div class="header-actions">
      <el-button :icon="Refresh" @click="loadSkills">刷新</el-button>
      <el-upload accept=".zip" :auto-upload="false" :show-file-list="false" :on-change="uploadSkillPackage">
        <el-button type="primary" :loading="loading.skillUpload" :icon="Upload">上传 ZIP</el-button>
      </el-upload>
    </div>
  </header>

  <section class="table-surface">
    <el-table v-loading="loading.skills" :data="skills" row-key="key" empty-text="暂无 Skills">
      <el-table-column label="图标" width="80">
        <template #default="{ row }">
          <span class="skill-icon">{{ row.iconSmall || row.iconLarge || row.name?.slice(0, 1) || 'S' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="name" label="名称" min-width="140" />
      <el-table-column prop="key" label="Key" min-width="160" show-overflow-tooltip />
      <el-table-column prop="shortDescription" label="短描述" min-width="220" show-overflow-tooltip />
      <el-table-column prop="description" label="触发说明" min-width="280" show-overflow-tooltip />
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button size="small" @click="openSkillDialog(row)">编辑</el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</section>

</template>

<script setup>
import { toRefs } from "vue";
import { Refresh, Upload } from "@element-plus/icons-vue";

const props = defineProps({ ctx: { type: Object, required: true } });
const { loading, skills } = toRefs(props.ctx);
const loadSkills = props.ctx.loadSkills;
const uploadSkillPackage = props.ctx.uploadSkillPackage;
const openSkillDialog = props.ctx.openSkillDialog;
</script>
