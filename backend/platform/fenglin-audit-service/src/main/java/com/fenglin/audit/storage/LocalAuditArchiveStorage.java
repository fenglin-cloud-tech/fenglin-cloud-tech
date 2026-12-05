package com.fenglin.audit.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

/**
 * 本地/冷存储实现：明确非 WORM，只依赖 SHA-256 与读回校验保证归档完整性。
 * 对象键视为相对路径，禁止越出归档根目录。
 */
public class LocalAuditArchiveStorage implements AuditArchiveStorage {

    private final Path root;

    public LocalAuditArchiveStorage(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    @Override
    public String wormMode() {
        return FILESYSTEM_DEV;
    }

    @Override
    public StoredObject put(String objectKey, byte[] content, Instant retainUntil) {
        Path target = resolve(objectKey);
        try {
            Files.createDirectories(target.getParent());
            Path temp = Files.createTempFile(target.getParent(), ".audit-archive-", ".tmp");
            Files.write(temp, content, StandardOpenOption.TRUNCATE_EXISTING);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            String sha256 = sha256(content);
            return new StoredObject(objectKey, target.toUri().toString(), sha256, null);
        } catch (IOException ex) {
            throw new UncheckedIOException("本地归档写入失败: " + objectKey, ex);
        }
    }

    private String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    @Override
    public byte[] get(String objectKey) {
        Path target = resolve(objectKey);
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new UncheckedIOException("本地归档读取失败: " + objectKey, ex);
        }
    }

    @Override
    public String objectKey(String uri) {
        try {
            Path target = Path.of(java.net.URI.create(uri)).toAbsolutePath().normalize();
            if (!target.startsWith(root)) {
                throw new IllegalArgumentException("归档 URI 不在归档根目录内: " + uri);
            }
            return root.relativize(target).toString().replace('\\', '/');
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("无法解析归档 URI: " + uri, ex);
        }
    }

    private Path resolve(String objectKey) {
        Path target = root.resolve(objectKey).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("非法归档对象键: " + objectKey);
        }
        return target;
    }
}
