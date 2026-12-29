package com.scopepilot.backend.services;

import com.scopepilot.backend.domain.dto.DemoResetResponse;
import com.scopepilot.backend.domain.dto.DemoSeedResponse;

public interface DemoSeedService {

    DemoSeedResponse seedCoffeeShopDemo();

    DemoResetResponse resetAllDemos();
}
