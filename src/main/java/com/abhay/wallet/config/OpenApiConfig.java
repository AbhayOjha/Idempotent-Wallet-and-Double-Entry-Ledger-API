package com.abhay.wallet.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI walletOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Idempotent Wallet & Double-Entry Ledger API")
                .version("1.0.0")
                .description("Wallet accounts, idempotent transfers and an append-only double-entry ledger."));
    }
}
