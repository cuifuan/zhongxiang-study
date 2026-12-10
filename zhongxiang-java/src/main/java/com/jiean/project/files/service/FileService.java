package com.jiean.project.files.service;

import com.jiean.project.common.util.IsoTime;
import com.jiean.project.files.config.StorageProperties;
import com.jiean.project.files.entity.FileRecord;
import com.jiean.project.files.mapper.FileMapper;
import com.jiean.project.files.storage.ObjectStorage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * 处理文件上传、所有权校验和存储补偿。
 *
 * @author ekko
 */
@Slf4j
@Service
public class FileService {
    public static final int MAX_BYTES = 20 * 1024 * 1024;
    private static final Set<String> REFERENCABLE_IMAGE_TYPES =
            Set.of(
                    MediaType.IMAGE_PNG_VALUE,
                    MediaType.IMAGE_JPEG_VALUE,
                    MediaType.IMAGE_GIF_VALUE,
                    "image/webp");
    private final FileMapper mapper;
    private final ObjectStorage storage;
    private final StorageProperties properties;
    private final TransactionTemplate transactions;

    public FileService(
            FileMapper mapper,
            ObjectStorage storage,
            StorageProperties properties,
            PlatformTransactionManager manager) {
        this.mapper = mapper;
        this.storage = storage;
        this.properties = properties;
        this.transactions = new TransactionTemplate(manager);
    }

    /**
     * 文件资源的对外响应信息。
     *
     * @author ekko
     */
    public record FileInfo(
            Long id,
            String originalName,
            String contentType,
            Long sizeBytes,
            String sha256,
            String createdAt,
            String contentPath) {}

    public FileInfo info(FileRecord f) {
        return new FileInfo(
                f.getId(),
                f.getOriginalName(),
                f.getContentType(),
                f.getSizeBytes(),
                f.getSha256(),
                f.getCreatedAt(),
                "/api/files/" + f.getId() + "/content");
    }

    public List<FileInfo> recent(String user) {
        return mapper.recent(user).stream().map(this::info).toList();
    }

    /** 旧调用保留 admin 参数，但个人文件读取始终校验本人归属。 */
    public FileRecord requireFile(String user, long id, boolean admin) {
        FileRecord file = mapper.selectById(id);
        // 对其他账号统一返回不存在，不泄露文件是否存在。
        if (file == null || !java.util.Objects.equals(file.getCreatedBy(), user)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文件不存在");
        }
        return file;
    }

    public ObjectStorage.StoredObject open(FileRecord file) {
        return storage.open(file.getBucket(), file.getObjectKey());
    }

    /** 调用方必须先验证业务关联及业务读取权限；个人文件接口仍使用 requireFile 校验所有权。 */
    public FileRecord requireReferencedImage(long id) {
        FileRecord file = mapper.selectById(id);
        if (file == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "图片资源不存在");
        }
        if (!REFERENCABLE_IMAGE_TYPES.contains(file.getContentType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "题图必须是可预览的图片类型");
        }
        return file;
    }

    public FileInfo upload(String user, MultipartFile upload, String purpose) {
        String prefix =
                Map.of("quiz", "quiz/zhongxiang", "documents", "documents", "uploads", "uploads")
                        .get(purpose == null ? "uploads" : purpose);
        if (prefix == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "文件用途不正确");
        }
        if (upload == null || upload.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择非空文件");
        }
        if (upload.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "文件不能超过20MB");
        }
        byte[] content;
        try (var input = upload.getInputStream()) {
            content = input.readNBytes(MAX_BYTES + 1);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "文件读取失败");
        }
        if (content.length == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择非空文件");
        }
        if (content.length > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "文件不能超过20MB");
        }
        String type = detectType(content);
        String extension =
                Map.of(
                                "image/png",
                                "png",
                                "image/jpeg",
                                "jpg",
                                "image/gif",
                                "gif",
                                "image/webp",
                                "webp",
                                "application/pdf",
                                "pdf")
                        .getOrDefault(type, "bin");
        FileRecord file = new FileRecord();
        file.setStorageType("local");
        file.setBucket(properties.getBucket());
        file.setObjectKey(
                prefix
                        + "/"
                        + LocalDate.now(ZoneId.of("Asia/Shanghai"))
                                .format(DateTimeFormatter.ofPattern("yyyy/MM"))
                        + "/"
                        + UUID.randomUUID()
                        + "."
                        + extension);
        file.setOriginalName(cleanName(upload.getOriginalFilename()));
        file.setContentType(type);
        file.setSizeBytes((long) content.length);
        file.setSha256(sha256(content));
        file.setCreatedBy(user);
        file.setCreatedAt(IsoTime.now());
        try {
            storage.put(file.getBucket(), file.getObjectKey(), content, type);
            // execute返回前已完成数据库提交；失败则补偿本次新上传的随机对象。
            transactions.execute(
                    status -> {
                        // 若未来由外层事务调用，最终回滚时也清理对象。
                        TransactionSynchronizationManager.registerSynchronization(
                                new TransactionSynchronization() {
                                    @Override
                                    public void afterCompletion(int completion) {
                                        if (completion == STATUS_ROLLED_BACK) {
                                            cleanup(file);
                                        }
                                    }
                                });
                        mapper.insert(file);
                        return null;
                    });
        } catch (RuntimeException e) {
            cleanup(file);
            throw e;
        }
        return info(file);
    }

    private void cleanup(FileRecord file) {
        try {
            storage.delete(file.getBucket(), file.getObjectKey());
        } catch (RuntimeException cleanup) {
            log.warn("上传失败且对象清理失败，需清理本次对象：{}/{}", file.getBucket(), file.getObjectKey());
        }
    }

    static String cleanName(String original) {
        String name = original == null ? "upload" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "").strip();
        if (name.isEmpty()) {
            name = "upload";
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    static String detectType(byte[] b) {
        if (b.length >= 8
                && b[0] == (byte) 137
                && b[1] == 80
                && b[2] == 78
                && b[3] == 71
                && b[4] == 13
                && b[5] == 10
                && b[6] == 26
                && b[7] == 10) {
            return "image/png";
        }
        if (b.length >= 3 && b[0] == (byte) 255 && b[1] == (byte) 216 && b[2] == (byte) 255) {
            return "image/jpeg";
        }
        if (b.length >= 6
                && (new String(b, 0, 6, StandardCharsets.US_ASCII).equals("GIF87a")
                        || new String(b, 0, 6, StandardCharsets.US_ASCII).equals("GIF89a"))) {
            return "image/gif";
        }
        if (b.length >= 12
                && new String(b, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                && new String(b, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) {
            return "image/webp";
        }
        if (b.length >= 5 && new String(b, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
            return "application/pdf";
        }
        return "application/octet-stream";
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
