package com.example.ex3.tool;

import com.example.ex3.dto.ArchiveRequest;
import com.example.ex3.dto.ArchiveResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Description;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Cấu hình Custom Tool nội bộ nén log và dọn dẹp giải phóng ổ cứng.
 */
@Configuration
public class LogArchiveToolConfig {

    private static final Logger log = LoggerFactory.getLogger(LogArchiveToolConfig.class);
    
    // Thư mục lưu trữ file .zip theo yêu cầu nghiệp vụ
    public static final String ARCHIVE_DESTINATION_DIR = "C:/data/logistics/archives/";

    /**
     * Custom Tool archiveOldLogsTool:
     * Nén tất cả các file .log trong logDirectoryPath thành file .zip đặt tại C:/data/logistics/archives/
     * và xóa file log gốc sau khi nén thành công.
     */
    @Bean(name = "archiveOldLogsTool")
    @Description("Archives and compresses old .log files from a specified directory into a single .zip file under C:/data/logistics/archives/ and deletes original logs to free disk space.")
    public Function<ArchiveRequest, ArchiveResponse> archiveOldLogsTool() {
        return request -> {
            log.info("[archiveOldLogsTool] Nhận yêu cầu nén log: logDirectoryPath={}, archiveZipName={}",
                    request != null ? request.getLogDirectoryPath() : null,
                    request != null ? request.getArchiveZipName() : null);

            // 1. Kiểm tra tham số đầu vào
            if (request == null || request.getLogDirectoryPath() == null || request.getLogDirectoryPath().isBlank()
                    || request.getArchiveZipName() == null || request.getArchiveZipName().isBlank()) {
                log.error("[archiveOldLogsTool] Lỗi: Thiếu tham số bắt buộc logDirectoryPath hoặc archiveZipName");
                return ArchiveResponse.builder()
                        .status("FAILED")
                        .message("Yêu cầu không hợp lệ: logDirectoryPath và archiveZipName không được để trống")
                        .build();
            }

            Path sourceDirPath = Paths.get(request.getLogDirectoryPath());

            // 2. Kiểm tra thư mục nguồn có tồn tại không
            if (!Files.exists(sourceDirPath)) {
                log.error("[archiveOldLogsTool] Lỗi: Thư mục nguồn không tồn tại: {}", sourceDirPath.toAbsolutePath());
                return ArchiveResponse.builder()
                        .status("FAILED")
                        .message("Thư mục nguồn không tồn tại: " + sourceDirPath.toAbsolutePath())
                        .build();
            }

            if (!Files.isDirectory(sourceDirPath)) {
                log.error("[archiveOldLogsTool] Lỗi: Đường dẫn nguồn không phải là thư mục: {}", sourceDirPath.toAbsolutePath());
                return ArchiveResponse.builder()
                        .status("FAILED")
                        .message("Đường dẫn nguồn không phải là thư mục hợp lệ: " + sourceDirPath.toAbsolutePath())
                        .build();
            }

            // Chuẩn hóa tên file zip
            String zipFileName = request.getArchiveZipName().trim();
            if (!zipFileName.toLowerCase().endsWith(".zip")) {
                zipFileName += ".zip";
            }

            Path archiveDirPath = Paths.get(ARCHIVE_DESTINATION_DIR);
            Path targetZipPath = archiveDirPath.resolve(zipFileName);

            try {
                // 3. Đảm bảo thư mục lưu trữ đích C:/data/logistics/archives/ tồn tại
                if (!Files.exists(archiveDirPath)) {
                    Files.createDirectories(archiveDirPath);
                    log.info("[archiveOldLogsTool] Đã tạo thư mục lưu trữ đích: {}", archiveDirPath.toAbsolutePath());
                }

                // 4. Quét tìm tất cả các file có đuôi .log
                List<Path> logFiles;
                try (Stream<Path> stream = Files.list(sourceDirPath)) {
                    logFiles = stream
                            .filter(Files::isRegularFile)
                            .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".log"))
                            .collect(Collectors.toList());
                }

                if (logFiles.isEmpty()) {
                    log.warn("[archiveOldLogsTool] Không tìm thấy file .log nào trong thư mục: {}", sourceDirPath.toAbsolutePath());
                    return ArchiveResponse.builder()
                            .archiveFilePath(targetZipPath.toAbsolutePath().toString())
                            .filesArchivedCount(0)
                            .freedSpaceBytes(0L)
                            .status("NO_LOGS_FOUND")
                            .message("Không tìm thấy file .log nào trong thư mục để nén: " + sourceDirPath.toAbsolutePath())
                            .build();
                }

                log.info("[archiveOldLogsTool] Đã tìm thấy {} file .log. Bắt đầu nén vào: {}",
                        logFiles.size(), targetZipPath.toAbsolutePath());

                long totalFreedBytes = 0;

                // 5. Nén các file .log bằng ZipOutputStream
                try (FileOutputStream fos = new FileOutputStream(targetZipPath.toFile());
                     BufferedOutputStream bos = new BufferedOutputStream(fos);
                     ZipOutputStream zos = new ZipOutputStream(bos)) {

                    byte[] buffer = new byte[8192];
                    for (Path logFile : logFiles) {
                        File file = logFile.toFile();
                        long fileSize = file.length();
                        totalFreedBytes += fileSize;

                        ZipEntry zipEntry = new ZipEntry(file.getName());
                        zos.putNextEntry(zipEntry);

                        try (FileInputStream fis = new FileInputStream(file)) {
                            int bytesRead;
                            while ((bytesRead = fis.read(buffer)) != -1) {
                                zos.write(buffer, 0, bytesRead);
                            }
                        }
                        zos.closeEntry();
                        log.debug("[archiveOldLogsTool] Đã thêm file vào zip: {} ({} bytes)", file.getName(), fileSize);
                    }
                    zos.finish();
                }

                // 6. Xóa các file .log gốc sau khi nén thành công để giải phóng dung lượng đĩa
                int deletedCount = 0;
                for (Path logFile : logFiles) {
                    try {
                        Files.delete(logFile);
                        deletedCount++;
                        log.debug("[archiveOldLogsTool] Đã xóa file log gốc: {}", logFile.toAbsolutePath());
                    } catch (IOException e) {
                        log.warn("[archiveOldLogsTool] Không thể xóa file log gốc: {} - Lỗi: {}",
                                logFile.toAbsolutePath(), e.getMessage());
                    }
                }

                log.info("[archiveOldLogsTool] Hoàn thành nén và dọn dẹp: Đã lưu {}, nén {} files, giải phóng {} bytes",
                        targetZipPath.toAbsolutePath(), deletedCount, totalFreedBytes);

                return ArchiveResponse.builder()
                        .archiveFilePath(targetZipPath.toAbsolutePath().toString())
                        .filesArchivedCount(deletedCount)
                        .freedSpaceBytes(totalFreedBytes)
                        .status("SUCCESS")
                        .message(String.format("Nén thành công %d file log, giải phóng %,d bytes. File lưu tại: %s",
                                deletedCount, totalFreedBytes, targetZipPath.toAbsolutePath()))
                        .build();

            } catch (IOException e) {
                log.error("[archiveOldLogsTool] Lỗi IO trong quá trình nén hoặc xóa file: {}", e.getMessage(), e);
                return ArchiveResponse.builder()
                        .archiveFilePath(targetZipPath.toAbsolutePath().toString())
                        .status("FAILED")
                        .message("Lỗi I/O: " + e.getMessage())
                        .build();
            } catch (Exception e) {
                log.error("[archiveOldLogsTool] Lỗi ngoại lệ không mong muốn: {}", e.getMessage(), e);
                return ArchiveResponse.builder()
                        .status("FAILED")
                        .message("Lỗi không xác định: " + e.getMessage())
                        .build();
            }
        };
    }
}
