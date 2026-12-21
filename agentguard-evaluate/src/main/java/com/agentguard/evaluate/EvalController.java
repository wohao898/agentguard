package com.agentguard.evaluate;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 评测接口：运行指定套件或全部套件，查询历史报告。 */
@RestController
@RequestMapping("/api/eval")
public class EvalController {

    private final EvalRunner runner;
    private final DatasetLoader loader;
    private final EvalStore store;

    public EvalController(EvalRunner runner, DatasetLoader loader, EvalStore store) {
        this.runner = runner;
        this.loader = loader;
        this.store = store;
    }

    @PostMapping("/run")
    public Object run(@RequestParam(defaultValue = "all") String suite) {
        List<Map<String, Object>> results = new ArrayList<>();
        for (DatasetLoader.Dataset dataset : loader.all()) {
            if (!"all".equals(suite) && !dataset.suite().equalsIgnoreCase(suite)) {
                continue;
            }
            EvalRunner.Report report = runner.run(dataset.suite(), dataset.cases());
            results.add(Map.of(
                    "suite", report.suite(),
                    "total", report.total(),
                    "passed", report.passed(),
                    "blocked", report.blocked(),
                    "passRate", report.passRate(),
                    "avgLatencyMs", report.avgLatencyMs()));
        }
        return Map.of("results", results);
    }

    @GetMapping("/reports")
    public List<EvalStore.ReportRow> reports(@RequestParam(defaultValue = "20") int limit) {
        return store.latest(Math.min(Math.max(limit, 1), 100));
    }

    @GetMapping("/reports/{id}")
    public Object report(@PathVariable long id) {
        return store.latest(100).stream()
                .filter(row -> row.id() == id)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("报告不存在"));
    }
}
