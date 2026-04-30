package com.homeagent.backend.service;

import com.alibaba.fastjson.JSONObject;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class McpServiceResponseParsingTest {

    @Test
    void parsesPlainJsonRpcResponse() throws Exception {
        JSONObject response = McpService.parseJsonRpcResponseBody(
                "{\"jsonrpc\":\"2.0\",\"id\":\"req-1\",\"result\":{\"ok\":true}}",
                "req-1");

        assertThat(response.getString("id")).isEqualTo("req-1");
        assertThat(response.getJSONObject("result").getBoolean("ok")).isTrue();
    }

    @Test
    void parsesStreamableHttpSseResponseData() throws Exception {
        String body = "event: message\n"
                + "id: c6f43dea-1ec6-42c8-a5bc-36086aac9481_1777542315657_0000_8h7\n"
                + "data: {\"jsonrpc\":\"2.0\",\"id\":\"req-1\",\"result\":{\"tools\":[{\"name\":\"firecrawl_scrape\"}]}}\n"
                + "\n";

        JSONObject response = McpService.parseJsonRpcResponseBody(body, "req-1");

        assertThat(response.getString("id")).isEqualTo("req-1");
        assertThat(response.getJSONObject("result").getJSONArray("tools").getJSONObject(0).getString("name"))
                .isEqualTo("firecrawl_scrape");
    }

    @Test
    void skipsUnrelatedSseMessagesUntilRequestIdMatches() throws Exception {
        String body = "event: message\n"
                + "data: {\"jsonrpc\":\"2.0\",\"method\":\"notifications/progress\",\"params\":{}}\n"
                + "\n"
                + "event: message\n"
                + "data: {\"jsonrpc\":\"2.0\",\"id\":\"req-2\",\"result\":{\"value\":2}}\n"
                + "\n";

        JSONObject response = McpService.parseJsonRpcResponseBody(body, "req-2");

        assertThat(response.getString("id")).isEqualTo("req-2");
        assertThat(response.getJSONObject("result").getInteger("value")).isEqualTo(2);
    }
}
