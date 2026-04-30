# Frontend

Vue 3 + Vite + Element Plus 前端控制台。

## 开发

```bash
npm install
npm run dev
```

默认访问地址：

```text
http://localhost:5173
```

## 构建

```bash
npm run build
```

## 说明

- 开发模式默认通过 Vite proxy 将 `/api` 转发到 `http://localhost:8080`，避免浏览器跨域
- 页面里的 Backend URL 默认留空；只有部署到非同源后端且后端已开启 CORS 时，才需要填写完整地址
- Backend URL 会写入 `localStorage`，遇到跨域时请清空输入框并刷新数据
- 模型管理对接 `/api/admin/models`、`/providers`、`/items` 等接口
- 服务器管理保留 `/api/servers` 接口能力
- 聊天式运维 Agent 使用 `fetch` POST `/api/command/chat`，并读取 `text/event-stream` 流式返回
