package com.homeagent.backend.repository;

import com.alibaba.fastjson.JSON;
import com.homeagent.backend.domain.ModelType;
import com.homeagent.backend.model.AiModel;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class AiModelRepository {

    private final JdbcTemplate jdbcTemplate;

    public AiModelRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Long insert(Long providerId, String name, String modelKey, ModelType type, boolean enabled,
                       Map<String, Object> extraParams, String remark) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "insert into ai_model(provider_id, name, model_key, type, enabled, extra_params, remark) values (?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, providerId);
            ps.setString(2, name);
            ps.setString(3, modelKey);
            ps.setString(4, type.name());
            ps.setBoolean(5, enabled);
            ps.setString(6, writeExtraParams(extraParams));
            ps.setString(7, remark);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    public void update(Long id, String name, String modelKey, ModelType type, boolean enabled,
                       Map<String, Object> extraParams, String remark) {
        jdbcTemplate.update(
                "update ai_model set name = ?, model_key = ?, type = ?, enabled = ?, extra_params = ?, remark = ? where id = ?",
                name, modelKey, type.name(), enabled, writeExtraParams(extraParams), remark, id);
    }

    public void delete(Long id) {
        jdbcTemplate.update("delete from ai_model where id = ?", id);
    }

    public void enable(Long id) {
        jdbcTemplate.update("update ai_model set enabled = 1 where id = ?", id);
    }

    public void disable(Long id) {
        jdbcTemplate.update("update ai_model set enabled = 0 where id = ?", id);
    }

    public void disableByType(ModelType type) {
        jdbcTemplate.update("update ai_model set enabled = 0 where type = ?", type.name());
    }

    public List<AiModel> findAll() {
        return jdbcTemplate.query(baseSelect() + " order by m.id", new AiModelRowMapper());
    }

    public AiModel findById(Long id) {
        List<AiModel> models = jdbcTemplate.query(
                baseSelect() + " where m.id = ?",
                new AiModelRowMapper(),
                id);
        return models.isEmpty() ? null : models.get(0);
    }

    public AiModel findEnabledByType(ModelType type) {
        List<AiModel> models = jdbcTemplate.query(
                baseSelect() + " where m.type = ? and m.enabled = 1",
                new AiModelRowMapper(),
                type.name());
        return models.isEmpty() ? null : models.get(0);
    }

    private String baseSelect() {
        return "select m.id, m.provider_id, p.name as provider_name, m.name, m.model_key, m.type, m.enabled, m.extra_params, m.remark " +
                "from ai_model m join model_provider p on p.id = m.provider_id";
    }

    private static String writeExtraParams(Map<String, Object> extraParams) {
        return JSON.toJSONString(extraParams == null ? new LinkedHashMap<String, Object>() : extraParams);
    }

    private static Map<String, Object> readExtraParams(String extraParamsJson) {
        if (extraParamsJson == null || extraParamsJson.trim().isEmpty()) {
            return new LinkedHashMap<String, Object>();
        }
        Map<String, Object> extraParams = JSON.parseObject(extraParamsJson, Map.class);
        return extraParams == null ? new LinkedHashMap<String, Object>() : extraParams;
    }

    private static class AiModelRowMapper implements RowMapper<AiModel> {
        @Override
        public AiModel mapRow(ResultSet rs, int rowNum) throws SQLException {
            AiModel model = new AiModel();
            model.setId(rs.getLong("id"));
            model.setProviderId(rs.getLong("provider_id"));
            model.setProviderName(rs.getString("provider_name"));
            model.setName(rs.getString("name"));
            model.setModelKey(rs.getString("model_key"));
            model.setType(ModelType.valueOf(rs.getString("type")));
            model.setEnabled(rs.getBoolean("enabled"));
            model.setExtraParams(readExtraParams(rs.getString("extra_params")));
            model.setRemark(rs.getString("remark"));
            return model;
        }
    }
}
