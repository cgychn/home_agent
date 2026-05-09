<template>
  <el-dialog v-model="providerDialog.visible" :title="providerDialog.editing ? '编辑提供商' : '新增提供商'" width="560px">
  <el-form :model="providerDialog.form" label-position="top">
    <el-form-item label="名称" required><el-input v-model="providerDialog.form.name" /></el-form-item>
    <div class="form-row">
      <el-form-item label="类型" required>
        <el-select v-model="providerDialog.form.type">
          <el-option label="Ollama" value="ollama" />
          <el-option label="OpenAI" value="openai" />
        </el-select>
      </el-form-item>
      <el-form-item label="编码"><el-input v-model="providerDialog.form.code" /></el-form-item>
    </div>
    <el-form-item label="Base URL"><el-input v-model="providerDialog.form.baseUrl" /></el-form-item>
    <el-form-item label="API Key"><el-input v-model="providerDialog.form.apiKey" type="password" show-password /></el-form-item>
    <el-form-item label="备注"><el-input v-model="providerDialog.form.remark" type="textarea" /></el-form-item>
  </el-form>
  <template #footer>
    <el-button @click="providerDialog.visible = false">取消</el-button>
    <el-button type="primary" :loading="loading.providerSave" @click="saveProvider">保存</el-button>
  </template>
</el-dialog>

<el-dialog v-model="modelDialog.visible" :title="modelDialog.editing ? '编辑模型' : '新增模型'" width="560px">
  <el-form :model="modelDialog.form" label-position="top">
    <el-form-item label="提供商">
      <el-input :model-value="modelDialog.provider?.name || ''" disabled />
    </el-form-item>
    <el-form-item label="名称" required><el-input v-model="modelDialog.form.name" /></el-form-item>
    <el-form-item label="模型标识" required><el-input v-model="modelDialog.form.modelKey" placeholder="gpt-4o-mini / llama3.1" /></el-form-item>
    <div class="form-row">
      <el-form-item label="类型" required>
        <el-select v-model="modelDialog.form.type">
          <el-option v-for="type in modelTypes" :key="type" :label="type" :value="type" />
        </el-select>
      </el-form-item>
      <el-form-item label="启用">
        <el-switch v-model="modelDialog.form.enabled" />
      </el-form-item>
    </div>
    <el-form-item label="额外参数 JSON">
      <el-input
        v-model="modelDialog.form.extraParamsText"
        class="json-input"
        type="textarea"
        :autosize="{ minRows: 5, maxRows: 10 }"
        placeholder='例如：{"temperature":0.2,"max_tokens":1024}'
        spellcheck="false"
      />
    </el-form-item>
    <el-form-item label="备注"><el-input v-model="modelDialog.form.remark" type="textarea" /></el-form-item>
  </el-form>
  <template #footer>
    <el-button @click="modelDialog.visible = false">取消</el-button>
    <el-button type="primary" :loading="loading.modelSave" @click="saveModel">保存</el-button>
  </template>
</el-dialog>

<el-dialog v-model="mcpDialog.visible" :title="mcpDialog.editing ? '编辑 MCP 服务' : '新增 MCP 服务'" width="720px">
  <el-form :model="mcpDialog.form" label-position="top">
    <el-form-item label="名称" required><el-input v-model="mcpDialog.form.name" /></el-form-item>
    <div class="form-row">
      <el-form-item label="编码" required><el-input v-model="mcpDialog.form.code" placeholder="home_agent_tools" /></el-form-item>
      <el-form-item label="传输类型" required>
        <el-select v-model="mcpDialog.form.transportType">
          <el-option label="Streamable HTTP" value="streamable_http" />
          <el-option label="HTTP" value="http" />
          <el-option label="SSE" value="sse" />
          <el-option label="STDIO" value="stdio" />
        </el-select>
      </el-form-item>
    </div>
    <el-form-item label="Endpoint URL">
      <el-input v-model="mcpDialog.form.endpointUrl" placeholder="http://localhost:8000/mcp" />
    </el-form-item>
    <el-form-item label="Bearer Token（可选）">
      <el-input v-model="mcpDialog.form.authToken" type="password" show-password placeholder="用于 SSE / HTTP Authorization: Bearer ..." />
    </el-form-item>
    <el-form-item label="STDIO Command">
      <el-input v-model="mcpDialog.form.command" placeholder="D:\\anaconda_env\\python3.10\\python.exe" />
    </el-form-item>
    <el-form-item label="STDIO Args JSON">
      <el-input v-model="mcpDialog.form.argsText" class="json-input" type="textarea" :autosize="{ minRows: 2, maxRows: 6 }" placeholder='["-m","app.mcp_server"]' spellcheck="false" />
    </el-form-item>
    <div class="form-row">
      <el-form-item label="Headers JSON">
        <el-input v-model="mcpDialog.form.headersText" class="json-input" type="textarea" :autosize="{ minRows: 4, maxRows: 8 }" placeholder='{"X-Custom-Header":"value"}' spellcheck="false" />
      </el-form-item>
      <el-form-item label="Env JSON">
        <el-input v-model="mcpDialog.form.envText" class="json-input" type="textarea" :autosize="{ minRows: 4, maxRows: 8 }" placeholder='{"PYTHONPATH":"D:\\projects\\home_agent\\agent-service"}' spellcheck="false" />
      </el-form-item>
    </div>
    <el-form-item label="Tools JSON">
      <el-input v-model="mcpDialog.form.toolsText" class="json-input" type="textarea" :autosize="{ minRows: 5, maxRows: 12 }" placeholder='[{"name":"shell_tool","description":"执行一条 shell 命令"}]' spellcheck="false" />
    </el-form-item>
    <div class="form-row">
      <el-form-item label="启用">
        <el-switch v-model="mcpDialog.form.enabled" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="mcpDialog.form.remark" />
      </el-form-item>
    </div>
  </el-form>
  <template #footer>
    <el-button @click="mcpDialog.visible = false">取消</el-button>
    <el-button type="primary" :loading="loading.mcpSave" @click="saveMcp">保存</el-button>
  </template>
</el-dialog>

<el-dialog v-model="skillDialog.visible" :title="skillDialog.title" width="920px" class="skill-dialog">
  <el-form :model="skillDialog.form" label-position="top">
    <div class="form-row">
      <el-form-item label="Key">
        <el-input v-model="skillDialog.form.key" disabled />
      </el-form-item>
      <el-form-item label="目录">
        <el-input v-model="skillDialog.form.directoryName" disabled />
      </el-form-item>
    </div>
    <el-form-item label="SKILL.md" required>
      <el-input
        v-model="skillDialog.form.skillMarkdown"
        class="code-input"
        type="textarea"
        :autosize="{ minRows: 16, maxRows: 24 }"
        spellcheck="false"
      />
    </el-form-item>
    <el-form-item label="agents/openai.yaml">
      <el-input
        v-model="skillDialog.form.openAiYaml"
        class="code-input"
        type="textarea"
        :autosize="{ minRows: 8, maxRows: 16 }"
        placeholder="可选，用于配置显示名称、短描述、图标和默认提示"
        spellcheck="false"
      />
    </el-form-item>
  </el-form>
  <template #footer>
    <el-button @click="skillDialog.visible = false">取消</el-button>
    <el-button type="primary" :loading="loading.skillSave" @click="saveSkill">保存</el-button>
  </template>
</el-dialog>
</template>

<script setup>
const props = defineProps({ ctx: { type: Object, required: true } });
const providerDialog = props.ctx.providerDialog;
const modelDialog = props.ctx.modelDialog;
const mcpDialog = props.ctx.mcpDialog;
const skillDialog = props.ctx.skillDialog;
const loading = props.ctx.loading;
const modelTypes = props.ctx.modelTypes;
const saveProvider = props.ctx.saveProvider;
const saveModel = props.ctx.saveModel;
const saveMcp = props.ctx.saveMcp;
const saveSkill = props.ctx.saveSkill;
</script>
