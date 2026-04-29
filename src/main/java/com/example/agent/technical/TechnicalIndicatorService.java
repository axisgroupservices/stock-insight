package com.example.agent.technical;

import com.example.agent.technical.model.DailyPriceBar;
import com.example.agent.technical.model.TechnicalIndicators;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class TechnicalIndicatorService {

    public TechnicalIndicators calculate(String symbol, List<DailyPriceBar> bars) {
        List<DailyPriceBar> sorted = bars == null ? List.of() : bars.stream()
                .sorted(Comparator.comparing(DailyPriceBar::date))
                .toList();
        if (sorted.size() < 35) {
            return empty(symbol);
        }

        List<Double> closes = sorted.stream().map(DailyPriceBar::close).toList();
        List<Long> volumes = sorted.stream().map(DailyPriceBar::volume).toList();
        double latestClose = closes.get(closes.size() - 1);
        double rsi = rsi(closes, 14);
        MacdValues macd = macd(closes);
        double sma20 = sma(closes, 20);
        double sma50 = sma(closes, 50);
        double ema20 = ema(closes, 20).get(closes.size() - 1);
        double avgVolume20d = averageLong(volumes, 20);
        double latestVolume = volumes.get(volumes.size() - 1);
        double volumeRatio = avgVolume20d > 0 ? latestVolume / avgVolume20d : 0.0;
        double drawdown = drawdownFromHigh(closes);
        double volatility = annualizedVolatility(closes, 20);
        double gapRisk = maxGap(sorted, 20);
        double score = technicalScore(latestClose, rsi, macd, sma20, sma50, ema20, volumeRatio, drawdown, volatility, gapRisk);
        String trendLabel = trendLabel(latestClose, macd, sma20, sma50, ema20);

        return new TechnicalIndicators(
                symbol,
                latestClose,
                rsi,
                macd.macd(),
                macd.signal(),
                macd.histogram(),
                sma20,
                sma50,
                ema20,
                avgVolume20d,
                volumeRatio,
                drawdown,
                volatility,
                gapRisk,
                trendLabel,
                score
        );
    }

    private static TechnicalIndicators empty(String symbol) {
        return new TechnicalIndicators(symbol, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, "insufficient-data", 0.0);
    }

    private static double rsi(List<Double> closes, int period) {
        if (closes.size() <= period) {
            return 0.0;
        }
        double gain = 0.0;
        double loss = 0.0;
        for (int i = closes.size() - period; i < closes.size(); i++) {
            double change = closes.get(i) - closes.get(i - 1);
            if (change >= 0) {
                gain += change;
            } else {
                loss -= change;
            }
        }
        if (loss == 0.0) {
            return 100.0;
        }
        double rs = (gain / period) / (loss / period);
        return 100.0 - (100.0 / (1.0 + rs));
    }

    private static MacdValues macd(List<Double> closes) {
        List<Double> ema12 = ema(closes, 12);
        List<Double> ema26 = ema(closes, 26);
        List<Double> macdLine = new ArrayList<>();
        for (int i = 0; i < closes.size(); i++) {
            macdLine.add(ema12.get(i) - ema26.get(i));
        }
        List<Double> signal = ema(macdLine, 9);
        double macd = macdLine.get(macdLine.size() - 1);
        double signalValue = signal.get(signal.size() - 1);
        return new MacdValues(macd, signalValue, macd - signalValue);
    }

    private static List<Double> ema(List<Double> values, int period) {
        List<Double> result = new ArrayList<>();
        if (values.isEmpty()) {
            return result;
        }
        double multiplier = 2.0 / (period + 1.0);
        double current = values.get(0);
        result.add(current);
        for (int i = 1; i < values.size(); i++) {
            current = (values.get(i) - current) * multiplier + current;
            result.add(current);
        }
        return result;
    }

    private static double sma(List<Double> values, int period) {
        if (values.size() < period) {
            return 0.0;
        }
        double sum = 0.0;
        for (int i = values.size() - period; i < values.size(); i++) {
            sum += values.get(i);
        }
        return sum / period;
    }

    private static double averageLong(List<Long> values, int period) {
        if (values.isEmpty()) {
            return 0.0;
        }
        int start = Math.max(0, values.size() - period);
        double sum = 0.0;
        for (int i = start; i < values.size(); i++) {
            sum += values.get(i);
        }
        return sum / (values.size() - start);
    }

    private static double drawdownFromHigh(List<Double> closes) {
        double high = closes.stream().mapToDouble(Double::doubleValue).max().orElse(0.0);
        double latest = closes.get(closes.size() - 1);
        return high > 0 ? Math.max(0.0, (high - latest) / high) : 0.0;
    }

    private static double annualizedVolatility(List<Double> closes, int period) {
        if (closes.size() <= period) {
            return 0.0;
        }
        List<Double> returns = new ArrayList<>();
        int start = Math.max(1, closes.size() - period);
        for (int i = start; i < closes.size(); i++) {
            double prior = closes.get(i - 1);
            if (prior > 0) {
                returns.add((closes.get(i) - prior) / prior);
            }
        }
        if (returns.isEmpty()) {
            return 0.0;
        }
        double mean = returns.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        double variance = returns.stream().mapToDouble(value -> Math.pow(value - mean, 2)).sum() / returns.size();
        return Math.sqrt(variance) * Math.sqrt(252.0);
    }

    private static double maxGap(List<DailyPriceBar> bars, int period) {
        if (bars.size() <= 1) {
            return 0.0;
        }
        int start = Math.max(1, bars.size() - period);
        double max = 0.0;
        for (int i = start; i < bars.size(); i++) {
            double priorClose = bars.get(i - 1).close();
            if (priorClose > 0) {
                max = Math.max(max, Math.abs(bars.get(i).open() - priorClose) / priorClose);
            }
        }
        return max;
    }

    private static double technicalScore(
            double latestClose,
            double rsi,
            MacdValues macd,
            double sma20,
            double sma50,
            double ema20,
            double volumeRatio,
            double drawdown,
            double volatility,
            double gapRisk) {
        double score = 50.0;
        if (latestClose > sma20 && sma20 > 0) score += 10.0;
        if (latestClose > sma50 && sma50 > 0) score += 10.0;
        if (ema20 > sma20 && sma20 > 0) score += 5.0;
        if (macd.histogram() > 0) score += 10.0;
        if (rsi >= 40.0 && rsi <= 70.0) score += 10.0;
        if (rsi > 75.0) score -= 10.0;
        if (volumeRatio > 1.2) score += 5.0;
        score -= Math.min(20.0, drawdown * 40.0);
        score -= Math.min(15.0, volatility * 10.0);
        score -= Math.min(10.0, gapRisk * 40.0);
        return Math.max(0.0, Math.min(100.0, score));
    }

    private static String trendLabel(double latestClose, MacdValues macd, double sma20, double sma50, double ema20) {
        if (latestClose > sma20 && latestClose > sma50 && macd.histogram() > 0 && ema20 >= sma20) {
            return "bullish";
        }
        if (latestClose < sma20 && latestClose < sma50 && macd.histogram() < 0) {
            return "bearish";
        }
        return "mixed";
    }

    private record MacdValues(double macd, double signal, double histogram) {
    }
}
