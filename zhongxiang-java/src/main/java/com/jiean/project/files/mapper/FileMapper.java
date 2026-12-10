package com.jiean.project.files.mapper;

import com.jiean.project.files.entity.FileRecord;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 访问文件资源元数据。
 *
 * @author ekko
 */
@Mapper
public interface FileMapper extends BaseMapper<FileRecord> {
    @Select(
            "SELECT id,storage_type,bucket,object_key,original_name,content_type,size_bytes,sha256,created_by,created_at FROM sys_file WHERE created_by=#{owner} ORDER BY id DESC LIMIT 50")
    List<FileRecord> recent(String owner);
}
