package com.homeagent.backend.repository;

import com.homeagent.backend.domain.ModelProviderType;
import com.homeagent.backend.model.AiModel;
import com.homeagent.backend.model.ModelProvider;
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
public class ModelProviderRepository {

    private final JdbcTemplate jdbcTemplate;

    public ModelProviderRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Long insert(String name, ModelProviderType type, String code, String baseUrl, String apiKey, String remark) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "insert into model_provider(name, type, code, base_url, api_key, remark) values (?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, name);
            ps.setString(2, type.name());
            ps.setString(3, code);
            ps.setString(4, baseUrl);
            ps.setString(5, apiKey);
            ps.setString(6, remark);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    public void update(Long id, String name, ModelProviderType type, String code, String baseUrl, String apiKey, String remark) {
        jdbcTemplate.update(
                "update model_provider set name = ?, type = ?, code = ?, base_url = ?, api_key = ?, remark = ? where id = ?",
                name, type.name(), code, baseUrl, apiKey, remark, id);
    }

    public void delete(Long id) {
        jdbcTemplate.update("delete from model_provider where id = ?", id);
    }

    public List<ModelProvider> findAll() {
        return jdbcTemplate.query(
                "select id, name, type, code, base_url, api_key, remark from model_provider order by id",
                new ModelProviderRowMapper());
    }

    public ModelProvider findById(Long id) {
        List<ModelProvider> providers = jdbcTemplate.query(
                "select id, name, type, code, base_url, api_key, remark from model_provider where id = ?",
                new ModelProviderRowMapper(),
                id);
        return providers.isEmpty() ? null : providers.get(0);
    }

    private static class ModelProviderRowMapper implements RowMapper<ModelProvider> {
        @Override
        public ModelProvider mapRow(ResultSet rs, int rowNum) throws SQLException {
            ModelProvider provider = new ModelProvider();
            provider.setId(rs.getLong("id"));
            provider.setName(rs.getString("name"));
            provider.setType(ModelProviderType.valueOf(rs.getString("type")));
            provider.setCode(rs.getString("code"));
            provider.setBaseUrl(rs.getString("base_url"));
            provider.setApiKey(rs.getString("api_key"));
            provider.setRemark(rs.getString("remark"));
            provider.setModels(new ArrayList<AiModel>());
            return provider;
        }
    }
}
