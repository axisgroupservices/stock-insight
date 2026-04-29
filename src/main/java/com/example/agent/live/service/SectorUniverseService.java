package com.example.agent.live.service;

import com.example.agent.live.model.StockUniverseEntry;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SectorUniverseService {

    private static final Map<String, List<StockUniverseEntry>> UNIVERSE = buildUniverse();

    public List<StockUniverseEntry> findCandidates(String matchedSector) {
        String key = matchedSector == null ? "" : matchedSector.toLowerCase(Locale.US).trim();
        return UNIVERSE.getOrDefault(key, List.of());
    }

    private static Map<String, List<StockUniverseEntry>> buildUniverse() {
        Map<String, List<StockUniverseEntry>> universe = new LinkedHashMap<>();

        universe.put("artificial intelligence", List.of(
                new StockUniverseEntry("NVDA", "NVIDIA"),
                new StockUniverseEntry("MSFT", "Microsoft"),
                new StockUniverseEntry("GOOGL", "Alphabet"),
                new StockUniverseEntry("AMZN", "Amazon"),
                new StockUniverseEntry("AVGO", "Broadcom"),
                new StockUniverseEntry("AMD", "AMD"),
                new StockUniverseEntry("PLTR", "Palantir"),
                new StockUniverseEntry("SNOW", "Snowflake"),
                new StockUniverseEntry("META", "Meta Platforms"),
                new StockUniverseEntry("TSM", "Taiwan Semiconductor")
        ));

        universe.put("semiconductors", List.of(
                new StockUniverseEntry("NVDA", "NVIDIA"),
                new StockUniverseEntry("AMD", "AMD"),
                new StockUniverseEntry("AVGO", "Broadcom"),
                new StockUniverseEntry("TSM", "Taiwan Semiconductor"),
                new StockUniverseEntry("ASML", "ASML"),
                new StockUniverseEntry("MU", "Micron"),
                new StockUniverseEntry("QCOM", "Qualcomm"),
                new StockUniverseEntry("MRVL", "Marvell Technology")
        ));

        universe.put("cybersecurity", List.of(
                new StockUniverseEntry("PANW", "Palo Alto Networks"),
                new StockUniverseEntry("CRWD", "CrowdStrike"),
                new StockUniverseEntry("ZS", "Zscaler"),
                new StockUniverseEntry("OKTA", "Okta"),
                new StockUniverseEntry("FTNT", "Fortinet"),
                new StockUniverseEntry("CYBR", "CyberArk")
        ));

        universe.put("cloud software", List.of(
                new StockUniverseEntry("MSFT", "Microsoft"),
                new StockUniverseEntry("NOW", "ServiceNow"),
                new StockUniverseEntry("CRM", "Salesforce"),
                new StockUniverseEntry("DDOG", "Datadog"),
                new StockUniverseEntry("SNOW", "Snowflake"),
                new StockUniverseEntry("MDB", "MongoDB")
        ));

        universe.put("healthcare", List.of(
                new StockUniverseEntry("ISRG", "Intuitive Surgical"),
                new StockUniverseEntry("DXCM", "DexCom"),
                new StockUniverseEntry("VEEV", "Veeva Systems"),
                new StockUniverseEntry("UNH", "UnitedHealth Group"),
                new StockUniverseEntry("ELV", "Elevance Health"),
                new StockUniverseEntry("ABT", "Abbott Laboratories")
        ));

        universe.put("energy", List.of(
                new StockUniverseEntry("XOM", "Exxon Mobil"),
                new StockUniverseEntry("CVX", "Chevron"),
                new StockUniverseEntry("NEE", "NextEra Energy"),
                new StockUniverseEntry("SLB", "Schlumberger"),
                new StockUniverseEntry("COP", "ConocoPhillips"),
                new StockUniverseEntry("EOG", "EOG Resources")
        ));

        universe.put("financials", List.of(
                new StockUniverseEntry("JPM", "JPMorgan Chase"),
                new StockUniverseEntry("V", "Visa"),
                new StockUniverseEntry("MA", "Mastercard"),
                new StockUniverseEntry("BLK", "BlackRock"),
                new StockUniverseEntry("GS", "Goldman Sachs"),
                new StockUniverseEntry("PYPL", "PayPal")
        ));

        universe.put("industrials", List.of(
                new StockUniverseEntry("ROK", "Rockwell Automation"),
                new StockUniverseEntry("HON", "Honeywell"),
                new StockUniverseEntry("DE", "Deere"),
                new StockUniverseEntry("CAT", "Caterpillar"),
                new StockUniverseEntry("ETN", "Eaton"),
                new StockUniverseEntry("GE", "GE Aerospace")
        ));

        universe.put("consumer internet", List.of(
                new StockUniverseEntry("META", "Meta Platforms"),
                new StockUniverseEntry("GOOGL", "Alphabet"),
                new StockUniverseEntry("AMZN", "Amazon"),
                new StockUniverseEntry("SPOT", "Spotify"),
                new StockUniverseEntry("PINS", "Pinterest"),
                new StockUniverseEntry("UBER", "Uber")
        ));

        universe.put("defense", List.of(
                new StockUniverseEntry("PLTR", "Palantir"),
                new StockUniverseEntry("LMT", "Lockheed Martin"),
                new StockUniverseEntry("NOC", "Northrop Grumman"),
                new StockUniverseEntry("RTX", "RTX"),
                new StockUniverseEntry("KTOS", "Kratos Defense"),
                new StockUniverseEntry("AVAV", "AeroVironment")
        ));

        return universe;
    }
}
