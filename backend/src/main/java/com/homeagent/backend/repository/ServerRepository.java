package com.homeagent.backend.repository;

import com.alibaba.fastjson.JSON;
import com.homeagent.backend.model.ServerInfo;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

@Repository
public class ServerRepository {

    private final JdbcTemplate jdbcTemplate;

    public ServerRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Long insert(ServerInfo serverInfo) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "insert into server_info(name, host, ssh_port, ssh_user, auth_type, agent_service_auth_token, tags, remark) values (?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, serverInfo.getName());
            ps.setString(2, serverInfo.getHost());
            ps.setInt(3, serverInfo.getSshPort());
            ps.setString(4, serverInfo.getSshUser());
            ps.setString(5, serverInfo.getAuthType());
            ps.setString(6, serverInfo.getAgentServiceAuthToken());
            ps.setString(7, writeTags(serverInfo.getTags()));
            ps.setString(8, serverInfo.getRemark());
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    public List<ServerInfo> findAll() {
        return jdbcTemplate.query(
                "select id, name, host, ssh_port, ssh_user, auth_type, agent_service_auth_token, tags, remark from server_info order by id",
                new ServerInfoRowMapper());
    }

    public ServerInfo findById(Long id) {
        List<ServerInfo> servers = jdbcTemplate.query(
                "select id, name, host, ssh_port, ssh_user, auth_type, agent_service_auth_token, tags, remark from server_info where id = ?",
                new ServerInfoRowMapper(),
                id);
        return servers.isEmpty() ? null : servers.get(0);
    }

    private String writeTags(List<String> tags) {
        return JSON.toJSONString(tags == null ? new ArrayList<String>() : tags);
    }

    private List<String> readTags(String tagsJson) {
        if (tagsJson == null || tagsJson.trim().isEmpty()) {
            return new ArrayList<String>();
        }
        return JSON.parseArray(tagsJson, String.class);
    }

    private class ServerInfoRowMapper implements RowMapper<ServerInfo> {
        @Override
        public ServerInfo mapRow(ResultSet rs, int rowNum) throws SQLException {
            ServerInfo serverInfo = new ServerInfo();
            serverInfo.setId(rs.getLong("id"));
            serverInfo.setName(rs.getString("name"));
            serverInfo.setHost(rs.getString("host"));
            serverInfo.setSshPort(rs.getInt("ssh_port"));
            serverInfo.setSshUser(rs.getString("ssh_user"));
            serverInfo.setAuthType(rs.getString("auth_type"));
            serverInfo.setAgentServiceAuthToken(rs.getString("agent_service_auth_token"));
            serverInfo.setTags(readTags(rs.getString("tags")));
            serverInfo.setRemark(rs.getString("remark"));
            return serverInfo;
        }
    }
}
