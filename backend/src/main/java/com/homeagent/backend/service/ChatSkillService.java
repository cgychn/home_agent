package com.homeagent.backend.service;

import com.homeagent.backend.dto.ChatRequest;
import com.homeagent.backend.dto.ChatSkillDetail;
import com.homeagent.backend.dto.ChatSkillInfo;
import com.homeagent.backend.dto.SaveChatSkillRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.yaml.snakeyaml.Yaml;

import javax.annotation.PostConstruct;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
public class ChatSkillService {

    private static final String SKILL_FILE_NAME = "SKILL.md";
    private static final String OPENAI_AGENT_FILE_PATH = "agents/openai.yaml";

    private final Logger logger = LoggerFactory.getLogger(ChatSkillService.class);

    private final String skillsDir;
    private final Map<String, ChatSkill> skills = new LinkedHashMap<String, ChatSkill>();
    private final Yaml yaml = new Yaml();

    public ChatSkillService(@Value("${home-agent.chat.skills-dir:skills}") String skillsDir) {
        this.skillsDir = skillsDir;
    }

    @PostConstruct
    public synchronized void loadSkills() {
        File dir = resolveSkillsDir();
        skills.clear();
        if (!dir.exists() || !dir.isDirectory()) {
            logger.warn("Chat skills directory does not exist: {}", dir.getAbsolutePath());
            return;
        }

        List<File> skillFiles = findSkillFiles(dir);
        if (skillFiles.isEmpty()) {
            logger.warn("No {} files found in {}", SKILL_FILE_NAME, dir.getAbsolutePath());
            return;
        }

        Collections.sort(skillFiles, (left, right) -> left.getAbsolutePath().compareToIgnoreCase(right.getAbsolutePath()));

        for (File file : skillFiles) {
            ChatSkill skill = readSkill(file);
            validateSkill(skill, file);
            register(skill);
        }
        logger.info("Loaded {} chat skills from {}", skills.size(), dir.getAbsolutePath());
    }

    public List<ChatSkill> resolveSkills(ChatRequest request) {
        List<String> requested = request.getSkills();
        if (requested != null && !requested.isEmpty()) {
            return resolveRequestedSkills(requested);
        }
        return inferSkills(request.getMessage());
    }

    public Collection<ChatSkill> listSkills() {
        return skills.values();
    }

    public List<ChatSkillInfo> listSkillInfos() {
        List<ChatSkillInfo> infos = new ArrayList<ChatSkillInfo>();
        for (ChatSkill skill : skills.values()) {
            infos.add(new ChatSkillInfo(
                    skill.getKey(),
                    skill.getName(),
                    skill.getDescription(),
                    defaultIfBlank(skill.getShortDescription(), skill.getDescription()),
                    skill.getIconSmall(),
                    skill.getIconLarge(),
                    skill.getDefaultPrompt()
            ));
        }
        return infos;
    }

    public ChatSkillDetail getSkillDetail(String key) {
        File skillFile = findSkillFileByKey(key);
        ChatSkill skill = readSkill(skillFile);
        String skillMarkdown = readUtf8(skillFile);
        File agentFile = new File(skillFile.getParentFile(), OPENAI_AGENT_FILE_PATH);
        String openAiYaml = agentFile.exists() && agentFile.isFile() ? readUtf8(agentFile) : "";
        return new ChatSkillDetail(
                skill.getKey(),
                skill.getName(),
                skill.getDescription(),
                skillFile.getParentFile().getName(),
                skillMarkdown,
                openAiYaml
        );
    }

    public synchronized ChatSkillDetail saveSkill(String key, SaveChatSkillRequest request) {
        File skillFile = findSkillFileByKey(key);
        ChatSkill parsed = readSkillContent(request.getSkillMarkdown(), skillFile);
        validateSkillShape(parsed, skillFile);
        if (!key.equals(parsed.getKey())) {
            throw new IllegalArgumentException("不支持在编辑时修改 skill key: " + key + " -> " + parsed.getKey());
        }

        writeUtf8(skillFile, request.getSkillMarkdown());
        File agentFile = new File(skillFile.getParentFile(), OPENAI_AGENT_FILE_PATH);
        if (isBlank(request.getOpenAiYaml())) {
            if (agentFile.exists() && !agentFile.delete()) {
                throw new IllegalStateException("删除 agents/openai.yaml 失败: " + agentFile.getAbsolutePath());
            }
        } else {
            validateOpenAiYaml(request.getOpenAiYaml(), agentFile);
            File parent = agentFile.getParentFile();
            if (!parent.exists() && !parent.mkdirs()) {
                throw new IllegalStateException("创建 agents 目录失败: " + parent.getAbsolutePath());
            }
            writeUtf8(agentFile, request.getOpenAiYaml());
        }
        loadSkills();
        return getSkillDetail(key);
    }

    public synchronized List<ChatSkillInfo> importSkillZip(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择要上传的 zip 文件");
        }
        String originalName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        if (!originalName.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            throw new IllegalArgumentException("仅支持上传 zip 格式的 skill 包");
        }

        File skillsRoot = resolveSkillsDir();
        if (!skillsRoot.exists() && !skillsRoot.mkdirs()) {
            throw new IllegalStateException("创建 skills 目录失败: " + skillsRoot.getAbsolutePath());
        }

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory(skillsRoot.toPath(), ".skill-upload-");
            unzip(file, tempDir);
            List<File> importedDirs = findImportedSkillDirs(tempDir.toFile());
            if (importedDirs.isEmpty()) {
                throw new IllegalArgumentException("zip 中未找到 SKILL.md，请确认结构与 backend/skills 下的 skill 目录一致");
            }

            for (File importedDir : importedDirs) {
                File sourceSkill = new File(importedDir, SKILL_FILE_NAME);
                ChatSkill parsed = readSkill(sourceSkill);
                validateSkillShape(parsed, sourceSkill);
                String targetName = importedDir.getParentFile().equals(tempDir.toFile()) ? importedDir.getName() : parsed.getKey();
                if (isBlank(targetName)) {
                    targetName = parsed.getKey();
                }
                File targetDir = new File(skillsRoot, safeDirectoryName(targetName));
                deleteDirectory(targetDir);
                copyDirectory(importedDir.toPath(), targetDir.toPath());
            }
            loadSkills();
            return listSkillInfos();
        } catch (IOException ex) {
            throw new IllegalStateException("导入 skill zip 失败", ex);
        } finally {
            if (tempDir != null) {
                deleteDirectory(tempDir.toFile());
            }
        }
    }

    private void register(ChatSkill skill) {
        skills.put(skill.getKey(), skill);
    }

    private File resolveSkillsDir() {
        File configured = new File(skillsDir);
        if (configured.isAbsolute()) {
            return configured;
        }

        File userDir = new File(System.getProperty("user.dir"));
        File direct = new File(userDir, skillsDir);
        if (direct.exists()) {
            return direct;
        }

        File backendDir = new File(new File(userDir, "backend"), skillsDir);
        if (backendDir.exists()) {
            return backendDir;
        }

        return direct;
    }

    private List<File> findSkillFiles(File dir) {
        List<File> files = new ArrayList<File>();
        File[] children = dir.listFiles();
        if (children == null) {
            return files;
        }
        for (File child : children) {
            if (!child.isDirectory()) {
                continue;
            }
            File skillFile = new File(child, SKILL_FILE_NAME);
            if (skillFile.exists() && skillFile.isFile()) {
                files.add(skillFile);
            }
        }
        return files;
    }

    private File findSkillFileByKey(String key) {
        if (isBlank(key)) {
            throw new IllegalArgumentException("skill key 不能为空");
        }
        File dir = resolveSkillsDir();
        List<File> skillFiles = findSkillFiles(dir);
        for (File file : skillFiles) {
            ChatSkill skill = readSkill(file);
            if (key.equals(skill.getKey())) {
                return file;
            }
        }
        throw new IllegalArgumentException("未知 skill: " + key);
    }

    private List<File> findImportedSkillDirs(File root) {
        List<File> dirs = new ArrayList<File>();
        File rootSkill = new File(root, SKILL_FILE_NAME);
        if (rootSkill.exists() && rootSkill.isFile()) {
            dirs.add(root);
            return dirs;
        }
        File[] children = root.listFiles();
        if (children == null) {
            return dirs;
        }
        for (File child : children) {
            if (child.isDirectory() && new File(child, SKILL_FILE_NAME).isFile()) {
                dirs.add(child);
            }
        }
        return dirs;
    }

    private void unzip(MultipartFile file, Path targetDir) throws IOException {
        String targetCanonical = targetDir.toFile().getCanonicalPath() + File.separator;
        try (ZipInputStream zip = new ZipInputStream(file.getInputStream())) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.getName() == null || entry.getName().trim().isEmpty()) {
                    continue;
                }
                File target = targetDir.resolve(entry.getName()).toFile();
                String targetPath = target.getCanonicalPath();
                if (!targetPath.startsWith(targetCanonical)) {
                    throw new IllegalArgumentException("zip 包包含非法路径: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    if (!target.exists() && !target.mkdirs()) {
                        throw new IOException("创建目录失败: " + target.getAbsolutePath());
                    }
                } else {
                    File parent = target.getParentFile();
                    if (!parent.exists() && !parent.mkdirs()) {
                        throw new IOException("创建目录失败: " + parent.getAbsolutePath());
                    }
                    Files.copy(zip, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                zip.closeEntry();
            }
        }
    }

    private void copyDirectory(Path source, Path target) throws IOException {
        Files.walk(source).forEach(path -> {
            try {
                Path relative = source.relativize(path);
                Path destination = target.resolve(relative);
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ex) {
                throw new IllegalStateException("复制 skill 目录失败: " + source, ex);
            }
        });
    }

    private void deleteDirectory(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteDirectory(child);
                }
            }
        }
        if (!file.delete()) {
            throw new IllegalStateException("删除文件失败: " + file.getAbsolutePath());
        }
    }

    private String safeDirectoryName(String value) {
        String name = value == null ? "" : value.trim();
        if (name.contains("/") || name.contains("\\") || name.contains("..")) {
            throw new IllegalArgumentException("非法 skill 目录名: " + value);
        }
        return name;
    }

    private String readUtf8(File file) {
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("读取文件失败: " + file.getAbsolutePath(), ex);
        }
    }

    private void writeUtf8(File file, String content) {
        try {
            Files.write(file.toPath(), String.valueOf(content).getBytes(StandardCharsets.UTF_8));
        } catch (IOException ex) {
            throw new IllegalStateException("写入文件失败: " + file.getAbsolutePath(), ex);
        }
    }

    private ChatSkill readSkill(File file) {
        try {
            String content = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            ChatSkill skill = readSkillContent(content, file);
            applyOpenAiAgentMetadata(skill, file);
            return skill;
        } catch (IOException ex) {
            throw new IllegalStateException("读取 skill 文件失败: " + file.getAbsolutePath(), ex);
        }
    }

    private ChatSkill readSkillContent(String content, File file) {
        SkillDocument document = parseSkillDocument(content, file);
        ChatSkill skill = new ChatSkill();
        skill.setKey(document.name);
        skill.setName(defaultIfBlank(document.displayName, document.name));
        skill.setDescription(document.description);
        skill.setKeywords(document.keywords);
        skill.setSystemPrompt(document.body);
        return skill;
    }

    private void applyOpenAiAgentMetadata(ChatSkill skill, File skillFile) throws IOException {
        File skillDir = skillFile.getParentFile();
        File agentFile = new File(skillDir, OPENAI_AGENT_FILE_PATH);
        if (!agentFile.exists() || !agentFile.isFile()) {
            return;
        }

        String content = new String(Files.readAllBytes(agentFile.toPath()), StandardCharsets.UTF_8);
        validateOpenAiYaml(content, agentFile);
        Object loaded = yaml.load(content);
        Object interfaceNode = ((Map<?, ?>) loaded).get("interface");
        if (!(interfaceNode instanceof Map)) {
            return;
        }

        Map<?, ?> interfaceValues = (Map<?, ?>) interfaceNode;
        String displayName = asString(interfaceValues.get("display_name"));
        String shortDescription = asString(interfaceValues.get("short_description"));
        skill.setName(defaultIfBlank(displayName, skill.getName()));
        skill.setShortDescription(shortDescription);
        skill.setIconSmall(asString(interfaceValues.get("icon_small")));
        skill.setIconLarge(asString(interfaceValues.get("icon_large")));
        skill.setDefaultPrompt(asString(interfaceValues.get("default_prompt")));
    }

    private void validateOpenAiYaml(String content, File agentFile) {
        Object loaded = yaml.load(content);
        if (!(loaded instanceof Map)) {
            throw new IllegalArgumentException("agents/openai.yaml 格式错误: " + agentFile.getAbsolutePath());
        }
    }

    private SkillDocument parseSkillDocument(String content, File file) {
        if (content == null || !content.startsWith("---")) {
            throw new IllegalArgumentException("skill 文件缺少 YAML frontmatter: " + file.getAbsolutePath());
        }

        int frontmatterEnd = content.indexOf("\n---", 3);
        if (frontmatterEnd < 0) {
            frontmatterEnd = content.indexOf("\r\n---", 3);
        }
        if (frontmatterEnd < 0) {
            throw new IllegalArgumentException("skill 文件 frontmatter 未闭合: " + file.getAbsolutePath());
        }

        String frontmatter = content.substring(3, frontmatterEnd).trim();
        String body = content.substring(content.indexOf("---", frontmatterEnd) + 3).trim();
        Object loaded = yaml.load(frontmatter);
        if (!(loaded instanceof Map)) {
            throw new IllegalArgumentException("skill frontmatter 格式错误: " + file.getAbsolutePath());
        }

        Map<?, ?> values = (Map<?, ?>) loaded;
        SkillDocument document = new SkillDocument();
        document.name = asString(values.get("name"));
        document.description = asString(values.get("description"));
        document.body = body;

        Object metadata = values.get("metadata");
        if (metadata instanceof Map) {
            Map<?, ?> metadataValues = (Map<?, ?>) metadata;
            document.displayName = asString(metadataValues.get("display-name"));
            document.keywords = asStringList(metadataValues.get("keywords"));
        }
        if (document.keywords.isEmpty()) {
            document.keywords = deriveKeywords(document.name, document.description);
        }
        return document;
    }

    private void validateSkill(ChatSkill skill, File file) {
        validateSkillShape(skill, file);
        if (skills.containsKey(skill.getKey())) {
            throw new IllegalArgumentException("重复的 skill key: " + skill.getKey());
        }
    }

    private void validateSkillShape(ChatSkill skill, File file) {
        if (skill == null) {
            throw new IllegalArgumentException("skill 文件为空: " + file.getAbsolutePath());
        }
        if (isBlank(skill.getKey())) {
            throw new IllegalArgumentException("skill 缺少 key: " + file.getAbsolutePath());
        }
        if (isBlank(skill.getName())) {
            throw new IllegalArgumentException("skill 缺少 name: " + file.getAbsolutePath());
        }
        if (isBlank(skill.getSystemPrompt())) {
            throw new IllegalArgumentException("skill 缺少正文说明: " + file.getAbsolutePath());
        }
    }

    private List<ChatSkill> resolveRequestedSkills(List<String> requested) {
        List<ChatSkill> resolved = new ArrayList<ChatSkill>();
        for (String key : requested) {
            if (isBlank(key)) {
                continue;
            }
            ChatSkill skill = skills.get(key.trim());
            if (skill == null) {
                throw new IllegalArgumentException("未知 skill: " + key);
            }
            if (!resolved.contains(skill)) {
                resolved.add(skill);
            }
        }
        return resolved;
    }

    private List<ChatSkill> inferSkills(String message) {
        String normalized = message == null ? "" : message.toLowerCase(Locale.ROOT);
        List<ChatSkill> resolved = new ArrayList<ChatSkill>();
        for (ChatSkill skill : skills.values()) {
            if (containsAny(normalized, skill.getKeywords())) {
                resolved.add(skill);
            }
        }
        if (resolved.isEmpty() && !skills.isEmpty()) {
            resolved.add(skills.values().iterator().next());
        }
        return resolved;
    }

    private boolean containsAny(String value, List<String> needles) {
        if (needles == null || needles.isEmpty()) {
            return false;
        }
        for (String needle : needles) {
            if (!isBlank(needle) && value.contains(needle.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String defaultIfBlank(String value, String defaultValue) {
        return isBlank(value) ? defaultValue : value;
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private List<String> asStringList(Object value) {
        List<String> result = new ArrayList<String>();
        if (value instanceof Collection) {
            for (Object item : (Collection<?>) value) {
                if (item != null && !isBlank(String.valueOf(item))) {
                    result.add(String.valueOf(item));
                }
            }
        } else if (value != null && !isBlank(String.valueOf(value))) {
            String[] parts = String.valueOf(value).split(",");
            for (String part : parts) {
                if (!isBlank(part)) {
                    result.add(part.trim());
                }
            }
        }
        return result;
    }

    private List<String> deriveKeywords(String name, String description) {
        Set<String> keywords = new LinkedHashSet<String>();
        if (!isBlank(name)) {
            keywords.add(name);
        }
        if (!isBlank(description)) {
            String[] parts = description.split("[,，。；;、\\s]+");
            for (String part : parts) {
                if (!isBlank(part) && part.trim().length() >= 2) {
                    keywords.add(part.trim());
                }
            }
        }
        return new ArrayList<String>(keywords);
    }

    private static class SkillDocument {
        private String name;
        private String displayName;
        private String description;
        private List<String> keywords = new ArrayList<String>();
        private String body;
    }
}
