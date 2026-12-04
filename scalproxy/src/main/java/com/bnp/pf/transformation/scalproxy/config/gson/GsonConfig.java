package com.bnp.pf.transformation.scalproxy.config.gson;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Instant;
import java.time.LocalDateTime;

// TODO: importurile erau restranse in poza; pachetul pentru LocalDateTimeTypeAdapter e cel din vis - pastreaza-l pe cel actual.
import com.bnp.pf.transformation.commons.api.generalproxyobs.builder.gson.LocalDateTimeTypeAdapter;

// Neschimbat.
@Configuration
public class GsonConfig {

    @Bean
    public Gson createGson() {
        return new GsonBuilder()
                .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeTypeAdapter())
                .registerTypeAdapter(Instant.class, new InstantTypeAdapter())
                .create();
    }
}
