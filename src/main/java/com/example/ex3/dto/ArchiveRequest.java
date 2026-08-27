package com.example.ex3.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO chứa thông tin đầu vào cho archiveOldLogsTool.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ArchiveRequest {

    @JsonProperty(required = true)
    @JsonPropertyDescription("Đường dẫn tuyệt đối của thư mục chứa các file .log cần nén và dọn dẹp")
    private String logDirectoryPath;

    @JsonProperty(required = true)
    @JsonPropertyDescription("Tên file zip lưu trữ đích (ví dụ: old_logs_2026.zip)")
    private String archiveZipName;
}
