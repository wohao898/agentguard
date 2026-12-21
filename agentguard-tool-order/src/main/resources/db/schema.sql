-- 订单工具服务业务表（MySQL 8）
CREATE TABLE IF NOT EXISTS product (
    id          BIGINT PRIMARY KEY,
    name        VARCHAR(128) NOT NULL,
    price       DECIMAL(10, 2) NOT NULL,
    description VARCHAR(512) NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS stock (
    product_id BIGINT PRIMARY KEY,
    quantity   INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS orders (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_no   VARCHAR(32) NOT NULL UNIQUE,
    user_id    BIGINT      NOT NULL,
    product_id BIGINT      NOT NULL,
    quantity   INT         NOT NULL,
    amount     DECIMAL(12, 2) NOT NULL,
    status     VARCHAR(16) NOT NULL DEFAULT 'CREATED',
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_orders_user (user_id, created_at DESC)
);

-- 演示数据（幂等）
INSERT IGNORE INTO product (id, name, price, description) VALUES
    (1, 'Python 数据分析实战课', 299.00, '零基础入门数据分析，含 20 个实战案例'),
    (2, 'Spring Cloud 微服务进阶课', 499.00, '从注册中心到链路追踪的完整微服务课程'),
    (3, 'AI 大模型应用开发课', 699.00, 'RAG、Agent 与工具调用的工程化实战');

INSERT INTO stock (product_id, quantity) VALUES (1, 50), (2, 30), (3, 20)
    ON DUPLICATE KEY UPDATE quantity = quantity;
