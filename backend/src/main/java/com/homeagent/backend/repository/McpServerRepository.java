package com.homeagent.backend.repository;

import com.alibaba.fastjson.JSON;
import com.homeagent.backend.domain.McpTransportType;
import com.homeagent.backend.model.McpServerConfig;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class McpServerRepository {

    private final JdbcTemplate jdbcTemplate;

    public McpServerRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Long insert(McpServerConfig config) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "insert into mcp_server_config(name, code, transport_type, endpoint_url, auth_token, command, args, env, headers, tools, enabled, visible, source_type, source_server_id, last_sync_status, last_sync_error, remark) " +
                            "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            bindSaveParams(ps, config);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    public void update(Long id, McpServerConfig config) {
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "update mcp_server_config set name = ?, code = ?, transport_type = ?, endpoint_url = ?, auth_token = ?, command = ?, " +
                            "args = ?, env = ?, headers = ?, tools = ?, enabled = ?, visible = ?, source_type = ?, source_server_id = ?, " +
                            "last_sync_status = ?, last_sync_error = ?, remark = ? where id = ?");
            bindSaveParams(ps, config);
            ps.setLong(18, id);
            return ps;
        });
    }

    public void delete(Long id) {
        jdbcTemplate.update("delete from mcp_server_config where id = ?", id);
    }

    public void setEnabled(Long id, boolean enabled) {
        jdbcTemplate.update("update mcp_server_config set enabled = ? where id = ?", enabled, id);
    }

    public List<McpServerConfig> findAll() {
        return jdbcTemplate.query(baseSelect() + " order by id", new McpServerRowMapper());
    }

    public List<McpServerConfig> findVisible() {
        return jdbcTemplate.query(baseSelect() + " where visible = 1 order by id", new McpServerRowMapper());
    }

    public List<McpServerConfig> findEnabled() {
        return jdbcTemplate.query(baseSelect() + " where enabled = 1 order by id", new McpServerRowMapper());
    }

    public McpServerConfig findById(Long id) {
        List<McpServerConfig> configs = jdbcTemplate.query(
                baseSelect() + " where id = ?",
                new McpServerRowMapper(),
                id);
        return configs.isEmpty() ? null : configs.get(0);
    }

    public McpServerConfig findByCode(String code) {
        List<McpServerConfig> configs = jdbcTemplate.query(
                baseSelect() + " where code = ?",
                new McpServerRowMapper(),
                code);
        return configs.isEmpty() ? null : configs.get(0);
    }

    public McpServerConfig findBySource(String sourceType, Long sourceServerId) {
        List<McpServerConfig> configs = jdbcTemplate.query(
                baseSelect() + " where source_type = ? and source_server_id = ? order by id limit 1",
                new McpServerRowMapper(),
                sourceType,
                sourceServerId);
        return configs.isEmpty() ? null : configs.get(0);
    }

    private void bindSaveParams(PreparedStatement ps, McpServerConfig config) throws SQLException {
        ps.setString(1, config.getName());
        ps.setString(2, config.getCode());
        ps.setString(3, config.getTransportType().name());
        ps.setString(4, config.getEndpointUrl());
        ps.setString(5, config.getAuthToken());
        ps.setString(6, config.getCommand());
        ps.setString(7, JSON.toJSONString(config.getArgs() == null ? new ArrayList<String>() : config.getArgs()));
        ps.setString(8, JSON.toJSONString(config.getEnv() == null ? new LinkedHashMap<String, String>() : config.getEnv()));
        ps.setString(9, JSON.toJSONString(config.getHeaders() == null ? new LinkedHashMap<String, String>() : config.getHeaders()));
        ps.setString(10, JSON.toJSONString(config.getTools() == null ? new ArrayList<Map<String, Object>>() : config.getTools()));
        ps.setBoolean(11, config.isEnabled());
        ps.setBoolean(12, config.isVisible());
        ps.setString(13, config.getSourceType());
        if (config.getSourceServerId() == null) {
            ps.setNull(14, Types.BIGINT);
        } else {
            ps.setLong(14, config.getSourceServerId());
        }
        ps.setString(15, config.getLastSyncStatus());
        ps.setString(16, config.getLastSyncError());
        ps.setString(17, config.getRemark());
    }

    private String baseSelect() {
        return "select id, name, code, transport_type, endpoint_url, auth_token, command, args, env, headers, tools, enabled, visible, source_type, source_server_id, last_sync_status, last_sync_error, remark from mcp_server_config";
    }

    private static List<String> readStringList(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new ArrayList<String>();
        }
        List<String> value = JSON.parseArray(json, String.class);
        return value == null ? new ArrayList<String>() : value;
    }

    private static Map<String, String> readStringMap(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new LinkedHashMap<String, String>();
        }
        Map<String, String> value = JSON.parseObject(json, Map.class);
        return value == null ? new LinkedHashMap<String, String>() : value;
    }

    private static List<Map<String, Object>> readTools(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new ArrayList<Map<String, Object>>();
        }
        List<Map<String, Object>> value = JSON.parseObject(json, List.class);
        return value == null ? new ArrayList<Map<String, Object>>() : value;
    }

    private static class McpServerRowMapper implements RowMapper<McpServerConfig> {
        @Override
        public McpServerConfig mapRow(ResultSet rs, int rowNum) throws SQLException {
            McpServerConfig config = new McpServerConfig();
            config.setId(rs.getLong("id"));
            config.setName(rs.getString("name"));
            config.setCode(rs.getString("code"));
            config.setTransportType(McpTransportType.valueOf(rs.getString("transport_type")));
            config.setEndpointUrl(rs.getString("endpoint_url"));
            config.setAuthToken(rs.getString("auth_token"));
            config.setCommand(rs.getString("command"));
            config.setArgs(readStringList(rs.getString("args")));
            config.setEnv(readStringMap(rs.getString("env")));
            config.setHeaders(readStringMap(rs.getString("headers")));
            config.setTools(readTools(rs.getString("tools")));
            config.setEnabled(rs.getBoolean("enabled"));
            config.setVisible(rs.getBoolean("visible"));
            config.setSourceType(rs.getString("source_type"));
            long sourceServerId = rs.getLong("source_server_id");
            config.setSourceServerId(rs.wasNull() ? null : sourceServerId);
            config.setLastSyncStatus(rs.getString("last_sync_status"));
            config.setLastSyncError(rs.getString("last_sync_error"));
            config.setRemark(rs.getString("remark"));
            return config;
        }
    }
}
