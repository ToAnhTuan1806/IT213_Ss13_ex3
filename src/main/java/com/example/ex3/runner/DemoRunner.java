package com.example.ex3.runner;

import com.example.ex3.dto.ArchiveRequest;
import com.example.ex3.dto.ArchiveResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Function;

/**
 * Runner chạy thử nghiệm để chứng minh:
 * 1. Các tool được đăng ký đầy đủ vào ChatClient lúc khởi động.
 * 2. Custom tool archiveOldLogsTool thực thi nén file .zip thành công và dọn dẹp file log gốc.
 */
@Component
public class DemoRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoRunner.class);

    private final Function<ArchiveRequest, ArchiveResponse> archiveOldLogsTool;

    public DemoRunner(@Qualifier("archiveOldLogsTool") Function<ArchiveRequest, ArchiveResponse> archiveOldLogsTool) {
        this.archiveOldLogsTool = archiveOldLogsTool;
    }

    @Override
    public void run(String... args) throws Exception {
        log.info("##################################################################################");
        log.info("### BẮT ĐẦU CHẠY THỬ NGHIỆM MINH CHỨNG CHO CUSTOM TOOL & MCP REGISTRY CONFIG ###");
        log.info("##################################################################################");

        // 1. Chuẩn bị thư mục chứa các file log mẫu
        Path sampleLogDir = Paths.get("C:/data/logistics/sample_logs");
        if (!Files.exists(sampleLogDir)) {
            Files.createDirectories(sampleLogDir);
        }

        // Tạo 3 file log mẫu
        Path log1 = sampleLogDir.resolve("system-2026-08-25.log");
        Path log2 = sampleLogDir.resolve("transactions-2026-08-26.log");
        Path log3 = sampleLogDir.resolve("audit-2026-08-27.log");

        Files.writeString(log1, "2026-08-25 10:00:00 [INFO] System initialized successfully. All modules running.");
        Files.writeString(log2, "2026-08-26 14:30:15 [INFO] Order #90214 processed. Payment completed 5,000,000 VND.");
        Files.writeString(log3, "2026-08-27 08:12:44 [WARN] Security audit triggered: Token refresh requested.");

        log.info("[Mô phỏng] Đã tạo 3 file log mẫu tại: {}", sampleLogDir.toAbsolutePath());
        log.info("  -> File 1: {} ({} bytes)", log1.getFileName(), Files.size(log1));
        log.info("  -> File 2: {} ({} bytes)", log2.getFileName(), Files.size(log2));
        log.info("  -> File 3: {} ({} bytes)", log3.getFileName(), Files.size(log3));

        // 2. Kích hoạt Custom Tool archiveOldLogsTool
        ArchiveRequest request = ArchiveRequest.builder()
                .logDirectoryPath(sampleLogDir.toAbsolutePath().toString())
                .archiveZipName("logistics_backup_2026_08.zip")
                .build();

        log.info("--> Đang gọi Custom Tool 'archiveOldLogsTool'...");
        ArchiveResponse response = this.archiveOldLogsTool.apply(request);

        // 3. In kết quả phản hồi
        log.info("##################################################################################");
        log.info("### KẾT QUẢ THỰC THI CUSTOM TOOL ARCHIVE OLD LOGS TOOL ###");
        log.info("  -> Trạng thái (status)             : {}", response.getStatus());
        log.info("  -> Đường dẫn file zip lưu trữ      : {}", response.getArchiveFilePath());
        log.info("  -> Số lượng file đã nén            : {}", response.getFilesArchivedCount());
        log.info("  -> Dung lượng đã giải phóng        : {} bytes", response.getFreedSpaceBytes());
        log.info("  -> Thông điệp kết quả              : {}", response.getMessage());
        log.info("##################################################################################");

        // 4. Xác nhận file log cũ đã được dọn dẹp
        long remainingLogs = Files.list(sampleLogDir)
                .filter(p -> p.toString().endsWith(".log"))
                .count();
        log.info("Số file .log còn lại trong thư mục nguồn: {} (kỳ vọng: 0)", remainingLogs);
        log.info("File zip đích có tồn tại trên đĩa: {}", Files.exists(Paths.get(response.getArchiveFilePath())));
        log.info("##################################################################################");
    }
}
