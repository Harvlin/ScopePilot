package com.scopepilot.backend.config;

import com.scopepilot.backend.services.impl.DenyByDefaultApprovalGate;
import com.scopepilot.backend.services.impl.T2ApprovalGate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class T2ApprovalConfiguration {

    @Bean
    @ConditionalOnMissingBean(T2ApprovalGate.class)
    public T2ApprovalGate denyByDefaultApprovalGate() {
        return new DenyByDefaultApprovalGate();
    }
}
