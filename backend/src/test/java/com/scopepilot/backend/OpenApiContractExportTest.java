package com.scopepilot.backend;

import com.scopepilot.backend.repositories.ActionRepository;
import com.scopepilot.backend.repositories.AgentRunRepository;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.ApprovalTokenRepository;
import com.scopepilot.backend.repositories.FindingRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.PaymentMilestoneRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.repositories.RateCardItemRepository;
import com.scopepilot.backend.repositories.ReminderRepository;
import com.scopepilot.backend.repositories.TraceStepRepository;
import com.scopepilot.backend.services.ActionService;
import com.scopepilot.backend.services.AgentRunService;
import com.scopepilot.backend.services.DemoSeedService;
import com.scopepilot.backend.services.FindingService;
import com.scopepilot.backend.services.ProjectIngestionService;
import com.scopepilot.backend.services.impl.AgentRunLauncher;
import com.scopepilot.backend.services.impl.RunEventPublisher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
                + "org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration,"
                + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
                + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration,"
                + "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration"
})
class OpenApiContractExportTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private DemoSeedService demoSeedService;

    @MockitoBean
    private ProjectIngestionService projectIngestionService;

    @MockitoBean
    private FindingService findingService;

    @MockitoBean
    private ActionService actionService;

    @MockitoBean
    private AgentRunService agentRunService;

    @MockitoBean
    private AgentRunLauncher agentRunLauncher;

    @MockitoBean
    private RunEventPublisher runEventPublisher;

    @MockitoBean
    private ProjectRepository projectRepository;

    @MockitoBean
    private RateCardItemRepository rateCardItemRepository;

    @MockitoBean
    private AgreementItemRepository agreementItemRepository;

    @MockitoBean
    private PaymentMilestoneRepository paymentMilestoneRepository;

    @MockitoBean
    private MessageRepository messageRepository;

    @MockitoBean
    private FindingRepository findingRepository;

    @MockitoBean
    private ActionRepository actionRepository;

    @MockitoBean
    private ApprovalTokenRepository approvalTokenRepository;

    @MockitoBean
    private AgentRunRepository agentRunRepository;

    @MockitoBean
    private TraceStepRepository traceStepRepository;

    @MockitoBean
    private ReminderRepository reminderRepository;

    @MockitoBean
    private PlatformTransactionManager platformTransactionManager;

    @MockitoBean
    private TransactionTemplate transactionTemplate;

    @Test
    void exportsLiveOpenApiContractToDocsOpenApiJson() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        String rawJson = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode root = objectMapper.readTree(rawJson);
        assertThat(root.path("info").path("title").asText()).isEqualTo("ScopePilot API");
        assertThat(root.path("paths").has("/api/v1/demo/seed")).isTrue();
        assertThat(root.path("paths").has("/api/v1/demo/reset")).isTrue();
        assertThat(root.path("paths").has("/api/v1/projects/{projectId}/hidden-bill")).isTrue();
        assertThat(root.path("paths").has("/api/v1/runs/{runId}/export")).isTrue();
        assertThat(root.path("paths").has("/api/v1/actions/{actionId}/execute")).isTrue();
        assertThat(rawJson).contains("X-Workspace-Key");

        Path outputPath = Path.of("..", "docs", "openapi.json").normalize().toAbsolutePath();
        Files.createDirectories(outputPath.getParent());
        String prettyJson = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(root) + "\n";
        Files.writeString(outputPath, prettyJson, StandardCharsets.UTF_8);
        assertThat(Files.exists(outputPath)).isTrue();
    }
}
