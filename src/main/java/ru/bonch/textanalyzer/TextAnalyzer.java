package ru.bonch.textanalyzer;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ищет термины по индексу, считает покрытие по непересекающимся совпадениям. */
public class TextAnalyzer {
    /** Создаёт анализатор без изменяемого состояния. */
    public TextAnalyzer() {
    }

    /**
     * Анализирует уже прочитанный текст. Файлы и окна здесь не используются.
     * @param text исходный текст
     * @param keywords словарь терминов
     * @param source имя исходного файла для результата
     * @param dictionary путь внешнего словаря или null
     * @param useVariants учитывать ли дополнительные словоформы
     * @return статистика всех тематик
     */
    public AnalysisResult analyze(String text, List<Keyword> keywords, Path source,
                                  Path dictionary, boolean useVariants) {
        List<String> tokens = TextNormalizer.tokenize(text);
        int totalWords = (int) tokens.stream().filter(TextNormalizer::isWord).count();
        Map<String, TopicStatistics> statistics = createStatistics(keywords);
        Map<String, List<Keyword>> index = buildIndex(keywords, useVariants);
        scan(tokens, index, statistics, useVariants);
        List<TopicResult> results = statistics.entrySet().stream()
                .map(entry -> entry.getValue().toResult(entry.getKey(), totalWords)).toList();
        return new AnalysisResult(source, dictionary, totalWords, useVariants, results);
    }

    /** Создаёт нулевые счётчики для всех записей и тематик словаря. */
    private Map<String, TopicStatistics> createStatistics(List<Keyword> keywords) {
        Map<String, TopicStatistics> statistics = new LinkedHashMap<>();
        for (Keyword keyword : keywords) {
            statistics.computeIfAbsent(keyword.getTopic(), key -> new TopicStatistics())
                    .register(keyword.getLabel());
        }
        return statistics;
    }

    /** Сканирует все позиции, но учитывает только непересекающиеся интервалы. */
    private void scan(List<String> tokens, Map<String, List<Keyword>> index,
                      Map<String, TopicStatistics> statistics, boolean useVariants) {
        int nextFree = 0;
        for (int start = 0; start < tokens.size(); start++) {
            List<Keyword> candidates = index.getOrDefault(tokens.get(start), List.of());
            List<Match> matches = findMatches(candidates, tokens, start, useVariants);
            recordFound(matches, statistics);
            if (start >= nextFree && !matches.isEmpty()) {
                nextFree = start + recordLongest(matches, statistics);
            }
        }
    }

    /** Находит все термины на текущей позиции, по одному совпадению на термин. */
    private List<Match> findMatches(List<Keyword> candidates, List<String> tokens,
                                    int start, boolean useVariants) {
        List<Match> matches = new ArrayList<>();
        for (Keyword keyword : candidates) {
            int length = longestMatch(keyword, tokens, start, useVariants);
            if (length > 0) matches.add(new Match(keyword, length));
        }
        return matches;
    }

    /** Регистрирует также вложенные совпадения, не добавляя их в покрытие. */
    private void recordFound(List<Match> matches, Map<String, TopicStatistics> statistics) {
        for (Match match : matches) {
            Keyword keyword = match.keyword();
            statistics.get(keyword.getTopic()).found.merge(keyword.getLabel(), 1, Integer::sum);
        }
    }

    /** Выбирает длиннейший интервал, по одной метке каждой подходящей темы. */
    private int recordLongest(List<Match> matches, Map<String, TopicStatistics> statistics) {
        int length = matches.stream().mapToInt(Match::length).max().orElseThrow();
        Map<String, Keyword> winners = new LinkedHashMap<>();
        for (Match match : matches) {
            if (match.length() == length) {
                Keyword keyword = match.keyword();
                winners.merge(keyword.getTopic(), keyword, (left, right) ->
                        left.getLabel().compareTo(right.getLabel()) <= 0 ? left : right);
            }
        }
        winners.forEach((topic, keyword) -> statistics.get(topic).accept(keyword.getLabel(), length));
        return length;
    }

    /** Найденный термин и длина подходящего варианта в токенах. */
    private record Match(Keyword keyword, int length) { }

    /** Временные счётчики одной темы, принадлежащие одному запуску анализа. */
    private static final class TopicStatistics {
        private final Map<String, Integer> found = new LinkedHashMap<>();
        private final Map<String, Integer> counted = new LinkedHashMap<>();
        private int coveredWords;

        /** Добавляет запись словаря с нулевыми счётчиками. */
        private void register(String label) {
            found.put(label, 0);
            counted.put(label, 0);
        }

        /** Учитывает выбранный интервал: каждое его слово увеличивает покрытие на единицу. */
        private void accept(String label, int length) {
            counted.merge(label, 1, Integer::sum);
            coveredWords += length;
        }

        /** Преобразует временные счётчики в независимый результат темы. */
        private TopicResult toResult(String topic, int totalWords) {
            return new TopicResult(topic, found, counted, coveredWords, totalWords);
        }
    }

    /** Возвращает длину самого длинного подходящего варианта одного термина. */
    private int longestMatch(Keyword keyword, List<String> tokens, int start, boolean useVariants) {
        List<List<String>> variants = keyword.getVariants();
        int limit = useVariants ? variants.size() : 1;
        int longest = 0;
        for (int variant = 0; variant < limit; variant++) {
            List<String> words = variants.get(variant);
            if (matches(tokens, start, words)) {
                longest = Math.max(longest, words.size());
            }
        }
        return longest;
    }

    /**
     * Группирует термины по первому слову разрешённых вариантов.
     * Один термин включается в список кандидатов данного слова только один раз.
     * @param keywords термины всех тематик
     * @param useVariants учитывать ли дополнительные формы
     * @return индекс: первое слово — список возможных терминов
     */
    private Map<String, List<Keyword>> buildIndex(List<Keyword> keywords, boolean useVariants) {
        Map<String, List<Keyword>> index = new LinkedHashMap<>();
        for (Keyword keyword : keywords.stream().distinct().toList()) {
            List<List<String>> variants = keyword.getVariants();
            variants.stream()
                    .limit(useVariants ? variants.size() : 1)
                    .map(words -> words.get(0)).distinct()
                    .forEach(first -> index.computeIfAbsent(first, key -> new ArrayList<>()).add(keyword));
        }
        return index;
    }

    /**
     * Сравнивает последовательность целых токенов с одним вариантом термина.
     * @param tokens токены текста
     * @param start начальная позиция
     * @param words слова варианта термина
     * @return true при полном совпадении без пересечения пунктуации
     */
    private boolean matches(List<String> tokens, int start, List<String> words) {
        if (start + words.size() > tokens.size()) {
            return false;
        }
        for (int offset = 0; offset < words.size(); offset++) {
            if (!tokens.get(start + offset).equals(words.get(offset))) {
                return false;
            }
        }
        return true;
    }
}
