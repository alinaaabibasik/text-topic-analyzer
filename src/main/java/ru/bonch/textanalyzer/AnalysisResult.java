package ru.bonch.textanalyzer;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

/** Неизменяемый результат одного завершённого анализа. */
public class AnalysisResult {
    private final Path source;
    private final Path dictionary;
    private final int totalWords;
    private final boolean useVariants;
    private final List<TopicResult> topics;

    /**
     * Создаёт результат и запоминает входные пути для защиты при экспорте.
     * @param source исходный документ
     * @param dictionary внешний словарь или null
     * @param totalWords количество слов и чисел
     * @param useVariants включён ли поиск словоформ
     * @param topics статистика тематик
     */
    public AnalysisResult(Path source, Path dictionary, int totalWords,
                          boolean useVariants, List<TopicResult> topics) {
        this.source = source.toAbsolutePath().normalize();
        this.dictionary = dictionary == null ? null : dictionary.toAbsolutePath().normalize();
        this.totalWords = totalWords;
        this.useVariants = useVariants;
        this.topics = List.copyOf(topics);
    }

    /** @return путь исходного документа */
    public Path getSource() {
        return source;
    }

    /** @return путь внешнего словаря или null */
    public Path getDictionary() {
        return dictionary;
    }

    /** @return число слов и чисел */
    public int getTotalWords() {
        return totalWords;
    }

    /** @return состояние режима поиска словоформ */
    public boolean isUseVariants() {
        return useVariants;
    }

    /** @return неизменяемый список статистики тематик */
    public List<TopicResult> getTopics() {
        return topics;
    }

    /** @return победившая тема, несколько лидеров при равенстве или отсутствие совпадений */
    public String getConclusion() {
        int maximum = topics.stream().mapToInt(TopicResult::getCoveredWords).max().orElse(0);
        if (maximum == 0) {
            return "Тематика не определена: нет учтённых совпадений";
        }
        List<String> leaders = topics.stream()
                .filter(topic -> topic.getCoveredWords() == maximum)
                .map(TopicResult::getTopic).toList();
        return leaders.size() == 1 ? leaders.get(0)
                : "Несколько лидеров: " + String.join(", ", leaders);
    }

    /** @return темы по убыванию покрытия; равные темы сохраняют исходный порядок */
    public List<TopicResult> getRankedTopics() {
        return topics.stream()
                .sorted(Comparator.comparingInt(TopicResult::getCoveredWords).reversed()).toList();
    }

    /** @return число проверенных записей словаря во всех темах */
    public int getCheckedTermCount() {
        return topics.stream().mapToInt(topic -> topic.getCounts().size()).sum();
    }

    /** @return число найденных записей во всех темах; общий термин считается для каждой темы */
    public long getFoundTermCount() {
        return topics.stream().mapToLong(TopicResult::getFoundTermCount).sum();
    }

}
