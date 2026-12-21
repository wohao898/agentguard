package com.agentguard.tool.order;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 订单域 MCP 工具。所有工具以 JSON 字符串返回结果（错误也作为数据返回，
 * 由上层 Agent 如实转述）；userId 由治理拦截器注入可信身份，服务端不再信任模型。
 */
@Component
public class OrderTools {

    private final JdbcClient jdbc;

    public OrderTools(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Tool(name = "get_stock", description = "查询指定商品的当前库存数量")
    public String getStock(@ToolParam(description = "商品 ID") Long productId) {
        try {
            Integer quantity = jdbc.sql("SELECT quantity FROM stock WHERE product_id = :pid")
                    .param("pid", productId)
                    .query(Integer.class)
                    .optional().orElse(null);
            if (quantity == null) {
                return "{\"error\":true,\"message\":\"商品不存在 productId=" + productId + "\"}";
            }
            return "{\"productId\":" + productId + ",\"quantity\":" + quantity + "}";
        } catch (Exception e) {
            return error(e);
        }
    }

    @Tool(name = "get_product", description = "查询商品详情（名称、价格、简介）")
    public String getProduct(@ToolParam(description = "商品 ID") Long productId) {
        try {
            return jdbc.sql("SELECT id, name, price, description FROM product WHERE id = :pid")
                    .param("pid", productId)
                    .query((rs, n) -> "{\"id\":" + rs.getLong("id")
                            + ",\"name\":\"" + rs.getString("name")
                            + "\",\"price\":" + rs.getBigDecimal("price")
                            + ",\"description\":\"" + rs.getString("description") + "\"}")
                    .optional()
                    .orElse("{\"error\":true,\"message\":\"商品不存在 productId=" + productId + "\"}");
        } catch (Exception e) {
            return error(e);
        }
    }

    @Tool(name = "create_order", description = "为用户创建订单（写操作，平台会先请用户确认）。quantity 为购买数量")
    public String createOrder(@ToolParam(description = "用户 ID（由平台注入，不要修改）") Long userId,
                              @ToolParam(description = "商品 ID") Long productId,
                              @ToolParam(description = "购买数量，正整数") Integer quantity) {
        if (userId == null) {
            return "{\"error\":true,\"message\":\"缺少可信用户身份，拒绝下单\"}";
        }
        if (quantity == null || quantity <= 0) {
            return "{\"error\":true,\"message\":\"quantity 必须为正整数\"}";
        }
        try {
            // 条件更新扣减库存，防止超卖
            int updated = jdbc.sql("UPDATE stock SET quantity = quantity - :qty WHERE product_id = :pid AND quantity >= :qty")
                    .param("qty", quantity).param("pid", productId)
                    .update();
            if (updated == 0) {
                return "{\"error\":true,\"message\":\"库存不足，下单未成功\"}";
            }
            var product = jdbc.sql("SELECT name, price FROM product WHERE id = :pid")
                    .param("pid", productId)
                    .query((rs, n) -> Map.of("name", rs.getString("name"), "price", rs.getBigDecimal("price")))
                    .optional();
            if (product.isEmpty()) {
                jdbc.sql("UPDATE stock SET quantity = quantity + :qty WHERE product_id = :pid")
                        .param("qty", quantity).param("pid", productId).update();
                return "{\"error\":true,\"message\":\"商品不存在，已回补库存\"}";
            }
            String orderNo = "AG" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
            var amount = new java.math.BigDecimal(String.valueOf(product.get().get("price")))
                    .multiply(java.math.BigDecimal.valueOf(quantity));
            jdbc.sql("INSERT INTO orders (order_no, user_id, product_id, quantity, amount, status, created_at) " +
                            "VALUES (:no, :uid, :pid, :qty, :amount, 'PAID', now())")
                    .param("no", orderNo).param("uid", userId).param("pid", productId)
                    .param("qty", quantity).param("amount", amount)
                    .update();
            return "{\"success\":true,\"orderNo\":\"" + orderNo + "\",\"product\":\"" + product.get().get("name")
                    + "\",\"quantity\":" + quantity + ",\"amount\":" + amount + "}";
        } catch (Exception e) {
            return error(e);
        }
    }

    @Tool(name = "my_orders", description = "查询当前用户自己的订单列表")
    public String myOrders(@ToolParam(description = "用户 ID（由平台注入，不要修改）") Long userId) {
        if (userId == null) {
            return "{\"error\":true,\"message\":\"缺少可信用户身份，拒绝查询\"}";
        }
        try {
            List<String> orders = jdbc.sql("""
                            SELECT order_no, product_id, quantity, amount, status, created_at
                            FROM orders WHERE user_id = :uid ORDER BY created_at DESC LIMIT 20
                            """)
                    .param("uid", userId)
                    .query((rs, n) -> "{\"orderNo\":\"" + rs.getString("order_no")
                            + "\",\"productId\":" + rs.getLong("product_id")
                            + ",\"quantity\":" + rs.getInt("quantity")
                            + ",\"amount\":" + rs.getBigDecimal("amount")
                            + ",\"status\":\"" + rs.getString("status") + "\"}")
                    .list();
            return "{\"userId\":" + userId + ",\"orders\":[" + String.join(",", orders) + "]}";
        } catch (Exception e) {
            return error(e);
        }
    }

    private static String error(Exception e) {
        return "{\"error\":true,\"message\":\"服务暂时不可用，请告知用户稍后重试，不要声称操作成功\"}";
    }
}
