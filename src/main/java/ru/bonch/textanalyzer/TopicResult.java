package ru.bonch.textanalyzer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

/** Счётчики терминов и доля слов текста, покрытых одной тематикой. */
public class TopicResult {
    private final String topic;
    private final Map<String, Integer> counts;
    private final Map<String, Integer> counted;
    private final int coveredWords;
    private final int totalWords;

    /**
     * Сохраняет статистику одной тематики.
     * @param topic тематика
     * @param counts число вхождений каждого термина, включая нули
     * @param counted число учтённых непересекающихся вхождений
     * @param coveredWords количество разных позиций слов, покрытых терминами
     * @param totalWords число слов во всём тексте
     */
    public TopicResult(String topic, Map<String, Integer> counts, Map<String, Integer> counted, int coveredWords, int totalWords) {
        this.topic = topic;
        this.counts = new LinkedHashMap<>(counts);
        this.counted = new LinkedHashMap<>(counted);
        this.coveredWords = coveredWords;
        this.totalWords = totalWords;
    }

    /** @return тематика */
    public String getTopic() {
        return topic;
    }

    /** @return копия таблицы вхождений */
    public Map<String, Integer> getCounts() {
        return new LinkedHashMap<>(counts);
    }

    /** @return копия таблицы учтённых вхождений */
    public Map<String, Integer> getCountedCounts() {
        return new LinkedHashMap<>(counted);
    }

    /** @return число вхождений, выбранных для оценки */
    public int getCountedHits() {
        return counted.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** @return число разных покрытых слов */
    public int getCoveredWords() {
        return coveredWords;
    }

    /** @return процент покрытия от 0 до 100; это не вероятность правильного ответа */
    public double getPercent() {
        return totalWords == 0 ? 0.0 : 100.0 * coveredWords / totalWords;
    }

    /** @return сумма вхождений отдельных терминов; пересекающиеся термины суммируются */
    public int getTotalHits() {
        return counts.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** @return число записей темы с положительным счётчиком */
    public long getFoundTermCount() {
        return counts.values().stream().filter(count -> count > 0).count();
    }

    /** @return найденные термины по убыванию частоты и имени; записи неизменяемы */
    public List<Map.Entry<String, Integer>> getMatchedTerms() {
        return counts.entrySet().stream()
                .filter(entry -> entry.getValue() > 0)
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(entry -> Map.entry(entry.getKey(), entry.getValue()))
                .toList();
    }

}
