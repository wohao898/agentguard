package com.agentguard.runtime.api;

import com.agentguard.runtime.audit.AuditRepository;
import com.agentguard.runtime.security.JwtVerifyInterceptor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 审计查询：工具调用全量留痕（含身份篡改告警与策略拒绝）。 */
@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditRepository auditRepository;

    public AuditController(AuditRepository auditRepository) {
        this.auditRepository = auditRepository;
    }

    @GetMapping
    public Object audit(@RequestAttribute(JwtVerifyInterceptor.ATTR_USER_ID) long userId,
                        @RequestParam(defaultValue = "50") int limit,
                        @RequestParam(defaultValue = "false") boolean allUsers) {
        // 普通用户只看自己的审计；allUsers 留给管理员场景
        return auditRepository.find(allUsers ? null : userId, Math.min(Math.max(limit, 1), 200));
    }
}
