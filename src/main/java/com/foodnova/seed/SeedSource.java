package com.foodnova.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/** Parses the seed file once. Location can be overridden with FOODNOVA_SEED_FILE. */
@Component
public class SeedSource {
    private final SeedData data;

    public SeedSource(ObjectMapper mapper,
                      @Value("${foodnova.seed-file:classpath:seed/foodnova-seed.json}") Resource file) {
        try (InputStream in = file.getInputStream()) {
            this.data = mapper.readValue(in, SeedData.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read seed file " + file, e);
        }
    }

    public SeedData get() {
        return data;
    }
}
