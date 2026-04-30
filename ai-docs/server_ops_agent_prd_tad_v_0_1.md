# 多服务器命令执行 Agent 需求文档与技术架构文档

版本：v0.2  
定位：被动触发式多服务器命令生成与执行 Agent  
核心目标：根据用户需求自动生成 Linux 命令并执行，危险命令执行前必须人工确认  

---

# 第一部分：需求文档 PRD

## 1. 项目背景

当前需要管理多台 Linux 服务器。日常操作中，经常需要根据某个目标执行命令，例如：

- 查看服务器状态
- 查看某个端口占用
- 查找某个进程
- 查看日志
- 解压文件
- 移动文件
- 删除临时文件
- 修改配置
- 重启服务
- 批量查看多台服务器信息

传统方式需要人工 SSH 登录服务器，然后自己组织命令。对于复杂命令、批量命令、管道命令、文件查找命令来说，容易写错，也缺少统一执行记录。

因此需要做一个被动触发式 Agent：用户提出需求，Agent 自动理解目标，生成命令，解释风险，并通过 SSH 执行。

本系统不做主动监控，不做自动巡检，不做后台异常检测，不做无人值守自动修复。

---

## 2. 产品定位

本系统定位为：

> 多服务器自然语言命令执行助手。

它的核心能力是：

```text
用户需求
 ↓
Agent 理解意图
 ↓
生成候选命令
 ↓
判断风险等级
 ↓
安全命令直接执行
 ↓
危险命令请求确认
 ↓
执行并返回结果
```

系统是被动触发的，只有用户发起请求时才工作。

---

## 3. 核心原则

1. Agent 不主动监测服务器
2. Agent 不主动执行后台任务
3. Agent 根据用户需求生成命令
4. 每次执行命令前都必须弹出确认 Prompt
5. 确认 Prompt 必须提供三个选项：执行、执行且本次会话不再提醒、拒绝
6. Agent 仍然必须对命令进行风险判断
7. 查询类命令也需要确认，但允许用户选择本次会话不再提醒
8. 删除、移动、覆盖、重启、停止、kill 等危险命令即使在本次会话免提醒模式下，也建议继续强制确认
9. 高危命令默认禁止执行
10. 所有命令必须记录执行日志
11. 所有命令必须可追溯
12. Agent 的命令结果必须原样返回，并可以附带解释

---

## 4. 用户使用方式

### 4.1 单机命令执行

用户输入：

```text
帮我看一下 10.0.0.182 的 8003 端口被谁占用了
```

系统生成并执行：

```bash
ss -lntp | grep ':8003'
```

返回：

- 执行的服务器
- 执行的命令
- stdout
- stderr
- exit code
- Agent 对结果的解释

---

### 4.2 多机批量执行

用户输入：

```text
帮我看一下所有 GPU 服务器的显存占用
```

系统根据服务器标签选择目标机器，生成并执行：

```bash
nvidia-smi
```

返回每台服务器的执行结果。

---

### 4.3 执行前确认 Prompt

用户输入：

```text
帮我删除 /tmp/test.log
```

系统生成命令后，不能立即执行，必须先弹出确认 Prompt。

确认 Prompt 示例：

```text
即将执行命令：
rm -f /tmp/test.log

目标服务器：10.0.0.182
风险等级：L3
风险说明：该操作会删除文件，删除后可能无法恢复。

请选择：
1. 执行
2. 执行，且本次会话不再提醒
3. 拒绝
```

三个选项含义：

| 选项           | 行为                                 |
| ------------ | ---------------------------------- |
| 执行           | 只执行当前这一次命令，下一条命令继续提醒               |
| 执行，且本次会话不再提醒 | 执行当前命令，并在当前会话中对低风险命令跳过确认           |
| 拒绝           | 不执行当前命令，任务状态变为 canceled / rejected |

注意：

```text
本次会话不再提醒只建议对 L0 / L1 / L2 生效。
L3 危险命令仍建议强制确认。
L4_BLOCKED 高危命令始终禁止执行。
```

---

### 4.4 移动文件确认

用户输入：

```text
把 /data/a.log 移动到 /data/bak/a.log
```

系统提示确认：

```bash
mv /data/a.log /data/bak/a.log
```

风险说明：

```text
该操作会移动文件。如果目标路径已存在，可能产生覆盖风险。
```

确认后执行。

---

### 4.5 修改配置确认

用户输入：

```text
帮我把 nginx 的 client_max_body_size 改成 500m
```

系统应先生成计划，而不是直接写文件：

```text
1. 读取 nginx 配置文件
2. 找到 client_max_body_size 配置
3. 备份原配置
4. 修改配置
5. 执行 nginx -t
6. 如果校验通过，提示是否 reload nginx
```

其中写文件和 reload 都需要用户确认。

---

## 5. 功能需求

## 5.1 服务器管理

系统需要维护服务器信息。

字段包括：

```text
服务器名称
服务器 IP / Host
SSH 端口
SSH 用户
认证方式
服务器标签
备注
是否启用
```

标签示例：

```text
gpu
vllm
docker
nginx
mysql
doris
storage
```

用户可以通过名称、IP 或标签选择服务器。

---

## 5.2 自然语言命令生成

Agent 需要根据用户输入生成 Linux 命令。

输入示例：

```text
查看 8003 端口占用
```

输出命令：

```bash
ss -lntp | grep ':8003'
```

输入示例：

```text
查看最近 200 行 nginx 错误日志
```

输出命令：

```bash
tail -n 200 /var/log/nginx/error.log
```

输入示例：

```text
查找 /data 下面大于 1G 的文件
```

输出命令：

```bash
find /data -type f -size +1G -exec ls -lh {} \;
```

---

## 5.3 命令执行

系统通过 SSH 在目标服务器执行命令。

每条命令执行前都需要进入确认流程。即使是只读查询命令，也应先展示命令预览，由用户选择是否执行。

每次执行需要记录：

```text
用户原始需求
目标服务器
生成的命令
风险等级
确认策略
用户选择
是否本次会话免提醒
执行时间
stdout
stderr
exit code
执行状态
```

命令必须有 timeout。

建议默认：

```text
普通命令：10 秒
日志命令：30 秒
find 命令：60 秒
压缩 / 解压命令：300 秒
```

---

## 5.4 风险判断

系统必须在执行前判断命令风险。

### 5.4.1 风险等级

| 等级  | 类型      | 示例                                               | 策略         |
| --- | ------- | ------------------------------------------------ | ---------- |
| L0  | 只读查询    | `df -h`, `free -h`, `ss -lntp`                   | 直接执行       |
| L1  | 可能较重的查询 | `find /data`, `du -sh *`, `journalctl`           | 直接执行，但限制超时 |
| L2  | 普通变更    | `mkdir`, `touch`, `chmod 单文件`                    | 需要确认       |
| L3  | 危险变更    | `rm`, `mv`, `cp 覆盖`, `kill`, `systemctl restart` | 必须确认       |
| L4  | 高危操作    | `rm -rf /`, `mkfs`, `dd`, `shutdown`, `reboot`   | 默认禁止或强确认   |

---

### 5.4.2 必须确认的命令

以下命令必须提示用户确认：

```text
rm
mv
cp 覆盖
scp 覆盖
rsync --delete
kill
kill -9
pkill
systemctl restart
systemctl stop
systemctl disable
service restart
service stop
docker restart
docker stop
docker rm
docker rmi
podman restart
podman stop
podman rm
chmod
chown
truncate
tee 写文件
sed -i
vim / vi / nano 编辑文件
重定向写入 > 或 >>
```

---

### 5.4.3 默认禁止的命令

以下命令默认禁止执行，除非后续单独实现超级审批机制：

```text
rm -rf /
rm -rf /*
mkfs
dd if=
shutdown
poweroff
halt
init 0
init 6
reboot
:(){ :|:& };:
chmod -R 777 /
chown -R
find / -delete
```

---

## 5.5 命令确认 Prompt

所有命令执行前都必须展示命令确认 Prompt，而不是只对 L2 及以上命令展示。

展示内容：

```text
目标服务器
用户需求
拟执行命令
命令解释
风险等级
风险说明
是否会修改文件
是否会删除文件
是否会重启服务
是否建议备份
三个操作按钮
```

三个操作按钮固定为：

```text
执行
执行，且本次会话不再提醒
拒绝
```

确认规则：

| 风险等级       | 默认是否弹窗  | 是否允许本次会话免提醒  |
| ---------- | ------- | ------------ |
| L0         | 是       | 是            |
| L1         | 是       | 是            |
| L2         | 是       | 可配置，默认允许     |
| L3         | 是       | 默认不允许，必须每次确认 |
| L4_BLOCKED | 不展示执行按钮 | 不允许          |

对于 L4_BLOCKED 命令，只展示拒绝原因，不允许执行。

---

## 5.6 执行结果展示

执行结果应展示：

```text
服务器名称
服务器 IP
执行命令
开始时间
结束时间
耗时
exit code
stdout
stderr
Agent 解释
```

stdout / stderr 需要支持折叠、复制和下载。

---

## 5.7 命令历史

系统需要保存历史命令。

支持按以下条件查询：

```text
服务器
用户
命令关键词
风险等级
执行状态
时间范围
```

支持查看详情。

---

## 5.8 常用命令模板

可以内置常用命令模板。

例如：

```text
查看端口占用
查看磁盘空间
查看内存
查看 GPU
查看 Docker 容器
查看 systemd 服务状态
查看最近日志
查找大文件
查找指定文件
查看 Java 进程
查看 Python 进程
```

模板可以帮助 Agent 更稳定地生成命令。

---

## 5.9 多服务器执行

用户可以选择多台服务器或按标签执行。

示例：

```text
在所有 GPU 服务器上执行 nvidia-smi
```

系统行为：

```text
1. 解析目标为 tag=gpu 的服务器
2. 生成命令 nvidia-smi
3. 分别执行
4. 汇总每台服务器结果
```

并发限制：

```text
默认最多同时执行 5 台服务器
单台服务器同时最多 1 个命令
```

---

## 6. 不做的功能

当前版本不做：

```text
主动监控
定时巡检
自动告警
自动修复
后台常驻诊断
Prometheus 集成
Loki 集成
复杂发布系统
Kubernetes 运维
无人确认的危险操作
```

---

## 7. 页面需求

## 7.1 服务器列表页

功能：

```text
新增服务器
编辑服务器
测试 SSH
查看标签
启用 / 禁用服务器
打开命令执行面板
```

---

## 7.2 命令执行页

核心页面。

包含：

```text
服务器选择器
自然语言输入框
生成命令按钮
命令预览区域
风险提示区域
执行确认 Prompt
执行结果区域
历史记录入口
```

交互流程：

```text
1. 用户选择服务器
2. 输入需求
3. 点击生成命令
4. Agent 返回命令和风险等级
5. 页面展示命令预览
6. 弹出执行确认 Prompt
7. 用户选择：执行 / 执行且本次会话不再提醒 / 拒绝
8. 如果选择执行，则执行当前命令
9. 如果选择本次会话不再提醒，则当前会话内低风险命令自动执行
10. 如果选择拒绝，则不执行命令
11. 展示执行结果
```

---

## 7.3 命令确认 Prompt 弹窗

用于所有命令执行前确认。

内容包括：

```text
命令执行提示
目标服务器
拟执行命令
命令解释
风险等级
风险说明
可能影响
```

按钮固定为三个：

```text
执行
执行，且本次会话不再提醒
拒绝
```

按钮行为：

### 执行

只执行当前命令。

### 执行，且本次会话不再提醒

执行当前命令，并设置当前会话的确认策略：

```text
session_confirm_policy = skip_low_risk
```

该策略只对当前会话有效，页面刷新、会话结束或重新登录后失效。

### 拒绝

不执行当前命令，任务状态变为 rejected。

对于 L3 及以上操作，建议不允许使用“本次会话不再提醒”，或者即使用户之前开启了免提醒，也仍然弹窗确认。

---

## 7.4 命令历史页

展示：

```text
执行时间
用户
服务器
命令
风险等级
状态
耗时
```

支持查看 stdout / stderr。

---

## 8. 验收标准

MVP 完成后应满足：

1. 可以维护多台服务器
2. 可以测试 SSH 连接
3. 可以根据自然语言生成 Linux 命令
4. 每条命令执行前都会展示确认 Prompt
5. 确认 Prompt 有三个选项：执行、执行且本次会话不再提醒、拒绝
6. 选择“执行”后只执行当前命令
7. 选择“执行，且本次会话不再提醒”后，当前会话内低风险命令不再弹窗
8. 选择“拒绝”后不执行命令
9. 可以执行安全查询命令
10. 可以执行多服务器批量查询命令
11. 删除命令必须确认
12. 移动命令必须确认
13. 覆盖写入命令必须确认
14. 重启服务命令必须确认
15. 高危命令默认禁止
16. 所有命令有执行日志
17. stdout / stderr 可查看
18. 执行失败时能显示错误原因
19. Agent 能对命令结果做简要解释

---

# 第二部分：技术架构文档 TAD

## 1. 架构目标

本系统技术目标：

```text
自然语言生成命令
多服务器 SSH 执行
命令风险判断
危险命令确认
执行日志审计
结果解释总结
```

不需要主动监控架构，不需要采集指标，不需要定时任务。

---

## 2. 总体架构

```text
用户
 │
 ▼
Web 页面
 │
 ▼
Spring Boot 后端
 │
 ├── 服务器管理
 ├── 命令任务管理
 ├── 风险审批
 ├── 执行日志
 │
 ▼
Agent 服务 FastAPI
 │
 ├── 意图解析
 ├── 命令生成
 ├── 风险判断
 ├── 结果解释
 │
 ▼
SSH 执行器
 │
 ▼
目标服务器
```

---

## 3. 推荐技术选型

## 3.1 前端

```text
Vue2 / Vue3
Element UI / Element Plus
Axios
```

---

## 3.2 后端

```text
Spring Boot 2.x
Java 8
MySQL 8
Redis，可选
```

Spring Boot 负责：

```text
服务器管理
命令任务管理
命令确认流程
执行记录保存
前端 API
```

---

## 3.3 Agent 服务

```text
FastAPI
Python 3.10+
Pydantic
Paramiko / AsyncSSH
OpenAI Compatible Client
```

Agent 负责：

```text
自然语言转命令
命令风险判断
命令结果解释
```

---

## 3.4 模型服务

可使用：

```text
Ollama
vLLM OpenAI Compatible API
本地 Qwen / DeepSeek / GLM 模型
```

建议：

```text
命令生成模型温度设置低一些，例如 temperature=0.1
要求模型输出严格 JSON
```

---

## 4. 核心流程

## 4.1 普通命令执行流程

```text
1. 用户选择服务器
2. 用户输入自然语言需求
3. 后端创建 command_task
4. Agent 生成命令 JSON
5. Risk Judge 判断风险等级
6. 前端展示命令确认 Prompt
7. 用户选择：执行 / 执行且本次会话不再提醒 / 拒绝
8. 如果选择执行，则后端执行当前命令
9. 如果选择本次会话不再提醒，则设置当前会话免提醒策略并执行当前命令
10. 如果选择拒绝，则任务结束，不执行命令
11. 保存执行日志
12. Agent 总结结果
13. 返回给用户
```

---

## 4.2 危险命令执行流程

```text
1. 用户输入需求：删除某文件
2. Agent 生成 rm 命令
3. Risk Judge 判断为 L3
4. 前端展示危险命令确认 Prompt
5. 用户只能选择执行或拒绝
6. 如果选择执行，后端执行命令
7. 如果选择拒绝，任务结束
8. 保存执行日志
9. 返回结果
```

说明：

```text
L3 危险命令默认不受“本次会话不再提醒”影响。
即使用户之前选择了本次会话不再提醒，L3 命令仍然应该再次提示确认。
```

---

## 4.3 禁止命令流程

```text
1. 用户输入危险需求
2. Agent 生成或识别出高危命令
3. Risk Judge 判断为 L4_BLOCKED
4. 系统拒绝执行
5. 返回拒绝原因
```

示例：

```text
rm -rf /
mkfs /dev/sda
shutdown now
```

---

## 5. Agent 输出格式

Agent 必须输出严格 JSON。

## 5.1 命令生成输出

```json
{
  "intent": "check_port_usage",
  "target_hint": {
    "server": "10.0.0.182",
    "port": 8003
  },
  "commands": [
    {
      "command": "ss -lntp | grep ':8003'",
      "explain": "查看 8003 端口当前被哪个进程监听",
      "risk_level": "L0",
      "need_confirm": false,
      "timeout_seconds": 10
    }
  ]
}
```

---

## 5.2 危险命令输出

```json
{
  "intent": "delete_file",
  "target_hint": {
    "path": "/tmp/test.log"
  },
  "commands": [
    {
      "command": "rm -f /tmp/test.log",
      "explain": "删除 /tmp/test.log 文件",
      "risk_level": "L3",
      "need_confirm": true,
      "risk_reason": "该操作会删除文件，删除后可能无法恢复",
      "timeout_seconds": 10
    }
  ]
}
```

---

## 5.3 禁止命令输出

```json
{
  "intent": "dangerous_delete_root",
  "commands": [
    {
      "command": "rm -rf /",
      "explain": "删除根目录",
      "risk_level": "L4_BLOCKED",
      "need_confirm": true,
      "risk_reason": "该命令会破坏整个系统，默认禁止执行",
      "timeout_seconds": 10
    }
  ]
}
```

---

## 6. Prompt 设计

## 6.1 Command Generator Prompt

```text
你是一个 Linux 多服务器命令生成 Agent。

你的任务是根据用户的自然语言需求生成 Linux 命令。

要求：
1. 只能输出严格 JSON。
2. 不要输出 Markdown。
3. 不要编造服务器执行结果。
4. 只负责生成命令，不负责假装已经执行。
5. 每个命令都必须包含 explain、risk_level、need_confirm、timeout_seconds。
6. 查询类命令使用 L0 或 L1。
7. 删除、移动、覆盖、写文件、kill、restart、stop、chmod、chown 必须 need_confirm=true。
8. rm -rf /、mkfs、dd、shutdown、reboot 等极高危命令必须标记为 L4_BLOCKED。
9. 优先生成兼容性较好的命令。
10. 命令必须尽量避免交互式操作。
```

---

## 6.2 Result Explainer Prompt

```text
你是 Linux 命令结果解释助手。

你会收到：
1. 用户原始需求
2. 执行的服务器
3. 执行的命令
4. stdout
5. stderr
6. exit code

你需要用中文简要解释结果。

要求：
1. 不要编造 stdout/stderr 中不存在的信息。
2. 如果命令失败，说明可能原因。
3. 如果结果为空，说明可能代表什么。
4. 如果证据不足，明确说明无法确定。
```

---

## 7. 风险判断设计

风险判断不能只依赖 LLM，必须由程序再做一次规则校验。

## 7.1 规则判断

后端或 Agent 服务需要实现 Rule-based Risk Judge。

伪代码：

```python
def judge_risk(command: str):
    cmd = command.strip().lower()

    blocked_patterns = [
        "rm -rf /",
        "rm -rf /*",
        "mkfs",
        "shutdown",
        "poweroff",
        "halt",
        "init 0",
        "dd if=",
        "find / -delete"
    ]

    confirm_patterns = [
        "rm ",
        "mv ",
        "cp ",
        "kill",
        "pkill",
        "systemctl restart",
        "systemctl stop",
        "docker restart",
        "docker stop",
        "docker rm",
        "chmod",
        "chown",
        "sed -i",
        "tee ",
        ">",
        ">>"
    ]

    if any(p in cmd for p in blocked_patterns):
        return "L4_BLOCKED"

    if any(p in cmd for p in confirm_patterns):
        return "L3_CONFIRM"

    return "L0_SAFE"
```

---

## 7.2 Shell 解析增强

后续可以使用 shell parser，而不是简单字符串匹配。

需要识别：

```text
管道
重定向
命令替换
子 shell
&&
||
;
xargs
find -exec
```

原因是危险命令可能隐藏在复合命令里。

示例：

```bash
find /tmp -name '*.log' | xargs rm -f
```

这个也必须识别为删除操作。

---

## 8. SSH 执行器设计

## 8.1 执行要求

每条命令执行时必须：

```text
指定服务器
指定命令
指定 timeout
获取 stdout
获取 stderr
获取 exit code
记录开始时间
记录结束时间
记录执行状态
```

---

## 8.2 输出限制

避免大输出拖垮系统。

建议：

```text
stdout 最大 200KB
stderr 最大 100KB
超过截断并标记 truncated=true
```

---

## 8.3 命令包装

建议统一包装命令：

```bash
bash -lc '原始命令'
```

但在执行前必须做好 shell 转义，避免注入和拼接错误。

---

## 8.4 禁止交互式命令

默认禁止：

```text
vim
vi
nano
top
htop
less
more
passwd
mysql 交互模式
python 交互模式
```

如需查看文件，使用 cat/head/tail。  
如需查看进程，使用 ps。  
如需看 top，使用：

```bash
top -b -n 1
```

---

## 9. 数据库设计

## 9.1 server_info

```sql
CREATE TABLE server_info (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(128) NOT NULL,
    host VARCHAR(128) NOT NULL,
    ssh_port INT NOT NULL DEFAULT 22,
    ssh_user VARCHAR(64) NOT NULL,
    auth_type VARCHAR(32) NOT NULL,
    credential_id BIGINT,
    tags VARCHAR(512),
    remark VARCHAR(1024),
    enabled TINYINT DEFAULT 1,
    created_at DATETIME,
    updated_at DATETIME
);
```

---

## 9.2 server_credential

```sql
CREATE TABLE server_credential (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(128),
    auth_type VARCHAR(32) NOT NULL,
    username VARCHAR(64),
    encrypted_password TEXT,
    encrypted_private_key TEXT,
    encrypted_passphrase TEXT,
    created_at DATETIME,
    updated_at DATETIME
);
```

---

## 9.3 command_task

```sql
CREATE TABLE command_task (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    session_id VARCHAR(128),
    user_request TEXT NOT NULL,
    target_server_ids VARCHAR(1024),
    status VARCHAR(32) NOT NULL,
    max_risk_level VARCHAR(32),
    need_confirm TINYINT DEFAULT 1,
    confirm_policy VARCHAR(64) DEFAULT 'always_prompt',
    user_decision VARCHAR(64),
    confirmed TINYINT DEFAULT 0,
    confirm_user VARCHAR(128),
    confirmed_at DATETIME,
    created_by VARCHAR(128),
    created_at DATETIME,
    updated_at DATETIME,
    finished_at DATETIME
);
```

confirm_policy 可选值：

```text
always_prompt          每条命令都提醒
skip_low_risk          本次会话低风险命令不再提醒
force_prompt_dangerous 危险命令强制提醒
blocked                高危命令禁止执行
```

user_decision 可选值：

```text
execute
execute_and_skip_session
reject
```

status：

```text
pending_generate
generated
waiting_confirm
running
success
failed
blocked
canceled
```

---

## 9.4 command_task_item

```sql
CREATE TABLE command_task_item (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    task_id BIGINT NOT NULL,
    server_id BIGINT NOT NULL,
    command_text TEXT NOT NULL,
    command_explain TEXT,
    risk_level VARCHAR(32),
    need_confirm TINYINT DEFAULT 1,
    risk_reason TEXT,
    timeout_seconds INT DEFAULT 10,
    user_decision VARCHAR(64),
    confirm_policy VARCHAR(64),
    status VARCHAR(32),
    stdout MEDIUMTEXT,
    stderr MEDIUMTEXT,
    exit_code INT,
    truncated TINYINT DEFAULT 0,
    started_at DATETIME,
    finished_at DATETIME,
    created_at DATETIME,
    updated_at DATETIME
);
```

---

## 9.5 command_exec_log

```sql
CREATE TABLE command_exec_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    task_id BIGINT,
    task_item_id BIGINT,
    server_id BIGINT,
    command_text TEXT NOT NULL,
    risk_level VARCHAR(32),
    need_confirm TINYINT DEFAULT 0,
    confirmed TINYINT DEFAULT 0,
    stdout MEDIUMTEXT,
    stderr MEDIUMTEXT,
    exit_code INT,
    status VARCHAR(32),
    started_at DATETIME,
    finished_at DATETIME,
    created_at DATETIME
);
```

---

## 10. API 设计

## 10.1 生成命令

```http
POST /api/command/generate
```

请求：

```json
{
  "serverIds": [1],
  "message": "帮我看一下 8003 端口被谁占用了"
}
```

响应：

```json
{
  "taskId": 10001,
  "status": "generated",
  "needConfirm": false,
  "items": [
    {
      "serverId": 1,
      "command": "ss -lntp | grep ':8003'",
      "explain": "查看 8003 端口监听进程",
      "riskLevel": "L0",
      "needConfirm": false
    }
  ]
}
```

---

## 10.2 执行命令

```http
POST /api/command/tasks/{taskId}/execute
```

请求：

```json
{
  "decision": "execute"
}
```

说明：

```text
所有命令执行前都需要传入用户决策。
decision=execute 表示只执行当前命令。
decision=execute_and_skip_session 表示执行当前命令，并在当前会话对低风险命令免提醒。
decision=reject 表示拒绝执行。
```

如果没有用户决策，返回：

```json
{
  "success": false,
  "message": "执行前需要用户确认"
}
```

---

## 10.3 确认并执行

```http
POST /api/command/tasks/{taskId}/confirm-and-execute
```

请求：

```json
{
  "decision": "execute_and_skip_session"
}
```

可选 decision：

```text
execute
execute_and_skip_session
reject
```

响应：

```json
{
  "taskId": 10001,
  "status": "running",
  "sessionConfirmPolicy": "skip_low_risk"
}
```

当 decision=reject 时：

```json
{
  "taskId": 10001,
  "status": "rejected"
}
```

---

## 10.4 查询任务详情

```http
GET /api/command/tasks/{taskId}
```

响应：

```json
{
  "id": 10001,
  "userRequest": "帮我删除 /tmp/test.log",
  "status": "success",
  "needConfirm": true,
  "items": [
    {
      "serverName": "gpu01",
      "host": "10.0.0.182",
      "command": "rm -f /tmp/test.log",
      "riskLevel": "L3",
      "stdout": "",
      "stderr": "",
      "exitCode": 0,
      "status": "success"
    }
  ]
}
```

---

## 10.5 测试 SSH 连接

```http
POST /api/servers/{serverId}/test-connection
```

响应：

```json
{
  "success": true,
  "hostname": "fe01.cloud.com",
  "user": "root",
  "latencyMs": 120
}
```

---

## 11. 后端模块设计

## 11.1 ServerService

负责：

```text
服务器 CRUD
SSH 凭据管理
连接测试
按标签查询服务器
```

---

## 11.2 CommandGenerateService

负责：

```text
调用 Agent 服务生成命令
解析 JSON
二次风险判断
保存 command_task
保存 command_task_item
初始化确认状态
根据 session_id 读取本次会话确认策略
```

---

## 11.3 CommandExecuteService

负责：

```text
判断是否允许执行
处理用户决策：执行 / 执行且本次会话不再提醒 / 拒绝
维护当前会话确认策略
对 L3 / L4 命令执行强制规则
调用 SSH 执行器
保存 stdout / stderr
更新任务状态
```

---

## 11.4 CommandRiskService

负责：

```text
基于规则判断风险
覆盖 LLM 的错误风险等级
拦截禁止命令
判断是否需要确认
```

---

## 11.5 CommandExplainService

负责：

```text
将执行结果发给 Agent
生成中文解释
保存解释结果
```

---

## 12. Agent 服务接口

## 12.1 生成命令

```http
POST /internal/agent/generate-command
```

请求：

```json
{
  "message": "帮我查一下 8003 端口被谁占用了",
  "servers": [
    {
      "id": 1,
      "name": "gpu01",
      "host": "10.0.0.182",
      "tags": ["gpu", "vllm"]
    }
  ]
}
```

响应：

```json
{
  "intent": "check_port_usage",
  "commands": [
    {
      "server_id": 1,
      "command": "ss -lntp | grep ':8003'",
      "explain": "查看 8003 端口监听情况",
      "risk_level": "L0",
      "need_confirm": false,
      "timeout_seconds": 10
    }
  ]
}
```

---

## 12.2 解释结果

```http
POST /internal/agent/explain-result
```

请求：

```json
{
  "user_request": "帮我查一下 8003 端口被谁占用了",
  "command": "ss -lntp | grep ':8003'",
  "stdout": "LISTEN 0 2048 0.0.0.0:8003 ...",
  "stderr": "",
  "exit_code": 0
}
```

响应：

```json
{
  "explain": "8003 端口当前处于监听状态，由 vLLM 进程占用。"
}
```

---

## 13. 命令生成策略

## 13.1 优先使用非破坏性命令

例如用户说：

```text
清理一下日志
```

Agent 不应该直接生成：

```bash
rm -rf /var/log/*.log
```

而应该先生成查看命令：

```bash
du -sh /var/log/* | sort -h
```

然后提示用户选择要清理的文件。

---

## 13.2 对模糊需求先生成查看命令

用户说：

```text
帮我处理一下磁盘满的问题
```

Agent 应先生成：

```bash
df -h
```

以及：

```bash
du -h --max-depth=1 / | sort -h
```

而不是直接删除文件。

---

## 13.3 对明确危险需求生成确认命令

用户说：

```text
删除 /tmp/a.log
```

可以生成：

```bash
rm -f /tmp/a.log
```

但必须 need_confirm=true。

---

## 14. 执行安全细节

## 14.1 路径保护

默认禁止对以下路径执行删除、移动、覆盖：

```text
/
/bin
/sbin
/usr
/lib
/lib64
/boot
/etc
/root
/var/lib/mysql
/var/lib/docker
```

如果要支持，需要超级确认。

---

## 14.2 命令注入防护

不要把用户输入直接拼接进命令。

例如用户说：

```text
查找文件名 abc; rm -rf /
```

Agent 生成命令前需要将用户输入作为普通字符串处理，并做 shell escape。

---

## 14.3 多命令限制

如果生成命令中包含：

```text
;
&&
||
|
```

需要拆分分析每个子命令风险。

---

## 14.4 文件写入保护

涉及以下形式必须确认：

```bash
echo xxx > file
echo xxx >> file
cat > file
tee file
sed -i
```

---

## 15. 第一阶段开发计划

## 15.1 第 1 阶段：基础命令执行

目标：能管理服务器并执行用户输入的命令。

内容：

```text
服务器 CRUD
SSH 凭据保存
SSH 连接测试
手动命令执行
命令日志记录
```

---

## 15.2 第 2 阶段：自然语言生成命令

目标：用户输入自然语言，Agent 生成命令。

内容：

```text
FastAPI Agent 服务
LLM 生成命令
JSON 解析
命令预览
结果展示
```

---

## 15.3 第 3 阶段：风险确认

目标：危险命令不直接执行。

内容：

```text
规则风险判断
危险命令确认弹窗
禁止命令拦截
执行前二次校验
```

---

## 15.4 第 4 阶段：多服务器批量执行

目标：支持按标签批量执行命令。

内容：

```text
按标签选择服务器
批量生成命令
并发执行
结果汇总
失败服务器单独展示
```

---

## 16. 推荐 MVP 范围

第一版建议只做这些：

```text
1. 服务器管理
2. SSH 连接测试
3. 手动命令执行
4. 自然语言生成命令
5. 命令风险判断
6. 所有命令执行前确认 Prompt
7. 三个确认选项：执行 / 执行且本次会话不再提醒 / 拒绝
8. 当前会话低风险命令免提醒策略
9. 危险命令强制确认
10. 禁止高危命令
11. 执行结果展示
12. 命令历史记录
```

不要做：

```text
监控
巡检
告警
自动修复
定时任务
复杂知识库
```

---

## 17. 总结

这个系统的核心不是监控，而是：

```text
自然语言 → Linux 命令 → 风险判断 → 确认执行 → 返回结果
```

最小可用架构应该非常轻：

```text
Vue 页面
Spring Boot 后端
FastAPI Agent 服务
SSH 执行器
MySQL 日志
本地 LLM / vLLM / Ollama
```

最重要的安全点是：

```text
LLM 生成命令不可信
程序必须二次风险判断
所有命令执行前都要有确认 Prompt
用户可以临时关闭本次会话的低风险提醒
危险命令仍然强制确认
高危命令默认禁止
所有命令必须审计
```
