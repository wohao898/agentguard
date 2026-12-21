-- 媒体工具服务业务表（MySQL 8）
CREATE TABLE IF NOT EXISTS video (
    id       BIGINT PRIMARY KEY,
    title    VARCHAR(128) NOT NULL,
    url      VARCHAR(512) NOT NULL,
    duration_seconds INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS play_progress (
    user_id          BIGINT  NOT NULL,
    video_id         BIGINT  NOT NULL,
    position_seconds INT     NOT NULL DEFAULT 0,
    duration_seconds INT     NOT NULL DEFAULT 0,
    updated_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, video_id)
);

INSERT INTO video (id, title, url, duration_seconds) VALUES
    (1, '第 1 课：环境搭建与项目骨架', 'https://media.agentguard.demo/lesson-1.mp4', 1860),
    (2, '第 2 课：注册中心与配置中心', 'https://media.agentguard.demo/lesson-2.mp4', 2400),
    (3, '第 3 课：Agent 编排与工具调用', 'https://media.agentguard.demo/lesson-3.mp4', 3120)
ON DUPLICATE KEY UPDATE title = VALUES(title);
