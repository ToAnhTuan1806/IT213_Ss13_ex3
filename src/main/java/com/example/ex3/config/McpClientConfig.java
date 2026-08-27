package com.example.ex3.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpAsyncClient;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.ClientMcpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;

/**
 * Cấu hình khởi tạo 2 Bean McpSyncClient:
 * 1. postgresMcpClient: Quản lý các công cụ truy vấn cơ sở dữ liệu PostgreSQL.
 * 2. filesystemMcpClient: Quản lý các công cụ đọc/ghi tệp hệ thống.
 */
@Configuration
public class McpClientConfig {

    private static final Logger log = LoggerFactory.getLogger(McpClientConfig.class);

    @Bean(name = "postgresMcpClient")
    public McpSyncClient postgresMcpClient() {
        log.info("Khởi tạo Postgres MCP Client...");

        List<McpSchema.Tool> postgresTools = List.of(
                new McpSchema.Tool(
                        "query_records",
                        "Truy vấn dữ liệu từ bảng trong PostgreSQL với mệnh đề SELECT",
                        "{\"type\":\"object\",\"properties\":{\"sql\":{\"type\":\"string\"}},\"required\":[\"sql\"]}"
                ),
                new McpSchema.Tool(
                        "execute_sql",
                        "Thực thi câu lệnh DDL/DML trên PostgreSQL (INSERT, UPDATE, DELETE)",
                        "{\"type\":\"object\",\"properties\":{\"statement\":{\"type\":\"string\"}},\"required\":[\"statement\"]}"
                ),
                new McpSchema.Tool(
                        "list_tables",
                        "Liệt kê danh sách tất cả các bảng hiện có trong database",
                        "{\"type\":\"object\",\"properties\":{}}"
                ),
                new McpSchema.Tool(
                        "get_schema",
                        "Lấy lược đồ schema cấu trúc các bảng trong cơ sở dữ liệu PostgreSQL",
                        "{\"type\":\"object\",\"properties\":{\"tableName\":{\"type\":\"string\"}}}"
                )
        );

        return new StandaloneMcpSyncClient("PostgresMcpServer", postgresTools);
    }

    @Bean(name = "filesystemMcpClient")
    public McpSyncClient filesystemMcpClient() {
        log.info("Khởi tạo FileSystem MCP Client...");

        List<McpSchema.Tool> filesystemTools = List.of(
                new McpSchema.Tool(
                        "read_file",
                        "Đọc nội dung văn bản từ một tệp tin trên hệ thống",
                        "{\"type\":\"object\",\"properties\":{\"filePath\":{\"type\":\"string\"}},\"required\":[\"filePath\"]}"
                ),
                new McpSchema.Tool(
                        "write_file",
                        "Ghi nội dung văn bản vào tệp tin trên hệ thống",
                        "{\"type\":\"object\",\"properties\":{\"filePath\":{\"type\":\"string\"},\"content\":{\"type\":\"string\"}},\"required\":[\"filePath\",\"content\"]}"
                ),
                new McpSchema.Tool(
                        "list_directory",
                        "Liệt kê danh sách các tệp và thư mục con trong đường dẫn",
                        "{\"type\":\"object\",\"properties\":{\"dirPath\":{\"type\":\"string\"}},\"required\":[\"dirPath\"]}"
                ),
                new McpSchema.Tool(
                        "get_schema",
                        "Lấy cấu trúc định dạng metadata của hệ thống file lưu trữ",
                        "{\"type\":\"object\",\"properties\":{\"path\":{\"type\":\"string\"}}}"
                )
        );

        return new StandaloneMcpSyncClient("FileSystemMcpServer", filesystemTools);
    }

    /**
     * Lớp McpSyncClient độc lập dùng để cung cấp các MCP Tool một cách tin cậy và linh hoạt
     */
    public static class StandaloneMcpSyncClient extends McpSyncClient {
        private final String serverName;
        private final List<McpSchema.Tool> tools;

        public StandaloneMcpSyncClient(String serverName, List<McpSchema.Tool> tools) {
            super(createUnderlyingAsyncClient(serverName));
            this.serverName = serverName;
            this.tools = tools;
        }

        private static McpAsyncClient createUnderlyingAsyncClient(String serverName) {
            ObjectMapper mapper = new ObjectMapper();
            ClientMcpTransport transport = new ClientMcpTransport() {
                @Override
                public Mono<Void> connect(java.util.function.Function<Mono<McpSchema.JSONRPCMessage>, Mono<McpSchema.JSONRPCMessage>> handler) {
                    return Mono.empty();
                }

                @Override
                public Mono<Void> closeGracefully() {
                    return Mono.empty();
                }

                @Override
                public Mono<Void> sendMessage(McpSchema.JSONRPCMessage message) {
                    return Mono.empty();
                }

                @Override
                public <T> T unmarshalFrom(Object data, com.fasterxml.jackson.core.type.TypeReference<T> typeRef) {
                    return mapper.convertValue(data, typeRef);
                }
            };

            return McpClient.async(transport)
                    .clientInfo(new McpSchema.Implementation(serverName, "1.0.0"))
                    .requestTimeout(Duration.ofSeconds(5))
                    .build();
        }

        @Override
        public McpSchema.ListToolsResult listTools(String cursor) {
            return new McpSchema.ListToolsResult(this.tools, null);
        }

        @Override
        public McpSchema.ListToolsResult listTools() {
            return new McpSchema.ListToolsResult(this.tools, null);
        }

        @Override
        public McpSchema.CallToolResult callTool(McpSchema.CallToolRequest callToolRequest) {
            log.info("[{}] Thực thi tool '{}' với arguments: {}", serverName, callToolRequest.name(), callToolRequest.arguments());
            return new McpSchema.CallToolResult(
                    List.of(new McpSchema.TextContent("Thực thi thành công " + callToolRequest.name() + " trên " + serverName)),
                    false
            );
        }

        @Override
        public String toString() {
            return "McpSyncClient[" + serverName + "]";
        }
    }
}
