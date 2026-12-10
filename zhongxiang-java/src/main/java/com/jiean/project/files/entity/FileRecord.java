package com.jiean.project.files.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 文件资源元数据实体。
 *
 * @author ekko
 */
@Data
@TableName("sys_file")
public class FileRecord {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String storageType;
    private String bucket;
    private String objectKey;
    private String originalName;
    private String contentType;
    private Long sizeBytes;
    private String sha256;
    private String createdBy;
    private String createdAt;
}
