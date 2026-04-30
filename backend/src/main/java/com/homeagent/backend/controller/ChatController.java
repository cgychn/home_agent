package com.homeagent.backend.controller;

import com.homeagent.backend.api.ApiResponse;
import com.homeagent.backend.dto.CreateChatConversationRequest;
import com.homeagent.backend.dto.ChatRequest;
import com.homeagent.backend.dto.ChatSkillDetail;
import com.homeagent.backend.dto.ChatSkillInfo;
import com.homeagent.backend.dto.McpConfirmRequest;
import com.homeagent.backend.dto.SaveChatSkillRequest;
import com.homeagent.backend.model.ChatConversation;
import com.homeagent.backend.model.ChatMessage;
import com.homeagent.backend.service.ChatConversationService;
import com.homeagent.backend.service.ChatSkillService;
import com.homeagent.backend.service.ChatService;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import javax.validation.Valid;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/command")
public class ChatController {

    private final ChatService chatService;
    private final ChatSkillService chatSkillService;
    private final ChatConversationService chatConversationService;

    public ChatController(ChatService chatService, ChatSkillService chatSkillService, ChatConversationService chatConversationService) {
        this.chatService = chatService;
        this.chatSkillService = chatSkillService;
        this.chatConversationService = chatConversationService;
    }

    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chat(@Valid @RequestBody ChatRequest request) {
        return chatService.chat(request);
    }

    @PostMapping(value = "/chat/conversations/{conversationId}/regenerate", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter regenerateLastAnswer(@PathVariable String conversationId) {
        return chatService.regenerateLastAnswer(conversationId);
    }

    @PostMapping("/chat/mcp-confirm")
    public ApiResponse<Void> confirmMcpCall(@Valid @RequestBody McpConfirmRequest request) {
        chatService.confirmMcpCall(request);
        return ApiResponse.ok(null);
    }

    @GetMapping(value = "/chat/debug-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter debugStream() {
        return chatService.debugStream();
    }

    @GetMapping("/chat/skills")
    public ApiResponse<List<ChatSkillInfo>> skills() {
        return ApiResponse.ok(chatSkillService.listSkillInfos());
    }

    @GetMapping("/chat/skills/{key}")
    public ApiResponse<ChatSkillDetail> skillDetail(@PathVariable String key) {
        return ApiResponse.ok(chatSkillService.getSkillDetail(key));
    }

    @PutMapping("/chat/skills/{key}")
    public ApiResponse<ChatSkillDetail> saveSkill(@PathVariable String key, @Valid @RequestBody SaveChatSkillRequest request) {
        return ApiResponse.ok(chatSkillService.saveSkill(key, request));
    }

    @PostMapping(value = "/chat/skills/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<List<ChatSkillInfo>> uploadSkill(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(chatSkillService.importSkillZip(file));
    }

    @PostMapping("/chat/conversations")
    public ApiResponse<ChatConversation> createConversation(@RequestBody(required = false) CreateChatConversationRequest request) {
        return ApiResponse.ok(chatConversationService.create(request));
    }

    @GetMapping("/chat/conversations")
    public ApiResponse<List<ChatConversation>> conversations(@RequestParam(defaultValue = "0") int offset,
                                                             @RequestParam(defaultValue = "15") int limit) {
        return ApiResponse.ok(chatConversationService.listPage(offset, limit));
    }

    @GetMapping("/chat/conversations/{conversationId}/messages")
    public ApiResponse<List<ChatMessage>> messages(@PathVariable String conversationId) {
        return ApiResponse.ok(chatConversationService.listMessages(conversationId));
    }

    @DeleteMapping("/chat/conversations/{conversationId}")
    public ApiResponse<Void> deleteConversation(@PathVariable String conversationId) {
        chatConversationService.delete(conversationId);
        return ApiResponse.ok(null);
    }
}
