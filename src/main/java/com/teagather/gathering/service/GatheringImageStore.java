package com.teagather.gathering.service;

import com.teagather.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.UUID;

// 모임 게시글 사진 저장소 (InhaWorks FileStore 의 비공개 저장 방식)
//  - static 밖 폴더(app.gathering.upload-dir)에 UUID 이름으로 저장 → 주소를 알아도 컨트롤러를 거쳐야 열린다
//  - 확장자·브라우저가 보낸 Content-Type 을 믿지 않고 파일 앞부분(매직 바이트)으로 jpg/png/gif/webp 만 받는다
//  - 저장한 뒤 DB 트랜잭션이 롤백되면 방금 저장한 파일을 지운다 (고아 파일 방지)
@Slf4j
@Component
public class GatheringImageStore {

    public static final int MAX_IMAGES = 10;

    private final Path root;
    private final long maxBytes;

    public GatheringImageStore(@Value("${app.gathering.upload-dir:data/uploads/gathering}") String dir,
                               @Value("${app.gathering.max-image-mb:10}") long maxImageMb) {
        this.root = Paths.get(dir).toAbsolutePath().normalize();
        this.maxBytes = maxImageMb * 1024 * 1024;
    }

    public record Stored(String path, String originalName, String contentType, long size) {
    }

    public Stored store(MultipartFile file) {
        if (file == null || file.isEmpty()) return null;
        if (file.getSize() > maxBytes) throw new BusinessException("사진 한 장은 " + (maxBytes / 1024 / 1024) + "MB 까지 올릴 수 있어요.");
        String[] type = detect(file);
        if (type == null) throw new BusinessException("사진(jpg, png, gif, webp)만 올릴 수 있어요.");
        String rel = YearMonth.now().format(DateTimeFormatter.ofPattern("yyyyMM")) + "/" + UUID.randomUUID() + "." + type[1];
        Path target = root.resolve(rel).normalize();
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(target.getParent());
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("사진 저장에 실패했어요.", e);
        }
        deleteOnRollback(target);
        return new Stored(rel, cleanName(file.getOriginalFilename()), type[0], file.getSize());
    }

    // 상대 경로 → 실제 위치 (폴더 밖을 가리키면 null)
    public Path resolve(String rel) {
        if (rel == null || rel.isBlank()) return null;
        Path p = root.resolve(rel).normalize();
        return p.startsWith(root) ? p : null;
    }

    // 커밋된 뒤에 지운다 (지우기가 롤백되면 파일은 남아 있어야 하므로)
    public void deleteAfterCommit(String rel) {
        Path p = resolve(rel);
        if (p == null) return;
        Runnable del = () -> {
            try {
                Files.deleteIfExists(p);
            } catch (IOException e) {
                log.warn("=======> 모임 사진 삭제 실패 : {}", p, e);
            }
        };
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            del.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                del.run();
            }
        });
    }

    private void deleteOnRollback(Path target) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) return;
                try {
                    Files.deleteIfExists(target);
                } catch (IOException e) {
                    log.warn("=======> 롤백된 모임 사진 삭제 실패 : {}", target, e);
                }
            }
        });
    }

    // 파일 앞 12바이트로 형식 판별 → {Content-Type, 확장자}
    static String[] detect(MultipartFile file) {
        byte[] h;
        try (InputStream in = file.getInputStream()) {
            h = in.readNBytes(12);
        } catch (IOException e) {
            return null;
        }
        if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) return new String[]{"image/jpeg", "jpg"};
        if (h.length >= 8 && Arrays.equals(Arrays.copyOf(h, 8), new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})) return new String[]{"image/png", "png"};
        if (h.length >= 4 && h[0] == 'G' && h[1] == 'I' && h[2] == 'F' && h[3] == '8') return new String[]{"image/gif", "gif"};
        if (h.length >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') return new String[]{"image/webp", "webp"};
        return null;
    }

    private static String cleanName(String name) {
        String n = name == null ? "" : name;
        n = n.substring(Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\')) + 1);
        return n.length() > 200 ? n.substring(n.length() - 200) : n;
    }
}
