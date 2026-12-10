package com.jiean.project.files.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.jiean.project.common.result.ResultBean;
import com.jiean.project.common.util.UserContextHolder;
import com.jiean.project.files.entity.FileRecord;
import com.jiean.project.files.service.FileService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 私有文件上传与读取。
 *
 * <p>单机版文件天然属于本机账号，权限收紧为「已登录且具备刷题权限」，
 * 读取时仍按 created_by 校验归属。
 *
 * @author ekko
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/files")
public class FileController {

    private final FileService service;

    @SaCheckPermission("quiz:practice")
    @GetMapping
    public ResultBean<List<FileService.FileInfo>> recent() {
        return ResultBean.ok(service.recent(UserContextHolder.getUserId()));
    }

    @SaCheckPermission("quiz:practice")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResultBean<FileService.FileInfo> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam(defaultValue = "uploads") String purpose) {
        return ResultBean.ok(service.upload(UserContextHolder.getUserId(), file, purpose));
    }

    @SaCheckPermission("quiz:practice")
    @GetMapping("/{id}")
    public ResultBean<FileService.FileInfo> detail(@PathVariable long id) {
        return ResultBean.ok(service.info(file(id)));
    }

    @SaCheckPermission("quiz:practice")
    @GetMapping("/{id}/content")
    public ResponseEntity<InputStreamResource> content(@PathVariable long id) {
        FileRecord file = file(id);
        var object = service.open(file);
        boolean image = file.getContentType().startsWith("image/");
        String disposition =
                (image ? ContentDisposition.inline() : ContentDisposition.attachment())
                        .filename(file.getOriginalName(), StandardCharsets.UTF_8)
                        .build()
                        .toString();
        // 响应流交给 Spring MVC 的 ResourceHttpMessageConverter 发送并关闭，不能在返回前关闭。
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.getContentType()))
                .contentLength(object.size())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox")
                .cacheControl(CacheControl.noStore())
                .body(new InputStreamResource(object.stream()));
    }

    private FileRecord file(long id) {
        // 单机版没有管理员跨账号读取的场景，admin 恒为 false。
        return service.requireFile(UserContextHolder.getUserId(), id, false);
    }
}
