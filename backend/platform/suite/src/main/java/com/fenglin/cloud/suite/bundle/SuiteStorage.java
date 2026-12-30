package com.fenglin.cloud.suite.bundle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.suite.config.SuiteFactoryProperties;

/**
 * 制品存储适配器。生产走对象存储（分片上传 + 预签名 URL）；
 * 本地/测试用文件系统实现同一接口语义：uploadId → 文件，导出产物落 exports/。
 */
@Component
public class SuiteStorage {

    private final SuiteFactoryProperties properties;

    public SuiteStorage(SuiteFactoryProperties properties) {
        this.properties = properties;
    }

    /**
     * 上传相关数据，入参依次为uploadId 入参。
     *
     * @param uploadId uploadId 入参
     *
     * @return 相关数据
     */
    public Path uploadPath(String uploadId) {
        return root().resolve("uploads").resolve(uploadId + ".flsuite");
    }

    /**
     * 导出相关数据，入参依次为exportId 入参。
     *
     * @param exportId exportId 入参
     *
     * @return 相关数据
     */
    public Path exportPath(String exportId) {
        return root().resolve("exports").resolve(exportId + ".flsuite");
    }

    public String contentType() {
        return "application/octet-stream";
    }

    /**
     * 处理相关数据，入参依次为uploadId 入参、content 入参。
     *
     * @param uploadId uploadId 入参
     *
     * @param content content 入参
     *
     * @return 相关数据
     */
    public Path writeUpload(String uploadId, byte[] content) {
        return write(uploadPath(uploadId), content);
    }

    /**
     * 处理相关数据，入参依次为exportId 入参、content 入参。
     *
     * @param exportId exportId 入参
     *
     * @param content content 入参
     *
     * @return 相关数据
     */
    public Path writeExport(String exportId, byte[] content) {
        return write(exportPath(exportId), content);
    }

    /**
     * 处理相关数据，入参依次为path 入参。
     *
     * @param path path 入参
     *
     * @return 相关数据
     */
    public byte[] read(Path path) {
        try {
            return Files.readAllBytes(path);
        } catch (IOException ex) {
            throw new ApiException("FL130101", "制品文件读取失败：" + ex.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * 解析相关数据，入参依次为relative 入参。
     *
     * @param relative relative 入参
     *
     * @return 相关数据
     */
    public Path resolve(String relative) {
        Path root = root().normalize();
        Path path = root.resolve(relative).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("存储路径越界：" + relative);
        }
        return path;
    }

    private Path write(Path path, byte[] content) {
        try {
            Files.createDirectories(path.getParent());
            Path temp = path.resolveSibling(path.getFileName() + "." + UUID.randomUUID() + ".tmp");
            Files.write(temp, content);
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            return path;
        } catch (IOException ex) {
            throw new ApiException("FL130101", "制品文件写入失败：" + ex.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private Path root() {
        return Path.of(properties.getStorageDir()).toAbsolutePath();
    }
}
