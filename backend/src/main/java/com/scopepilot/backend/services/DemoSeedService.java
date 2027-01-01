package com.scopepilot.backend.services;

import com.scopepilot.backend.config.WorkspaceKeyResolver;
import com.scopepilot.backend.domain.dto.DemoResetResponse;
import com.scopepilot.backend.domain.dto.DemoSeedResponse;

public interface DemoSeedService {

    default DemoSeedResponse seedCoffeeShopDemo() {
        return seedCoffeeShopDemo(WorkspaceKeyResolver.DEFAULT_OWNER_KEY);
    }

    DemoSeedResponse seedCoffeeShopDemo(String ownerKey);

    default DemoResetResponse resetAllDemos() {
        return resetAllDemos(WorkspaceKeyResolver.DEFAULT_OWNER_KEY);
    }

    DemoResetResponse resetAllDemos(String ownerKey);
}
