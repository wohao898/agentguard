package com.agentguard.runtime.api;

import com.agentguard.runtime.mcp.NacosMcpToolCatalog;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** MCP 工具目录：展示当前挂载的工具（含来源服务与实例），支持手动触发刷新。 */
@RestController
@RequestMapping("/api/tools")
public class CatalogController {

    private final NacosMcpToolCatalog catalog;

    public CatalogController(NacosMcpToolCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public NacosMcpToolCatalog.Snapshot tools() {
        return catalog.snapshot();
    }

    @PostMapping("/refresh")
    public NacosMcpToolCatalog.Snapshot refresh() {
        return catalog.refresh();
    }
}
