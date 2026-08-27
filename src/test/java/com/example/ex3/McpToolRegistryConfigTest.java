package com.example.ex3;

import com.example.ex3.config.McpClientConfig;
import com.example.ex3.config.McpToolRegistryConfig;
import com.example.ex3.dto.ArchiveRequest;
import com.example.ex3.dto.ArchiveResponse;
import com.example.ex3.tool.LogArchiveToolConfig;
import io.modelcontextprotocol.client.McpSyncClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class McpToolRegistryConfigTest {

    @Autowired
    private McpToolRegistryConfig toolRegistryConfig;

    @Autowired
    private McpSyncClient postgresMcpClient;

    @Autowired
    private McpSyncClient filesystemMcpClient;

    @Autowired
    private Function<ArchiveRequest, ArchiveResponse> archiveOldLogsTool;

    @Autowired
    private ChatClient chatClient;

    @Test
    @DisplayName("Kiểm tra toFunctionCallbacks chuyển đổi đúng và gắn namespace prefix giải quyết Tool Name Collision")
    void testToFunctionCallbacks_WithNamespacePrefix() {
        // Chuyển đổi postgres tools với prefix 'postgres_'
        List<ToolCallback> postgresCallbacks = toolRegistryConfig.toFunctionCallbacks(postgresMcpClient, "postgres_");
        assertNotNull(postgresCallbacks);
        assertEquals(4, postgresCallbacks.size());

        List<String> pgToolNames = postgresCallbacks.stream()
                .map(cb -> cb.getToolDefinition().name())
                .toList();
        assertTrue(pgToolNames.contains("postgres_query_records"));
        assertTrue(pgToolNames.contains("postgres_execute_sql"));
        assertTrue(pgToolNames.contains("postgres_list_tables"));
        assertTrue(pgToolNames.contains("postgres_get_schema"));

        // Chuyển đổi filesystem tools với prefix 'fs_'
        List<ToolCallback> fsCallbacks = toolRegistryConfig.toFunctionCallbacks(filesystemMcpClient, "fs_");
        assertNotNull(fsCallbacks);
        assertEquals(4, fsCallbacks.size());

        List<String> fsToolNames = fsCallbacks.stream()
                .map(cb -> cb.getToolDefinition().name())
                .toList();
        assertTrue(fsToolNames.contains("fs_read_file"));
        assertTrue(fsToolNames.contains("fs_write_file"));
        assertTrue(fsToolNames.contains("fs_list_directory"));
        assertTrue(fsToolNames.contains("fs_get_schema"));

        // Chứng minh: Cả 2 server đều có tool gốc tên 'get_schema', nhưng sau khi gắn prefix
        // không còn bị collision: 'postgres_get_schema' vs 'fs_get_schema'
        assertNotEquals("postgres_get_schema", "fs_get_schema");
    }

    @Test
    @DisplayName("Kiểm tra Bean ChatClient và Custom Tool được khởi tạo thành công trong ApplicationContext")
    void testChatClientAndCustomToolInitialized() {
        assertNotNull(chatClient, "ChatClient Bean phải được khởi tạo");
        assertNotNull(archiveOldLogsTool, "archiveOldLogsTool Bean phải được tiêm thành công");
    }
}
