package com.scopepilot.backend;

import com.scopepilot.backend.domain.entities.Message;
import com.scopepilot.backend.domain.entities.Project;
import com.scopepilot.backend.domain.enums.MessageSender;
import com.scopepilot.backend.repositories.AgreementItemRepository;
import com.scopepilot.backend.repositories.MessageRepository;
import com.scopepilot.backend.repositories.ProjectRepository;
import com.scopepilot.backend.services.DemoSeedService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("integration")
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class DemoSeedIntegrationTest {

    private static final String DEMO_KEY = "coffee-shop-landing-page";

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private DemoSeedService demoSeedService;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private AgreementItemRepository agreementItemRepository;

    @Autowired
    private MessageRepository messageRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @Test
    void seedEndpointIsIdempotent() throws Exception {
        mockMvc.perform(post("/api/v1/demo/seed"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created").value(true));

        mockMvc.perform(post("/api/v1/demo/seed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(false))
                .andExpect(jsonPath("$.project.demo").value(true))
                .andExpect(jsonPath("$.rateCard.length()").value(3))
                .andExpect(jsonPath("$.agreementItems.length()").value(6))
                .andExpect(jsonPath("$.paymentMilestones[1].status").value("UNPAID"));

        assertThat(projectRepository.findAll().stream().filter(Project::isDemo)).hasSize(1);
    }

    @Test
    @Transactional
    void duplicateDedupHashWithinProjectIsRejected() {
        demoSeedService.seedCoffeeShopDemo();
        Project project = projectRepository.findByDemoKey(DEMO_KEY).orElseThrow();

        messageRepository.saveAndFlush(message(project, "hash-1"));

        assertThatThrownBy(() -> messageRepository.saveAndFlush(message(project, "hash-1")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void reimportingTheSameChatDoesNotCreateDuplicateMessages() throws Exception {
        demoSeedService.seedCoffeeShopDemo();
        Project project = projectRepository.findByDemoKey(DEMO_KEY).orElseThrow();
        long messagesBefore = messageRepository.count();
        String body = """
                {
                  "format": "ANDROID",
                  "freelancerName": "Harvlin",
                  "dateOrder": "DMY",
                  "text": "[21/12/2026, 09:00] Client: Please add a dashboard"
                }
                """;

        mockMvc.perform(post("/api/v1/projects/{id}/chat/import", project.getId())
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parsedCount").value(1))
                .andExpect(jsonPath("$.insertedCount").value(1))
                .andExpect(jsonPath("$.duplicateCount").value(0));

        mockMvc.perform(post("/api/v1/projects/{id}/chat/import", project.getId())
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.insertedCount").value(0))
                .andExpect(jsonPath("$.duplicateCount").value(1));

        assertThat(messageRepository.count()).isEqualTo(messagesBefore + 1);
    }

    @Test
    void deletingProjectRemovesIt() throws Exception {
        demoSeedService.seedCoffeeShopDemo();
        Project project = projectRepository.findByDemoKey(DEMO_KEY).orElseThrow();

        mockMvc.perform(delete("/api/v1/projects/{id}", project.getId()))
                .andExpect(status().isNoContent());

        assertThat(projectRepository.existsById(project.getId())).isFalse();
        assertThat(agreementItemRepository.findByProjectIdOrderByIdAsc(project.getId())).isEmpty();
    }

    private static Message message(Project project, String dedupHash) {
        return Message.builder()
                .project(project)
                .sentAt(LocalDateTime.of(2026, 12, 1, 9, 0))
                .sender(MessageSender.CLIENT)
                .content("sure, can add that too")
                .dedupHash(dedupHash)
                .build();
    }
}
