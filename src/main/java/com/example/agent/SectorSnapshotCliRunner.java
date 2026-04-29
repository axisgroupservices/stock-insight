package com.example.agent;

import com.example.agent.snapshot.SectorSnapshotService;

import java.util.Arrays;
import java.util.List;

public final class SectorSnapshotCliRunner {

    private SectorSnapshotCliRunner() {
    }

    public static void main(String[] args) {
        if (args.length == 0) {
            throw new IllegalArgumentException("""
                    Pass sectors as a comma-separated first argument.
                    Example: artificial intelligence,semiconductors,cybersecurity
                    """);
        }

        int limit = 5;
        int sectorArgEnd = args.length;
        String trailingArg = args[args.length - 1];
        if (trailingArg.matches("\\d+")) {
            limit = Integer.parseInt(trailingArg);
            sectorArgEnd = args.length - 1;
        }

        String sectorInput = String.join(" ", Arrays.copyOfRange(args, 0, sectorArgEnd));
        List<String> sectors = Arrays.stream(sectorInput.split(","))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .toList();

        SectorSnapshotService snapshotService = new SectorSnapshotService();
        System.out.println(snapshotService.buildSnapshotJson(sectors, limit));
    }
}
