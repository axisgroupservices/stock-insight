package com.example.agent.live.model;

public record QuarterlyCashFlowSnapshot(
        String fiscalDateEnding,
        double operatingCashflow,
        double capitalExpenditures,
        double dividendPayout
) {
}
