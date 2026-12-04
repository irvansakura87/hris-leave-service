package com.example.hris.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI hrisLeaveServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("HRIS Leave Service API")
                        .version("v1")
                        .description("API untuk manajemen karyawan dan pengajuan cuti."));
    }
}
