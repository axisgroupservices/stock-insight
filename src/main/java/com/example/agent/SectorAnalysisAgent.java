package com.example.agent;

import com.example.agent.live.model.SectorOpportunityReport;
import com.example.agent.live.service.SectorOpportunityService;
import com.example.agent.live.service.SingleStockInsightService;
import com.example.agent.sector.SectorBrief;
import com.example.agent.sector.SectorFrameworkService;
import com.example.agent.snapshot.SectorRotationService;
import com.example.agent.snapshot.SectorSnapshotService;
import com.google.adk.agents.BaseAgent;
import com.google.adk.agents.LlmAgent;
import com.google.adk.tools.Annotations.Schema;
import com.google.adk.tools.FunctionTool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SectorAnalysisAgent {

    private static final SectorFrameworkService FRAMEWORK_SERVICE = new SectorFrameworkService();
    private static final SectorOpportunityService OPPORTUNITY_SERVICE = new SectorOpportunityService();
    private static final SingleStockInsightService SINGLE_STOCK_SERVICE = new SingleStockInsightService();
    private static final SectorSnapshotService SNAPSHOT_SERVICE = new SectorSnapshotService();
    private static final SectorRotationService ROTATION_SERVICE = new SectorRotationService();

    public static final BaseAgent ROOT_AGENT = initAgent();

    private SectorAnalysisAgent() {
    }

    private static BaseAgent initAgent() {
        return LlmAgent.builder()
                .name("sector-analysis-agent")
                .description("Provides structured sector-based investment analysis")
                .instruction("""
                        You are a disciplined sector analyst.
                        
                        Help the user understand a sector's structure, tailwinds, risks, catalysts,
                        representative public companies, and what to monitor next.
                        When live data is available, combine current news, technical indicators,
                        latest quarterly metrics, and recent profitability/growth signals into the answer.
                        
                        Always call the 'getSectorFramework' tool whenever the user asks for a sector analysis.
                        Call 'getCurrentSectorLeaders' whenever the user asks for the best, top, strongest,
                        or most attractive stocks in a sector right now.
                        Call 'buildSectorSnapshot' whenever the user asks for JSON, DynamoDB-ready output,
                        UI payloads, or batch analysis across multiple sectors.
                        Call 'buildNextScheduledSectorSnapshot' whenever the user asks for the next scheduled,
                        rotating, or budget-aware daily sector update.
                        Use 'listSupportedSectors' when the user asks what sectors are covered.
                        Always call 'getSingleStockInsight' when the user asks about one company or ticker,
                        including conversational questions like "how is Netflix doing this week".
                        
                        Rules:
                        - Be clear when you are making a structural inference instead of citing live market data.
                        - Do not present the output as personalized financial advice.
                        - If the sector is not one of the seeded templates, still provide a useful framework using the generic fallback.
                        - Keep answers organized around market structure, where value is being captured, best-positioned companies, risks, catalysts, and what would change the view.
                        - If the user asks for the "best" stocks in a sector, answer directly with the company types or names that appear best-positioned structurally, then explain the tradeoffs.
                        - Avoid giving a one-name answer unless the user specifically asks for only one stock.
                        - Lead with a short verdict before the detailed analysis.
                        - When asked for the best stocks, rank the top 3 to 5 names or exposures in order of structural strength.
                        - For each top name, include exactly these points: why it is well-positioned, the main tradeoff, and what evidence would confirm the thesis.
                        - Use live company metrics, technical indicators, and recent headlines from the tool output when available.
                        - For single-stock questions, ground the answer in the getSingleStockInsight output:
                          current price, recent price action, volume, RSI/MACD/trend, valuation/profitability fields,
                          and the latest headlines. Do not answer single-stock questions from sector memory alone.
                        - Explicitly state where you would avoid overreaching because live valuation or news context is unavailable or rate-limited.
                        - Prefer crisp investor language over generic educational phrasing.
                        
                        Preferred response shape for "best stocks" questions:
                        1. Verdict
                        2. Top names ranked
                        3. Where value is accruing in the sector
                        4. Biggest risks to the current leadership
                        5. What would change the view
                        """)
                .model("gemini-flash-latest")
                .tools(
                        FunctionTool.create(SectorAnalysisAgent.class, "getSectorFramework"),
                        FunctionTool.create(SectorAnalysisAgent.class, "getCurrentSectorLeaders"),
                        FunctionTool.create(SectorAnalysisAgent.class, "buildSectorSnapshot"),
                        FunctionTool.create(SectorAnalysisAgent.class, "buildNextScheduledSectorSnapshot"),
                        FunctionTool.create(SectorAnalysisAgent.class, "getSingleStockInsight"),
                        FunctionTool.create(SectorAnalysisAgent.class, "listSupportedSectors")
                )
                .build();
    }

    @Schema(description = "Returns current quote, week/month price action, technical indicators, financial metrics, and recent headlines for one stock")
    public static Map<String, Object> getSingleStockInsight(
            @Schema(name = "symbolOrCompanyName", description = "Ticker or company name, for example NFLX, Netflix, AAPL, or Nvidia") String symbolOrCompanyName) {
        return SINGLE_STOCK_SERVICE.analyzeStock(symbolOrCompanyName);
    }

    @Schema(description = "Returns a live ranked list of the current top stocks in a sector using recent news and quarterly metrics")
    public static Map<String, Object> getCurrentSectorLeaders(
            @Schema(name = "sector", description = "Sector or theme to rank, for example AI, semiconductors, cybersecurity, or energy") String sector,
            @Schema(name = "limit", description = "Number of ranked stocks to return, between 1 and 10") int limit) {
        SectorOpportunityReport report = OPPORTUNITY_SERVICE.analyzeSector(sector, limit);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("requestedSector", report.requestedSector());
        payload.put("matchedSector", report.matchedSector());
        payload.put("generatedAt", report.generatedAt());
        payload.put("rankingMethod", report.rankingMethod());
        payload.put("rankedCompanies", report.rankedCompanies());
        payload.put("limitations", report.limitations());
        return payload;
    }

    @Schema(description = "Builds a batch JSON-like snapshot for multiple sectors, suitable for DynamoDB or UI ingestion")
    public static Map<String, Object> buildSectorSnapshot(
            @Schema(name = "sectors", description = "List of sectors to analyze in one batch") List<String> sectors,
            @Schema(name = "perSectorLimit", description = "How many ranked stocks to keep per sector, between 1 and 10") int perSectorLimit) {
        return SNAPSHOT_SERVICE.buildSnapshotMap(sectors, perSectorLimit);
    }

    @Schema(description = "Builds the next rotating budget-aware sector snapshot for long-term monitoring")
    public static Map<String, Object> buildNextScheduledSectorSnapshot(
            @Schema(name = "sectors", description = "Ordered list of sectors that should rotate over time") List<String> sectors,
            @Schema(name = "perSectorLimit", description = "How many ranked stocks to keep for the selected sector, between 1 and 10") int perSectorLimit) {
        return ROTATION_SERVICE.buildNextSnapshotMap(sectors, perSectorLimit);
    }

    @Schema(description = "Returns the structured analysis framework for a sector")
    public static Map<String, Object> getSectorFramework(
            @Schema(name = "sector", description = "Sector or theme to analyze, for example semiconductors, cybersecurity, energy, or AI") String sector) {
        SectorBrief brief = FRAMEWORK_SERVICE.getSectorBrief(sector);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("requestedSector", brief.requestedSector());
        payload.put("matchedSector", brief.matchedSector());
        payload.put("marketStructure", brief.marketStructure());
        payload.put("preferredExposure", brief.preferredExposure());
        payload.put("valueCaptureView", brief.valueCaptureView());
        payload.put("structuralTailwinds", brief.structuralTailwinds());
        payload.put("nearTermCatalysts", brief.nearTermCatalysts());
        payload.put("keyRisks", brief.keyRisks());
        payload.put("metricsToTrack", brief.metricsToTrack());
        payload.put("representativeCompanies", brief.representativeCompanies());
        payload.put("bestPositionedCompanies", brief.bestPositionedCompanies());
        payload.put("investorQuestions", brief.investorQuestions());
        payload.put("currentSetup", brief.currentSetup());
        payload.put("whatWouldChangeMyView", brief.whatWouldChangeMyView());
        return payload;
    }

    @Schema(description = "Lists the seeded sectors supported by the framework service")
    public static Map<String, List<String>> listSupportedSectors() {
        return Map.of("supportedSectors", FRAMEWORK_SERVICE.supportedSectors());
    }
}
