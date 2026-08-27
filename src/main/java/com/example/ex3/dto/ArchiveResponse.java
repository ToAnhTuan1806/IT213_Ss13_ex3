package com.example.ex3.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO chứa kết quả trả về từ archiveOldLogsTool.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ArchiveResponse {

    /** Đường dẫn tuyệt đối đến tệp .zip vừa được tạo */
    private String archiveFilePath;

    /** Số lượng file log đã được nén thành công */
    private int filesArchivedCount;

    /** Tổng dung lượng đĩa đã được giải phóng (tính theo Bytes) */
    private long freedSpaceBytes;

    /** Trạng thái thực thi: SUCCESS, NO_LOGS_FOUND, FAILED */
    private String status;

    /** Thông điệp chi tiết mô tả kết quả hoặc lỗi gặp phải */
    private String message;
}
