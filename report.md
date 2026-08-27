# BÁO CÁO KỸ THUẬT: TRIỂN KHAI CUSTOM JAVA TOOL & TÍCH HỢP MULTI-SERVER MCP VÀO SPRING AI CHATCLIENT

---

## 1. Tổng Quan Bài Toán & Kiến Trúc Tích Hợp

Trong các hệ thống AI Agent doanh nghiệp, Agent không chỉ tương tác với các **MCP Server bên ngoài** (như cơ sở dữ liệu PostgreSQL, File System) mà còn cần sử dụng các **Custom Tool nội bộ** được viết trực tiếp bằng mã nguồn Java trong ứng dụng Spring Boot.

Bài toán đặt ra:
1. **Custom Tool `archiveOldLogsTool`**: Nén toàn bộ các file `.log` trong một thư mục được chỉ định thành một tệp nén `.zip` lưu tại `C:/data/logistics/archives/`, sau đó xóa các file log gốc để giải phóng dung lượng ổ cứng.
2. **Tích hợp Multi-Server vào `ChatClient`**: Nạp tự động các công cụ từ `postgresMcpClient`, `filesystemMcpClient` và `archiveOldLogsTool` vào `ChatClient.Builder#defaultTools()`.
3. **Xử lý xung đột tên công cụ (Tool Name Collision)**: Tránh lỗi khi nhiều MCP Server hoặc Custom Tool có cùng tên công cụ (ví dụ cả 2 server đều chứa tool `get_schema`).

---

## 2. Giải Pháp Kỹ Thuật Chi Tiết

### 2.1. Thiết kế Custom Tool `archiveOldLogsTool`
- **Khai báo Bean**: Được cấu hình dưới dạng một Java `@Bean(name = "archiveOldLogsTool")` trả về `Function<ArchiveRequest, ArchiveResponse>` kèm chú thích `@Description` để cung cấp siêu dữ liệu (metadata) rõ ràng cho LLM.
- **DTOs**:
  - `ArchiveRequest`: Chứa `logDirectoryPath` (đường dẫn thư mục log) và `archiveZipName` (tên file zip đích).
  - `ArchiveResponse`: Chứa `archiveFilePath`, `filesArchivedCount`, `freedSpaceBytes`, `status` (`SUCCESS`, `NO_LOGS_FOUND`, `FAILED`), và `message`.
- **Luồng xử lý nén & dọn dẹp**:
  1. Kiểm tra tính hợp lệ của tham số đầu vào và xác thực thư mục nguồn tồn tại.
  2. Tự động tạo thư mục lưu trữ đích `C:/data/logistics/archives/` nếu chưa có.
  3. Lọc danh sách các file có đuôi `.log` bằng `Files.list(...)` stream.
  4. Sử dụng luồng `ZipOutputStream` kết hợp `BufferedOutputStream` và `FileOutputStream` để nén tuần tự từng file log thành file zip.
  5. Đóng luồng nén, sau đó gọi `Files.delete(...)` để xóa an toàn từng file log gốc đã nén.
  6. Xử lý ngoại lệ chu đáo (`IOException`, `IllegalArgumentException`,...), ghi log chi tiết qua `SLF4J` và trả về mã trạng thái phản hồi.

---

### 2.2. Giải Pháp Xử Lý Xung Đột Tên Công Cụ (Tool Name Collision)

#### Vấn đề (Problem):
Khi tích hợp nhiều MCP Server cùng lúc (ví dụ: `PostgresMcpServer` và `FileSystemMcpServer`), cả 2 server đều có thể xuất bản một tool có cùng tên, chẳng hạn như `get_schema` (Postgres trả về Database Schema, FileSystem trả về thư mục metadata). Nếu đăng ký trực tiếp vào `ChatClient`, công cụ đăng ký sau sẽ ghi đè công cụ trước hoặc khiến LLM gọi nhầm công cụ (Ambiguous Tool Calling).

#### Giải pháp triển khai (Namespace Prefix Delegation):
1. **Lớp Wrapper `NamespacedToolCallback`**:
   - Hiện thực giao diện `ToolCallback` của Spring AI.
   - Ghi đè phương thức `getToolDefinition()` để tạo một `ToolDefinition` mới với tên đã được gắn tiền tố namespace: `namespacedName = namespacePrefix + originalName` (ví dụ: `postgres_get_schema`, `fs_get_schema`).
   - Giữ nguyên `description` và `inputSchema` gốc, đồng thời ủy quyền lệnh gọi thực thi `.call(toolInput)` nguyên bản về cho MCP Client tương ứng.
2. **Phương thức chuyển đổi `toFunctionCallbacks(McpSyncClient client, String namespacePrefix)`**:
   - Sử dụng `SyncMcpToolCallbackProvider` để đọc mảng các `ToolCallback` từ `McpSyncClient`.
   - Ánh xạ từng callback qua `NamespacedToolCallback` với tiền tố riêng (`postgres_` cho Postgres server, `fs_` cho FileSystem server).
   - Đóng gói Custom Tool `archiveOldLogsTool` thành `FunctionCallback` của Spring AI và nạp tất cả vào `ChatClient.Builder#defaultTools()`.

---

## 3. Minh Chứng Chạy Thực Tế (Execution Evidence)

### 3.1. Danh Sách Công Cụ Được Nạp Vào `ChatClient` Lúc Khởi Động

Khi ứng dụng Spring Boot khởi động, lớp cấu hình `McpToolRegistryConfig` tự động chuyển đổi, gắn namespace và đăng ký tổng cộng **9 công cụ** vào `ChatClient`:

```text
2026-08-27T22:59:38.339+07:00  INFO 15312 --- [ex3] [    Test worker] c.e.ex3.config.McpToolRegistryConfig     : ==================================================================================
2026-08-27T22:59:38.340+07:00  INFO 15312 --- [ex3] [    Test worker] c.e.ex3.config.McpToolRegistryConfig     : [McpToolRegistryConfig] Tổng số công cụ nạp vào ChatClient: 9
2026-08-27T22:59:38.340+07:00  INFO 15312 --- [ex3] [    Test worker] c.e.ex3.config.McpToolRegistryConfig     :   -> [MCP Tool]    Tên: postgres_query_records    | Mô tả: Truy vấn dữ liệu từ bảng trong PostgreSQL với mệnh đề SELECT
2026-08-27T22:59:38.341+07:00  INFO 15312 --- [ex3] [    Test worker] c.e.ex3.config.McpToolRegistryConfig     :   -> [MCP Tool]    Tên: postgres_execute_sql      | Mô tả: Thực thi câu lệnh DDL/DML trên PostgreSQL (INSERT, UPDATE, DELETE)
2026-08-27T22:59:38.341+07:00  INFO 15312 --- [ex3] [    Test worker] c.e.ex3.config.McpToolRegistryConfig     :   -> [MCP Tool]    Tên: postgres_list_tables      | Mô tả: Liệt kê danh sách tất cả các bảng hiện có trong database
2026-08-27T22:59:38.341+07:00  INFO 15312 --- [ex3] [    Test worker] c.e.ex3.config.McpToolRegistryConfig     :   -> [MCP Tool]    Tên: postgres_get_schema       | Mô tả: Lấy lược đồ schema cấu trúc các bảng trong cơ sở dữ liệu PostgreSQL
2026-08-27T22:59:38.341+07:00  INFO 15312 --- [ex3] [    Test worker] c.e.ex3.config.McpToolRegistryConfig     :   -> [MCP Tool]    Tên: fs_read_file              | Mô tả: Đọc nội dung văn bản từ một tệp tin trên hệ thống
2026-08-27T22:59:38.341+07:00  INFO 15312 --- [ex3] [    Test worker] c.e.ex3.config.McpToolRegistryConfig     :   -> [MCP Tool]    Tên: fs_write_file             | Mô tả: Ghi nội dung văn bản vào tệp tin trên hệ thống
2026-08-27T22:59:38.341+07:00  INFO 15312 --- [ex3] [    Test worker] c.e.ex3.config.McpToolRegistryConfig     :   -> [MCP Tool]    Tên: fs_list_directory         | Mô tả: Liệt kê danh sách các tệp và thư mục con trong đường dẫn
2026-08-27T22:59:38.341+07:00  INFO 15312 --- [ex3] [    Test worker] c.e.ex3.config.McpToolRegistryConfig     :   -> [MCP Tool]    Tên: fs_get_schema             | Mô tả: Lấy cấu trúc định dạng metadata của hệ thống file lưu trữ
2026-08-27T22:59:38.341+07:00  INFO 15312 --- [ex3] [    Test worker] c.e.ex3.config.McpToolRegistryConfig     :   -> [Custom Tool] Tên: archiveOldLogsTool        | Mô tả: Nén toàn bộ các file .log từ thư mục chỉ định thành 1 file .zip đặt tại C:/data/logistics/archives/ và xóa file log gốc để giải phóng ổ cứng.
2026-08-27T22:59:38.341+07:00  INFO 15312 --- [ex3] [    Test worker] c.e.ex3.config.McpToolRegistryConfig     : ==================================================================================
```

> **Ghi chú về xung đột tên**: Hai công cụ ban đầu cùng có tên `get_schema` đã được phân tách rõ ràng thành `postgres_get_schema` và `fs_get_schema`, đảm bảo tính toàn vẹn khi đăng ký vào `ChatClient`.

---

### 3.2. Log Thực Thi Thực Tế Của Custom Tool `archiveOldLogsTool`

Mô phỏng kích hoạt `archiveOldLogsTool` nén 3 file log mẫu trong thư mục `C:\data\logistics\sample_logs` sang file `logistics_backup_2026_08.zip` đặt tại `C:\data\logistics\archives\`:

```text
2026-08-27T22:59:38.695+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        : ##################################################################################
2026-08-27T22:59:38.695+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        : ### BẮT ĐẦU CHẠY THỬ NGHIỆM MINH CHỨNG CHO CUSTOM TOOL & MCP REGISTRY CONFIG ###
2026-08-27T22:59:38.695+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        : ##################################################################################
2026-08-27T22:59:38.698+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        : [Mô phỏng] Đã tạo 3 file log mẫu tại: C:\data\logistics\sample_logs
2026-08-27T22:59:38.698+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        :   -> File 1: system-2026-08-25.log (80 bytes)
2026-08-27T22:59:38.698+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        :   -> File 2: transactions-2026-08-26.log (83 bytes)
2026-08-27T22:59:38.698+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        :   -> File 3: audit-2026-08-27.log (77 bytes)
2026-08-27T22:59:38.698+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        : --> Đang gọi Custom Tool 'archiveOldLogsTool'...
2026-08-27T22:59:38.698+07:00  INFO 15312 --- [ex3] [    Test worker] c.example.ex3.tool.LogArchiveToolConfig  : [archiveOldLogsTool] Nhận yêu cầu nén log: logDirectoryPath=C:\data\logistics\sample_logs, archiveZipName=logistics_backup_2026_08.zip
2026-08-27T22:59:38.699+07:00  INFO 15312 --- [ex3] [    Test worker] c.example.ex3.tool.LogArchiveToolConfig  : [archiveOldLogsTool] Đã tìm thấy 3 file .log. Bắt đầu nén vào: C:\data\logistics\archives\logistics_backup_2026_08.zip
2026-08-27T22:59:38.704+07:00  INFO 15312 --- [ex3] [    Test worker] c.example.ex3.tool.LogArchiveToolConfig  : [archiveOldLogsTool] Hoàn thành nén và dọn dẹp: Đã lưu C:\data\logistics\archives\logistics_backup_2026_08.zip, nén 3 files, giải phóng 240 bytes
2026-08-27T22:59:38.704+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        : ##################################################################################
2026-08-27T22:59:38.704+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        : ### KẾT QUẢ THỰC THI CUSTOM TOOL ARCHIVE OLD LOGS TOOL ###
2026-08-27T22:59:38.704+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        :   -> Trạng thái (status)             : SUCCESS
2026-08-27T22:59:38.704+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        :   -> Đường dẫn file zip lưu trữ      : C:\data\logistics\archives\logistics_backup_2026_08.zip
2026-08-27T22:59:38.704+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        :   -> Số lượng file đã nén            : 3
2026-08-27T22:59:38.706+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        :   -> Dung lượng đã giải phóng        : 240 bytes
2026-08-27T22:59:38.706+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        :   -> Thông điệp kết quả              : Nén thành công 3 file log, giải phóng 240 bytes. File lưu tại: C:\data\logistics\archives\logistics_backup_2026_08.zip
2026-08-27T22:59:38.706+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        : ##################################################################################
2026-08-27T22:59:38.706+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        : Số file .log còn lại trong thư mục nguồn: 0 (kỳ vọng: 0)
2026-08-27T22:59:38.706+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        : File zip đích có tồn tại trên đĩa: true
2026-08-27T22:59:38.706+07:00  INFO 15312 --- [ex3] [    Test worker] com.example.ex3.runner.DemoRunner        : ##################################################################################
```

---

### 3.3. Kết Quả Kiểm Thử Tự Động (JUnit 5 Test Suite)

Toàn bộ các ca kiểm thử trong `LogArchiveToolTest` và `McpToolRegistryConfigTest` đều vượt qua:

```text
> Task :test

LogArchiveToolTest > Trả về NO_LOGS_FOUND khi thư mục không có file .log nào PASSED
LogArchiveToolTest > Trả về FAILED khi đường dẫn thư mục nguồn không tồn tại PASSED
LogArchiveToolTest > Nén log thành công, tạo file zip, xóa file log gốc và tính đúng dung lượng giải phóng PASSED
LogArchiveToolTest > Trả về FAILED khi truyền request null hoặc thiếu tham số bắt buộc PASSED
McpToolRegistryConfigTest > Kiểm tra toFunctionCallbacks chuyển đổi đúng và gắn namespace prefix giải quyết Tool Name Collision PASSED
McpToolRegistryConfigTest > Kiểm tra Bean ChatClient và Custom Tool được khởi tạo thành công trong ApplicationContext PASSED

BUILD SUCCESSFUL in 9s
4 actionable tasks: 3 executed, 1 up-to-date
```
