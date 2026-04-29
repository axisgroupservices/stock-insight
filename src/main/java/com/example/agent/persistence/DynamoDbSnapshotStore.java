package com.example.agent.persistence;

import com.example.agent.config.EnvLoader;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClientBuilder;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class DynamoDbSnapshotStore {

    private static final int SAFE_PAYLOAD_LIMIT_BYTES = 350_000;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public Map<String, Object> saveLatest(Map<String, Object> snapshot, String source, List<String> requestedSectors, int limit) {
        String tableName = firstPresent(EnvLoader.get("DYNAMODB_SNAPSHOT_TABLE"), EnvLoader.get("SNAPSHOTS_NAME"));
        if (tableName.isBlank()) {
            return Map.of(
                    "enabled", false,
                    "status", "skipped",
                    "reason", "DYNAMODB_SNAPSHOT_TABLE is not configured."
            );
        }

        String payloadJson = toJson(snapshot);
        if (payloadJson.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > SAFE_PAYLOAD_LIMIT_BYTES) {
            throw new IllegalStateException("Snapshot JSON is too large for a safe DynamoDB item write.");
        }

        String generatedAt = firstPresent(
                stringValue(snapshot.get("generatedAt")),
                stringValue(snapshot.get("refreshedAt")),
                Instant.now().toString()
        );
        String pkName = firstPresent(EnvLoader.get("DYNAMODB_SNAPSHOT_PK_NAME"), "pk");
        String skName = firstPresent(EnvLoader.get("DYNAMODB_SNAPSHOT_SK_NAME"), "sk");
        String pkValue = firstPresent(EnvLoader.get("DYNAMODB_SNAPSHOT_PK_VALUE"), "SECTOR_SNAPSHOT");
        String skValue = latestSortKey(requestedSectors, limit);

        Map<String, AttributeValue> item = new LinkedHashMap<>();
        item.put(pkName, AttributeValue.fromS(pkValue));
        item.put(skName, AttributeValue.fromS(skValue));
        item.put("snapshotKey", AttributeValue.fromS(skValue));
        item.put("source", AttributeValue.fromS(firstPresent(source, "unknown")));
        item.put("snapshotType", AttributeValue.fromS(stringValue(snapshot.getOrDefault("snapshotType", "sector-snapshot"))));
        item.put("generatedAt", AttributeValue.fromS(generatedAt));
        item.put("updatedAt", AttributeValue.fromS(Instant.now().toString()));
        item.put("payloadJson", AttributeValue.fromS(payloadJson));

        List<String> sectors = normalizeSectors(requestedSectors);
        if (sectors.isEmpty()) {
            sectors = extractSectors(snapshot);
        }
        if (!sectors.isEmpty()) {
            item.put("sectors", AttributeValue.fromSs(sectors));
        }
        item.put("limit", AttributeValue.fromN(String.valueOf(Math.max(1, limit))));

        dynamoDbClient().putItem(PutItemRequest.builder()
                .tableName(tableName)
                .item(item)
                .build());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("enabled", true);
        result.put("status", "stored");
        result.put("tableName", tableName);
        result.put("partitionKeyName", pkName);
        result.put("partitionKeyValue", pkValue);
        result.put("sortKeyName", skName);
        result.put("sortKeyValue", skValue);
        result.put("generatedAt", generatedAt);
        result.put("sectors", sectors);
        return result;
    }

    public Optional<Map<String, Object>> loadLatest(List<String> requestedSectors, int limit) {
        String tableName = firstPresent(EnvLoader.get("DYNAMODB_SNAPSHOT_TABLE"), EnvLoader.get("SNAPSHOTS_NAME"));
        if (tableName.isBlank()) {
            return Optional.empty();
        }

        String pkName = firstPresent(EnvLoader.get("DYNAMODB_SNAPSHOT_PK_NAME"), "pk");
        String skName = firstPresent(EnvLoader.get("DYNAMODB_SNAPSHOT_SK_NAME"), "sk");
        String pkValue = firstPresent(EnvLoader.get("DYNAMODB_SNAPSHOT_PK_VALUE"), "SECTOR_SNAPSHOT");
        String skValue = latestSortKey(requestedSectors, limit);

        Map<String, AttributeValue> key = Map.of(
                pkName, AttributeValue.fromS(pkValue),
                skName, AttributeValue.fromS(skValue)
        );

        GetItemResponse response = dynamoDbClient().getItem(GetItemRequest.builder()
                .tableName(tableName)
                .key(key)
                .consistentRead(false)
                .build());
        if (!response.hasItem() || !response.item().containsKey("payloadJson")) {
            return Optional.empty();
        }

        try {
            Map<String, Object> payload = objectMapper.readValue(response.item().get("payloadJson").s(), new com.fasterxml.jackson.core.type.TypeReference<>() {
            });
            payload = unwrapScheduledSnapshot(payload);
            payload.put("dynamoDbRead", Map.of(
                    "status", "loaded",
                    "tableName", tableName,
                    "partitionKeyName", pkName,
                    "partitionKeyValue", pkValue,
                    "sortKeyName", skName,
                    "sortKeyValue", skValue
            ));
            return Optional.of(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to parse latest snapshot from DynamoDB", ex);
        }
    }

    private Map<String, Object> unwrapScheduledSnapshot(Map<String, Object> payload) {
        Object nestedSnapshot = payload.get("snapshot");
        if (!(nestedSnapshot instanceof Map<?, ?> nestedMap)) {
            return payload;
        }

        Map<String, Object> unwrapped = objectMapper.convertValue(nestedMap, new com.fasterxml.jackson.core.type.TypeReference<>() {
        });
        if (payload.containsKey("refreshedAt")) {
            unwrapped.put("storedAt", payload.get("refreshedAt"));
        }
        if (payload.containsKey("source")) {
            unwrapped.put("storedSource", payload.get("source"));
        }
        return unwrapped;
    }

    private DynamoDbClient dynamoDbClient() {
        String region = firstPresent(EnvLoader.get("AWS_REGION"), EnvLoader.get("AWS_DEFAULT_REGION"), "us-east-1");
        DynamoDbClientBuilder builder = DynamoDbClient.builder()
                .region(Region.of(region))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .httpClientBuilder(UrlConnectionHttpClient.builder());

        String endpoint = EnvLoader.get("DYNAMODB_ENDPOINT_OVERRIDE");
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    private String toJson(Map<String, Object> snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize snapshot for DynamoDB", ex);
        }
    }

    private List<String> extractSectors(Map<String, Object> snapshot) {
        Object snapshotValue = snapshot.get("snapshot");
        if (snapshotValue instanceof Map<?, ?> nestedSnapshot) {
            return extractSectorsFromObject(nestedSnapshot.get("sectors"));
        }
        return extractSectorsFromObject(snapshot.get("sectors"));
    }

    private String latestSortKey(List<String> requestedSectors, int limit) {
        List<String> sectors = normalizeSectors(requestedSectors);
        String sectorPart = sectors.isEmpty() ? "unknown" : String.join("+", sectors);
        return "LATEST#sectors=" + sectorPart + "#limit=" + Math.max(1, limit);
    }

    private List<String> normalizeSectors(List<String> requestedSectors) {
        if (requestedSectors == null) {
            return List.of();
        }
        List<String> sectors = requestedSectors.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(value -> value.trim().toLowerCase(java.util.Locale.US))
                .distinct()
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        Collections.sort(sectors);
        return sectors;
    }

    private List<String> extractSectorsFromObject(Object sectorsObject) {
        if (!(sectorsObject instanceof List<?> sectors)) {
            return List.of();
        }

        List<String> names = new ArrayList<>();
        for (Object sector : sectors) {
            if (sector instanceof Map<?, ?> sectorMap) {
                String name = stringValue(firstPresentObject(sectorMap.get("matchedSector"), sectorMap.get("requestedSector")));
                if (!name.isBlank() && !names.contains(name)) {
                    names.add(name);
                }
            } else {
                String name = stringValue(sector);
                if (!name.isBlank() && !names.contains(name)) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    private static Object firstPresentObject(Object first, Object second) {
        String firstValue = stringValue(first);
        return firstValue.isBlank() ? second : first;
    }

    private static String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String firstPresent(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }
}
