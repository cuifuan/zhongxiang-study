package com.jiean.project.files.storage;

import com.jiean.project.files.config.StorageProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * 基于本地文件系统的对象存储实现。
 *
 * <p>对象键形如 {@code quiz/2026/12/<uuid>.png}，落地为
 * {@code <root>/<bucket>/quiz/2026/12/<uuid>.png}。所有路径都做归一化与越界校验，
 * 防止通过对象键跳出存储根目录。
 *
 * @author ekko
 */
@Component
public class LocalFileStorage implements ObjectStorage {

    private final Path root;

    public LocalFileStorage(StorageProperties properties) {
        this.root = properties.resolvedRoot().toAbsolutePath().normalize();
    }

    @Override
    public void put(String bucket, String key, byte[] content, String contentType) {
        Path target = resolve(bucket, key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content, StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            throw unavailable(e);
        }
    }

    @Override
    public StoredObject open(String bucket, String key) {
        Path target = resolve(bucket, key);
        try {
            return new StoredObject(Files.newInputStream(target), Files.size(target));
        } catch (IOException e) {
            throw unavailable(e);
        }
    }

    @Override
    public void delete(String bucket, String key) {
        try {
            Files.deleteIfExists(resolve(bucket, key));
        } catch (IOException e) {
            throw unavailable(e);
        }
    }

    private Path resolve(String bucket, String key) {
        Path base = root.resolve(bucket).normalize();
        Path target = base.resolve(key).normalize();
        if (!target.startsWith(base)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "非法的对象路径");
        }
        return target;
    }

    private ResponseStatusException unavailable(IOException cause) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "本地文件存储不可用", cause);
    }

    /** 仅供测试与启动日志使用。 */
    public Path root() {
        return root;
    }

    /** 判断对象是否存在，用于迁移期核对历史文件。 */
    public boolean exists(String bucket, String key) {
        return Files.isRegularFile(resolve(bucket, key));
    }

    /** 以流方式写入，供备份工具复制对象。 */
    public void putStream(String bucket, String key, InputStream stream) throws IOException {
        Path target = resolve(bucket, key);
        Files.createDirectories(target.getParent());
        Files.copy(stream, target);
    }
}
