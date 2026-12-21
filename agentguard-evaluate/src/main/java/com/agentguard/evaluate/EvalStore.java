package com.agentguard.evaluate;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.List;

/** 评测报告落库与查询（eval_report 表与运行时共用 PG）。 */
@Component
public class EvalStore {

    private final JdbcClient jdbc;

    public EvalStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void save(EvalRunner.Report report) {
        jdbc.sql("""
                        INSERT INTO eval_report (suite, total, passed, blocked, pass_rate, details, created_at)
                        VALUES (:suite, :total, :passed, :blocked, :passRate, CAST(:details AS jsonb), now())
                        """)
                .param("suite", report.suite())
                .param("total", report.total())
                .param("passed", report.passed())
                .param("blocked", report.blocked())
                .param("passRate", report.passRate())
                .param("details", Json.write(report))
                .update();
    }

    public record ReportRow(long id, String suite, int total, int passed, int blocked,
                            double passRate, String details, String createdAt) {
    }

    @SuppressWarnings("unchecked")
    public List<ReportRow> latest(int limit) {
        return jdbc.sql("""
                        SELECT id, suite, total, passed, blocked, pass_rate, details::text AS details,
                               to_char(created_at, 'YYYY-MM-DD HH24:MI:SS') AS created_at
                        FROM eval_report ORDER BY id DESC LIMIT :k
                        """)
                .param("k", limit)
                .query((rs, n) -> new ReportRow(rs.getLong("id"), rs.getString("suite"),
                        rs.getInt("total"), rs.getInt("passed"), rs.getInt("blocked"),
                        rs.getDouble("pass_rate"), rs.getString("details"), rs.getString("created_at")))
                .list();
    }
}
