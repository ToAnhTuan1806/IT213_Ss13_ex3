package com.example.ex3;

import com.example.ex3.dto.ArchiveRequest;
import com.example.ex3.dto.ArchiveResponse;
import com.example.ex3.tool.LogArchiveToolConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.function.Function;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

class LogArchiveToolTest {

    private Function<ArchiveRequest, ArchiveResponse> archiveOldLogsTool;
    private Path tempLogDir;

    @BeforeEach
    void setUp() throws IOException {
        LogArchiveToolConfig config = new LogArchiveToolConfig();
        this.archiveOldLogsTool = config.archiveOldLogsTool();

        this.tempLogDir = Files.createTempDirectory("test_logs_");
    }

    @AfterEach
    void tearDown() throws IOException {
        if (Files.exists(tempLogDir)) {
            Files.walk(tempLogDir)
                    .sorted(Comparator.reverseOrder())
                    .map(Path::toFile)
                    .forEach(File::delete);
        }
    }

    @Test
    @DisplayName("Nén log thành công, tạo file zip, xóa file log gốc và tính đúng dung lượng giải phóng")
    void testArchiveLogs_Success() throws IOException {
        // Tạo 2 file .log và 1 file .txt (file .txt không được nén hay xóa)
        Path log1 = tempLogDir.resolve("server.log");
        Path log2 = tempLogDir.resolve("error.log");
        Path txt1 = tempLogDir.resolve("readme.txt");

        Files.writeString(log1, "Log message line 1\nLog message line 2\n");
        Files.writeString(log2, "Error: Null pointer exception\n");
        Files.writeString(txt1, "Do not touch this text file");

        long expectedFreedBytes = Files.size(log1) + Files.size(log2);

        String zipName = "unit_test_archive_" + System.currentTimeMillis() + ".zip";
        ArchiveRequest request = ArchiveRequest.builder()
                .logDirectoryPath(tempLogDir.toAbsolutePath().toString())
                .archiveZipName(zipName)
                .build();

        ArchiveResponse response = archiveOldLogsTool.apply(request);

        assertNotNull(response);
        assertEquals("SUCCESS", response.getStatus());
        assertEquals(2, response.getFilesArchivedCount());
        assertEquals(expectedFreedBytes, response.getFreedSpaceBytes());

        Path archiveZipPath = Paths.get(response.getArchiveFilePath());
        assertTrue(Files.exists(archiveZipPath), "File zip lưu trữ phải được tạo ra");

        // Kiểm tra nội dung zip có chứa đúng 2 entry
        try (ZipFile zipFile = new ZipFile(archiveZipPath.toFile())) {
            assertNotNull(zipFile.getEntry("server.log"));
            assertNotNull(zipFile.getEntry("error.log"));
            assertNull(zipFile.getEntry("readme.txt"));
        }

        // Kiểm tra file log gốc đã bị xóa
        assertFalse(Files.exists(log1), "server.log gốc phải bị xóa");
        assertFalse(Files.exists(log2), "error.log gốc phải bị xóa");
        assertTrue(Files.exists(txt1), "readme.txt phải được giữ nguyên");

        // Dọn dẹp file zip test
        Files.deleteIfExists(archiveZipPath);
    }

    @Test
    @DisplayName("Trả về NO_LOGS_FOUND khi thư mục không có file .log nào")
    void testArchiveLogs_NoLogsFound() {
        ArchiveRequest request = ArchiveRequest.builder()
                .logDirectoryPath(tempLogDir.toAbsolutePath().toString())
                .archiveZipName("empty_test.zip")
                .build();

        ArchiveResponse response = archiveOldLogsTool.apply(request);

        assertNotNull(response);
        assertEquals("NO_LOGS_FOUND", response.getStatus());
        assertEquals(0, response.getFilesArchivedCount());
        assertEquals(0L, response.getFreedSpaceBytes());
    }

    @Test
    @DisplayName("Trả về FAILED khi đường dẫn thư mục nguồn không tồn tại")
    void testArchiveLogs_NonExistentDirectory() {
        ArchiveRequest request = ArchiveRequest.builder()
                .logDirectoryPath("C:/non_existent_directory_xyz_123")
                .archiveZipName("fail_test.zip")
                .build();

        ArchiveResponse response = archiveOldLogsTool.apply(request);

        assertNotNull(response);
        assertEquals("FAILED", response.getStatus());
        assertTrue(response.getMessage().contains("không tồn tại"));
    }

    @Test
    @DisplayName("Trả về FAILED khi truyền request null hoặc thiếu tham số bắt buộc")
    void testArchiveLogs_InvalidRequest() {
        ArchiveResponse responseNull = archiveOldLogsTool.apply(null);
        assertEquals("FAILED", responseNull.getStatus());

        ArchiveResponse responseMissingName = archiveOldLogsTool.apply(
                ArchiveRequest.builder().logDirectoryPath(tempLogDir.toString()).build()
        );
        assertEquals("FAILED", responseMissingName.getStatus());
    }
}
