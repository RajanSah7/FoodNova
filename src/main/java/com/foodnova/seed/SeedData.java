package com.foodnova.seed;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Map;

/** Shape of seed/foodnova-seed.json: the one place assumed kitchen figures live. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SeedData(List<Window> serviceWindows,
                       List<CanteenSeed> canteens,
                       List<ItemSeed> items,
                       List<UserSeed> users,
                       History history) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Window(String start, String end) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CanteenSeed(String code, String name, String nameTa, String location,
                              int bufferMin, int shelfCount, int slotMinutes, int slotCapacity,
                              int walkinSharePct, List<StationSeed> stations, List<String> items) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StationSeed(String code, String name, String nameTa, int units) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ItemSeed(String code, String name, String nameTa, String icon, String station,
                           int prepMin, int batchSize, double price, boolean veg, int stock, int popularity) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserSeed(String username, String password, String role, String displayName,
                           String registerNo, String phone, String canteen) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record History(int days, Map<String, Integer> weekdayOrdersPerCanteen, double weekendFactor,
                          Map<String, Double> channelMix, Map<String, Double> cancelRate,
                          Map<String, Double> noShowRate, double lateReadyRate,
                          List<Double> slotWeights, long seed) {}
}
