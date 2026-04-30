package com.homeagent.backend.service;

import com.homeagent.backend.domain.RiskLevel;
import org.springframework.stereotype.Service;

@Service
public class CommandRiskService {

    public RiskCheckResult check(String command) {
        String normalized = command == null ? "" : command.trim().toLowerCase();
        RiskCheckResult result = new RiskCheckResult();

        if (normalized.contains("rm -rf /") || normalized.contains("mkfs") || normalized.contains("shutdown now")) {
            result.setRiskLevel(RiskLevel.L4_BLOCKED);
            result.setRiskReason("命中高危禁止命令");
            result.setNeedConfirm(true);
            result.setBlocked(true);
            return result;
        }

        if (normalized.startsWith("rm ")
                || normalized.startsWith("mv ")
                || normalized.contains("sed -i")
                || normalized.contains("systemctl restart")
                || normalized.startsWith("kill ")) {
            result.setRiskLevel(RiskLevel.L3);
            result.setRiskReason("命令包含删除、移动、修改或服务重启行为");
            result.setNeedConfirm(true);
            result.setBlocked(false);
            return result;
        }

        if (normalized.startsWith("ss ")
                || normalized.startsWith("ps ")
                || normalized.startsWith("tail ")
                || normalized.startsWith("cat ")
                || normalized.startsWith("grep ")
                || normalized.startsWith("df ")
                || normalized.startsWith("free ")
                || normalized.startsWith("nvidia-smi")) {
            result.setRiskLevel(RiskLevel.L0);
            result.setRiskReason("");
            result.setNeedConfirm(true);
            result.setBlocked(false);
            return result;
        }

        result.setRiskLevel(RiskLevel.L1);
        result.setRiskReason("未命中高危规则，按低风险处理");
        result.setNeedConfirm(true);
        result.setBlocked(false);
        return result;
    }
}
