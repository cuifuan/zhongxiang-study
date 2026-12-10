package com.jiean.project.files.storage;

import java.io.InputStream;

/**
 * 对象存储访问边界。
 *
 * <p>单机版由 {@link LocalFileStorage} 实现；保留接口是为了将来可替换为
 * 对象存储或内存实现，也让题图服务不感知具体介质。
 *
 * @author ekko
 */
public interface ObjectStorage {

    void put(String bucket, String key, byte[] content, String contentType);

    StoredObject open(String bucket, String key);

    void delete(String bucket, String key);

    /** 对象内容流及其长度，流的关闭责任转交调用方。 */
    record StoredObject(InputStream stream, long size) {
    }
}
