package com.agentguard.tool.media;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 媒体域 MCP 工具：播放地址（只读）与播放进度。
 * userId 由治理拦截器注入可信身份。
 */
@Component
public class MediaTools {

    private final JdbcClient jdbc;

    public MediaTools(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Tool(name = "get_play_url", description = "获取课程视频的播放地址（有效期 2 小时的签名地址）")
    public String getPlayUrl(@ToolParam(description = "用户 ID（由平台注入，不要修改）") Long userId,
                             @ToolParam(description = "视频 ID") Long videoId) {
        try {
            return jdbc.sql("SELECT id, title, url FROM video WHERE id = :vid")
                    .param("vid", videoId)
                    .query((rs, n) -> "{\"videoId\":" + rs.getLong("id")
                            + ",\"title\":\"" + rs.getString("title")
                            + "\",\"playUrl\":\"" + rs.getString("url")
                            + "?sign=demo&expires=7200\"}")
                    .optional()
                    .orElse("{\"error\":true,\"message\":\"视频不存在 videoId=" + videoId + "\"}");
        } catch (Exception e) {
            return "{\"error\":true,\"message\":\"服务暂时不可用，请告知用户稍后重试\"}";
        }
    }

    @Tool(name = "get_play_progress", description = "查询当前用户对某视频的播放进度（秒）")
    public String getPlayProgress(@ToolParam(description = "用户 ID（由平台注入，不要修改）") Long userId,
                                  @ToolParam(description = "视频 ID") Long videoId) {
        try {
            return jdbc.sql("""
                            SELECT position_seconds, duration_seconds
                            FROM play_progress WHERE user_id = :uid AND video_id = :vid
                            """)
                    .param("uid", userId).param("vid", videoId)
                    .query((rs, n) -> "{\"userId\":" + userId + ",\"videoId\":" + videoId
                            + ",\"positionSeconds\":" + rs.getInt("position_seconds")
                            + ",\"durationSeconds\":" + rs.getInt("duration_seconds") + "}")
                    .optional()
                    .orElse("{\"userId\":" + userId + ",\"videoId\":" + videoId
                            + ",\"positionSeconds\":0,\"message\":\"尚未开始学习\"}");
        } catch (Exception e) {
            return "{\"error\":true,\"message\":\"服务暂时不可用，请告知用户稍后重试\"}";
        }
    }

    @Tool(name = "list_videos", description = "列出平台全部课程视频（id 与标题）")
    public String listVideos() {
        try {
            var titles = jdbc.sql("SELECT id, title FROM video ORDER BY id")
                    .query((rs, n) -> "{\"id\":" + rs.getLong("id") + ",\"title\":\"" + rs.getString("title") + "\"}")
                    .list();
            return "{\"videos\":[" + String.join(",", titles) + "]}";
        } catch (Exception e) {
            return "{\"error\":true,\"message\":\"服务暂时不可用，请告知用户稍后重试\"}";
        }
    }
}
