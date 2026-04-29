package com.example.agent.sector;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SectorFrameworkService {

    private static final Map<String, SectorBrief> SECTOR_LIBRARY = buildLibrary();

    public SectorBrief getSectorBrief(String requestedSector) {
        String normalized = normalize(requestedSector);

        if (normalized.contains("ai") || normalized.contains("artificial intelligence")) {
            return copyForRequest(requestedSector, SECTOR_LIBRARY.get("artificial intelligence"));
        }
        if (normalized.contains("semiconductor") || normalized.contains("chip") || normalized.contains("gpu")) {
            return copyForRequest(requestedSector, SECTOR_LIBRARY.get("semiconductors"));
        }
        if (normalized.contains("cyber")) {
            return copyForRequest(requestedSector, SECTOR_LIBRARY.get("cybersecurity"));
        }
        if (normalized.contains("cloud") || normalized.contains("software")) {
            return copyForRequest(requestedSector, SECTOR_LIBRARY.get("cloud software"));
        }
        if (normalized.contains("health")) {
            return copyForRequest(requestedSector, SECTOR_LIBRARY.get("healthcare"));
        }
        if (normalized.contains("energy") || normalized.contains("oil") || normalized.contains("gas") || normalized.contains("utility")) {
            return copyForRequest(requestedSector, SECTOR_LIBRARY.get("energy"));
        }
        if (normalized.contains("financial") || normalized.contains("bank") || normalized.contains("fintech")) {
            return copyForRequest(requestedSector, SECTOR_LIBRARY.get("financials"));
        }
        if (normalized.contains("industrial") || normalized.contains("manufacturing") || normalized.contains("automation")) {
            return copyForRequest(requestedSector, SECTOR_LIBRARY.get("industrials"));
        }
        if (normalized.contains("consumer") || normalized.contains("retail") || normalized.contains("internet")) {
            return copyForRequest(requestedSector, SECTOR_LIBRARY.get("consumer internet"));
        }
        if (normalized.contains("defense") || normalized.contains("aerospace")) {
            return copyForRequest(requestedSector, SECTOR_LIBRARY.get("defense"));
        }

        return buildGenericBrief(requestedSector);
    }

    public List<String> supportedSectors() {
        return List.copyOf(SECTOR_LIBRARY.keySet());
    }

    private static SectorBrief copyForRequest(String requestedSector, SectorBrief brief) {
        return new SectorBrief(
                requestedSector,
                brief.matchedSector(),
                brief.marketStructure(),
                brief.preferredExposure(),
                brief.valueCaptureView(),
                brief.structuralTailwinds(),
                brief.nearTermCatalysts(),
                brief.keyRisks(),
                brief.metricsToTrack(),
                brief.representativeCompanies(),
                brief.bestPositionedCompanies(),
                brief.investorQuestions(),
                brief.currentSetup(),
                brief.whatWouldChangeMyView()
        );
    }

    private static SectorBrief buildGenericBrief(String requestedSector) {
        String safeSector = requestedSector == null || requestedSector.isBlank() ? "the requested sector" : requestedSector;
        return new SectorBrief(
                safeSector,
                "Generic sector framework",
                "Start by separating leaders, challengers, suppliers, and customers across the value chain.",
                "Prefer the companies with durable margins, balance-sheet flexibility, and direct exposure to the strongest part of the demand chain.",
                "Value usually accrues to the layer with pricing power, switching costs, and the clearest proof that demand is converting into profitable revenue.",
                List.of(
                        "Structural demand drivers that can sustain revenue growth for multiple years",
                        "Pricing power or consolidation that can protect margins",
                        "A product cycle, regulation, or technology shift that could expand the addressable market"
                ),
                List.of(
                        "Upcoming earnings, guidance, or investor-day commentary",
                        "Regulatory decisions or policy changes",
                        "Product launches, channel checks, or customer spending signals"
                ),
                List.of(
                        "Demand may be cyclical rather than structural",
                        "Margin pressure can appear before revenue weakness becomes obvious",
                        "Narrative enthusiasm can push valuations ahead of fundamentals"
                ),
                List.of(
                        "Revenue growth versus the sector median",
                        "Gross margin and operating leverage trends",
                        "Backlog, bookings, utilization, or customer-retention signals",
                        "Valuation multiples relative to history and peers"
                ),
                List.of("Identify the market-share leaders, key challengers, and enabling suppliers for this sector."),
                List.of(
                        "The market-share leader with the strongest unit economics",
                        "A picks-and-shovels supplier if the end market is early and volatile",
                        "A platform company with recurring revenue if adoption is already mainstream"
                ),
                List.of(
                        "Is demand driven by a durable behavior shift or a short cycle?",
                        "Which companies have the cleanest balance sheets and best unit economics?",
                        "What would invalidate the bullish thesis over the next two quarters?"
                ),
                "Use this generic framework as the base analysis and then layer in company-specific evidence.",
                "A weaker view would be warranted if growth proves cyclical, pricing power fades, or balance-sheet stress limits strategic flexibility."
        );
    }

    private static Map<String, SectorBrief> buildLibrary() {
        Map<String, SectorBrief> sectors = new LinkedHashMap<>();

        sectors.put("artificial intelligence", new SectorBrief(
                "artificial intelligence",
                "Artificial Intelligence",
                "Split the sector into model providers, compute infrastructure, cloud platforms, data tooling, and application-layer beneficiaries.",
                "Right now the cleanest structural exposure is still in compute infrastructure and hyperscaler platforms, with selective application names where adoption is clearly monetizing.",
                "At this stage of the cycle, the most visible value capture sits with the companies selling scarce compute, cloud capacity, and enterprise-grade deployment rails rather than with every application layer name.",
                List.of(
                        "Enterprise software budgets continue shifting toward automation and copilots",
                        "Model quality and inference efficiency are improving fast enough to unlock more use cases",
                        "AI infrastructure spending creates second-order demand for semiconductors, networking, storage, and security"
                ),
                List.of(
                        "Model launches, pricing changes, and enterprise adoption updates",
                        "Cloud capex commentary and GPU supply improvements",
                        "Partnership announcements between model vendors and application companies"
                ),
                List.of(
                        "Monetization can lag product excitement",
                        "Capex intensity may rise faster than near-term revenue realization",
                        "Regulatory, copyright, and data-governance pressure can hit sentiment quickly"
                ),
                List.of(
                        "Cloud capex growth",
                        "AI product attach rates",
                        "Inference economics and gross margin trends",
                        "Customer retention and seat expansion for AI-enabled products"
                ),
                List.of("Microsoft", "NVIDIA", "Alphabet", "Amazon", "Palantir", "Snowflake"),
                List.of(
                        "NVIDIA for dominant compute exposure",
                        "Microsoft for platform distribution plus enterprise monetization",
                        "Alphabet for infrastructure plus model ecosystem optionality",
                        "Amazon for cloud infrastructure leverage if enterprise workloads broaden",
                        "Palantir as a more selective software-layer beneficiary with execution risk"
                ),
                List.of(
                        "Who captures the economics: model builders, hyperscalers, or application companies?",
                        "Is adoption moving from experimentation to budgeted production workloads?",
                        "Which companies can fund the buildout without damaging balance-sheet flexibility?"
                ),
                "The long-term setup remains attractive, but leadership can rotate quickly between infrastructure and application layers.",
                "The view would soften if hyperscaler capex slows materially, inference economics stop improving, or enterprise customers resist paying for AI features at scale."
        ));

        sectors.put("semiconductors", new SectorBrief(
                "semiconductors",
                "Semiconductors",
                "Separate designers, foundries, memory, equipment, analog, and networking to avoid treating the whole chip complex as one trade.",
                "The strongest exposure is still in AI accelerators, networking, and the key manufacturing bottlenecks that remain hard to replicate.",
                "The best economics are often captured by the companies controlling scarce performance, advanced packaging, or critical networking rather than by the whole chip complex equally.",
                List.of(
                        "AI compute demand is driving a multi-year upgrade cycle in accelerators and supporting silicon",
                        "High-performance networking and memory demand benefit adjacent suppliers",
                        "Leading-edge process scarcity can support pricing and utilization for top assets"
                ),
                List.of(
                        "Datacenter product ramps",
                        "Foundry utilization updates",
                        "Lead-time normalization or renewed shortages in key nodes"
                ),
                List.of(
                        "Inventory corrections can hit even strong end markets",
                        "Customer concentration can magnify earnings volatility",
                        "Export controls and geopolitical tension can alter the demand map quickly"
                ),
                List.of(
                        "Bookings and backlog",
                        "Datacenter mix",
                        "Gross margin trajectory",
                        "Channel inventory and utilization rates"
                ),
                List.of("NVIDIA", "AMD", "Broadcom", "TSMC", "Micron", "ASML"),
                List.of(
                        "NVIDIA for leading accelerator economics",
                        "Broadcom for networking and custom silicon leverage",
                        "TSMC for foundry scarcity and process leadership",
                        "ASML for indispensable equipment exposure",
                        "AMD as a strong but more competitive second source"
                ),
                List.of(
                        "Is current demand a one-time digestion phase or a sustained platform shift?",
                        "Where is the next bottleneck: packaging, memory, networking, or foundry capacity?",
                        "Which companies have durable pricing power versus temporary scarcity economics?"
                ),
                "The sector can remain fundamentally strong even while valuations compress on digestion fears.",
                "The view would weaken if datacenter demand normalizes faster than expected, if custom silicon compresses incumbent pricing, or if geopolitical restrictions hit end demand harder than expected."
        ));

        sectors.put("cybersecurity", new SectorBrief(
                "cybersecurity",
                "Cybersecurity",
                "Focus on platform consolidation, identity, endpoint, cloud workload security, and data protection.",
                "Prefer scaled platforms that can win wallet share through consolidation rather than narrower point solutions with weaker pricing power.",
                "Value capture usually accrues to vendors that become strategic control points across multiple security domains and can expand spend per customer.",
                List.of(
                        "Threat volume keeps rising, making cybersecurity harder to cut than most IT budgets",
                        "Platform consolidation can favor companies with broader product bundles and better telemetry",
                        "Cloud migration keeps creating new security spend categories"
                ),
                List.of(
                        "Large-breach headlines",
                        "Federal security mandates",
                        "Enterprise standardization around fewer vendors"
                ),
                List.of(
                        "Pricing pressure can appear if consolidation benefits only the largest platforms",
                        "Sales cycles may lengthen in cautious enterprise budget environments",
                        "High expectations can punish even decent quarters"
                ),
                List.of(
                        "Net retention",
                        "Large-customer growth",
                        "Free-cash-flow margin",
                        "Platform adoption across modules"
                ),
                List.of("CrowdStrike", "Palo Alto Networks", "Zscaler", "Okta"),
                List.of(
                        "Palo Alto Networks for broad-platform consolidation",
                        "CrowdStrike for strong endpoint and adjacent module expansion",
                        "Zscaler for cloud-security specialization with execution sensitivity"
                ),
                List.of(
                        "Is the winner taking more budget share per customer?",
                        "Are customers adding modules or simply replacing legacy point tools?",
                        "Which businesses still have pricing power in slower IT budget periods?"
                ),
                "This sector tends to reward execution consistency and punish even minor growth deceleration.",
                "The view would change if platform consolidation stalls, retention weakens, or customers push harder for price concessions."
        ));

        sectors.put("cloud software", new SectorBrief(
                "cloud software",
                "Cloud Software",
                "Break the space into system-of-record platforms, workflow software, developer tools, and AI-enabled application suites.",
                "Favor companies with sticky workflows, strong net retention, and evidence that AI features are expanding revenue rather than just supporting the story.",
                "The best value capture generally goes to platforms that already own the workflow and can layer AI into an existing distribution advantage.",
                List.of(
                        "Recurring revenue models can compound if net retention stays healthy",
                        "AI features can lift expansion revenue and reduce churn when they solve a real workflow problem",
                        "Long-duration margin expansion can matter as much as top-line growth"
                ),
                List.of(
                        "Seat expansion trends",
                        "Pricing or packaging changes around AI features",
                        "Commentary on budget normalization after optimization cycles"
                ),
                List.of(
                        "Customers may resist paying for AI features that do not change workflow outcomes",
                        "Valuations can be sensitive to even small changes in forward growth",
                        "Competition rises quickly when software categories are crowded"
                ),
                List.of(
                        "Net revenue retention",
                        "Remaining performance obligations",
                        "Sales efficiency",
                        "Operating margin expansion"
                ),
                List.of("Microsoft", "Salesforce", "ServiceNow", "Snowflake", "Datadog"),
                List.of(
                        "Microsoft for distribution and pricing leverage",
                        "ServiceNow for workflow depth and monetization discipline",
                        "Salesforce if AI meaningfully improves expansion and seat economics",
                        "Datadog for observability and developer workflow leverage"
                ),
                List.of(
                        "Which products are becoming more essential versus more replaceable?",
                        "Are AI features creating higher spending or just defending existing seats?",
                        "Is growth durable enough to justify the multiple?"
                ),
                "The best setups often appear when optimization fears fade before valuation fully re-rates.",
                "The view would weaken if AI features fail to convert into paid adoption, if retention trends soften, or if multiple compression outpaces earnings durability."
        ));

        sectors.put("healthcare", new SectorBrief(
                "healthcare",
                "Healthcare",
                "Separate payers, providers, tools, biotech, medtech, and healthcare IT before drawing conclusions about the whole sector.",
                "Prefer healthcare names where technology improves workflow efficiency or procedure economics without relying on a highly binary scientific outcome.",
                "Value capture is often strongest where innovation is paired with reimbursement clarity, installed-base advantages, or recurring workflow importance.",
                List.of(
                        "An aging population and rising care complexity support long-term demand",
                        "Digitization and AI-assisted diagnostics can improve workflow efficiency",
                        "Innovation cycles in tools and devices can create durable competitive moats"
                ),
                List.of(
                        "FDA decisions",
                        "Reimbursement changes",
                        "Procedure-volume normalization and care-site shifts"
                ),
                List.of(
                        "Policy risk can overwhelm company-specific execution",
                        "Clinical setbacks and reimbursement pressure can change the story abruptly",
                        "Some subsectors are defensive while others are highly speculative"
                ),
                List.of(
                        "Procedure growth",
                        "Reimbursement trends",
                        "Trial milestones or approval timelines",
                        "Gross margin stability"
                ),
                List.of("UnitedHealth", "Intuitive Surgical", "DexCom", "Veeva"),
                List.of(
                        "Intuitive Surgical for procedure ecosystem strength",
                        "DexCom for category leadership and recurring sensor demand",
                        "Veeva for healthcare software workflow durability"
                ),
                List.of(
                        "Is the demand driver demographic, policy-driven, or innovation-led?",
                        "Which businesses have reimbursement resilience?",
                        "Where can AI improve productivity without raising adoption friction?"
                ),
                "Healthcare can offer both defense and growth, but the subsector split matters more than the headline sector call.",
                "The view would change if reimbursement deteriorates, procedure growth slows, or policy risk overwhelms the underlying innovation cycle."
        ));

        sectors.put("energy", new SectorBrief(
                "energy",
                "Energy",
                "Separate producers, services, midstream, refiners, utilities, and clean-energy infrastructure because the drivers differ sharply.",
                "Prefer balance-sheet strength and disciplined capital return over pure commodity beta unless the cycle is clearly turning up.",
                "Value capture tends to be best where capital discipline and asset quality allow free cash flow to remain strong even if commodity prices cool.",
                List.of(
                        "Supply discipline can support commodity pricing",
                        "Grid investment and power demand growth can benefit infrastructure names",
                        "Energy security themes can prolong capital spending in key areas"
                ),
                List.of(
                        "Commodity inventory reports",
                        "OPEC and policy decisions",
                        "Power-demand and electrification commentary"
                ),
                List.of(
                        "Commodity sensitivity can overpower company execution",
                        "Political and regulatory changes can reshape the capital cycle",
                        "Balance-sheet leverage matters more when prices roll over"
                ),
                List.of(
                        "Realized pricing",
                        "Free cash flow",
                        "Capital spending discipline",
                        "Power-demand growth and rate-base trends"
                ),
                List.of("Exxon Mobil", "Chevron", "NextEra Energy", "Schlumberger"),
                List.of(
                        "Exxon Mobil for scale and balance-sheet resilience",
                        "Chevron for disciplined capital return",
                        "NextEra Energy for infrastructure and power-demand exposure",
                        "Schlumberger for service leverage if capex broadens"
                ),
                List.of(
                        "Is the thesis volume-driven, price-driven, or infrastructure-driven?",
                        "How much downside protection comes from capital discipline?",
                        "Which companies can fund growth without leaning on bullish commodity assumptions?"
                ),
                "Energy setups often improve when expectations are low and balance-sheet quality is high.",
                "The view would weaken if supply discipline breaks, demand expectations deteriorate, or leverage rises into a softer commodity backdrop."
        ));

        sectors.put("financials", new SectorBrief(
                "financials",
                "Financials",
                "Break the sector into banks, payment networks, exchanges, insurers, asset managers, and fintech platforms.",
                "Prefer fee-driven franchises and the strongest balance sheets when the rate and credit outlook is uncertain.",
                "Value capture is usually cleaner in high-return networks, exchanges, and elite banks than in lower-quality spread businesses exposed to credit stress.",
                List.of(
                        "Rate cycles can expand or compress earnings depending on funding structures",
                        "Payments and market-infrastructure businesses often have strong structural volume growth",
                        "Digitization and automation can support efficiency gains"
                ),
                List.of(
                        "Fed commentary",
                        "Credit-quality updates",
                        "Consumer spending and payments volume trends"
                ),
                List.of(
                        "Credit deterioration can emerge with a lag",
                        "Regulatory changes can alter returns on capital",
                        "Fintech competition can pressure fee pools"
                ),
                List.of(
                        "Net interest margin",
                        "Credit losses",
                        "Payment volume",
                        "Capital return and reserve levels"
                ),
                List.of("JPMorgan", "Visa", "Mastercard", "BlackRock", "PayPal"),
                List.of(
                        "Visa for network economics and durable fee growth",
                        "Mastercard for similar payment-network quality",
                        "JPMorgan for scale, balance-sheet strength, and diversified earnings",
                        "BlackRock for asset-gathering and platform exposure"
                ),
                List.of(
                        "Where are returns driven by spread income versus fee income?",
                        "How exposed is the business to credit stress or consumer weakness?",
                        "Which franchises have durable moats independent of the rate cycle?"
                ),
                "The best financials analysis comes from understanding the earnings engine, not treating the sector as a monolith.",
                "The view would change if credit costs rise sharply, consumer spending weakens materially, or regulatory pressure reduces capital return and profitability."
        ));

        sectors.put("industrials", new SectorBrief(
                "industrials",
                "Industrials",
                "Look across automation, aerospace, logistics, machinery, and electrification suppliers rather than using one blanket industrial view.",
                "The best exposure is usually in automation, aerospace aftermarket, and electrification suppliers with sticky installed bases and pricing power.",
                "Value capture often sits with the companies that own mission-critical equipment, software, or aftermarket relationships rather than the most cyclical volume players.",
                List.of(
                        "Reshoring, automation, and infrastructure upgrades can drive a multi-year order cycle",
                        "Aftermarket revenue often adds resilience and margin support",
                        "Operational discipline can create meaningful earnings leverage in recovering cycles"
                ),
                List.of(
                        "Order growth and backlog updates",
                        "PMI trends",
                        "Government infrastructure and defense spending"
                ),
                List.of(
                        "Backlogs can hide weakening new demand for a while",
                        "Input costs and labor constraints can pressure margins",
                        "Cyclical end markets can reverse faster than reported revenue suggests"
                ),
                List.of(
                        "Book-to-bill",
                        "Backlog quality",
                        "Aftermarket mix",
                        "Incremental margin performance"
                ),
                List.of("Honeywell", "Deere", "Rockwell Automation", "Caterpillar"),
                List.of(
                        "Rockwell Automation for automation and software-linked productivity spend",
                        "Honeywell for diversified automation and aerospace exposure",
                        "Deere for precision-agriculture leverage",
                        "Caterpillar for high-quality cycle exposure with strong aftermarket economics"
                ),
                List.of(
                        "How much of demand is cyclical restocking versus a structural capex trend?",
                        "Which companies can convert backlog into cash efficiently?",
                        "Where is automation creating real productivity value for customers?"
                ),
                "Industrials often reward investors who distinguish durable order books from peak-cycle optimism.",
                "The view would weaken if backlogs stop converting, industrial demand proves more cyclical than expected, or margins roll over despite still-healthy reported revenue."
        ));

        sectors.put("consumer internet", new SectorBrief(
                "consumer internet",
                "Consumer Internet",
                "Separate advertising platforms, marketplaces, subscriptions, and commerce enablement because monetization models differ materially.",
                "Prefer platforms with durable engagement, strong ad or commerce monetization, and enough scale to absorb product and policy shifts.",
                "Value capture is strongest where user attention, advertiser demand, and recommendation quality reinforce each other.",
                List.of(
                        "Digital time spent and commerce migration remain long-term demand drivers",
                        "Platforms with strong data and engagement can improve ad efficiency",
                        "AI can enhance discovery, recommendations, and conversion"
                ),
                List.of(
                        "Ad spending trends",
                        "Consumer confidence updates",
                        "Product changes that affect engagement or monetization"
                ),
                List.of(
                        "Advertising exposure makes revenue sensitive to macro swings",
                        "Platform changes can trigger sudden user or creator backlash",
                        "Competition for attention remains intense"
                ),
                List.of(
                        "Engagement trends",
                        "Average revenue per user",
                        "Ad pricing and volume",
                        "Commerce take rate"
                ),
                List.of("Meta", "Alphabet", "Amazon", "Spotify", "Pinterest"),
                List.of(
                        "Meta for ad monetization and AI-enhanced engagement",
                        "Alphabet for search and digital-ad infrastructure",
                        "Amazon for commerce plus ad monetization",
                        "Spotify as a more selective platform case tied to engagement and pricing"
                ),
                List.of(
                        "Is monetization improving because engagement is better or because pricing is temporarily strong?",
                        "What user cohorts matter most for the next leg of growth?",
                        "Can AI improve conversion without degrading the user experience?"
                ),
                "Narrative swings are common here, so separating platform strength from ad-cycle noise matters.",
                "The view would change if engagement weakens, ad pricing softens materially, or platform changes reduce monetization efficiency."
        ));

        sectors.put("defense", new SectorBrief(
                "defense",
                "Defense",
                "Map the sector across primes, sensors, software, autonomy, and mission-support vendors.",
                "Prefer businesses with strong backlog visibility and growing exposure to software, autonomy, and mission-critical systems.",
                "Value capture is improving in areas where modern software and autonomy budgets are rising faster than legacy platform spending.",
                List.of(
                        "Geopolitical tension can extend modernization cycles",
                        "Software, drones, and autonomy are increasing their share of defense spend",
                        "Long contract durations can create revenue visibility when execution is solid"
                ),
                List.of(
                        "Budget proposals",
                        "Program awards",
                        "Production-rate increases and export approvals"
                ),
                List.of(
                        "Procurement timing can shift revenue recognition materially",
                        "Program concentration adds binary risk",
                        "Political turnover can reshape spending priorities"
                ),
                List.of(
                        "Backlog",
                        "Book-to-bill",
                        "Program margin performance",
                        "Budget and award timing"
                ),
                List.of("Lockheed Martin", "Northrop Grumman", "RTX", "Palantir"),
                List.of(
                        "Palantir for software-defined defense exposure",
                        "Lockheed Martin for scale and backlog visibility",
                        "Northrop Grumman for strategic-program leverage",
                        "RTX for broad systems exposure with execution sensitivity"
                ),
                List.of(
                        "Is growth tied to repeatable software revenue or one-time program wins?",
                        "How dependent is the thesis on a small number of contracts?",
                        "Which companies benefit most from autonomy and software-defined defense spending?"
                ),
                "Defense often looks steady from a distance, but contract timing and program mix drive the real variability.",
                "The view would weaken if modernization budgets flatten, key awards slip, or program concentration creates execution surprises."
        ));

        return sectors;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.US).trim();
    }
}
