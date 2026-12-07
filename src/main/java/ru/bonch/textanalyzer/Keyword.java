package ru.bonch.textanalyzer;

import java.util.ArrayList;
import java.util.List;

/** Один термин словаря с основной записью и явно указанными словоформами. */
public class Keyword {
    private final String topic;
    private final String label;
    private final List<List<String>> variants = new ArrayList<>();

    /**
     * Создаёт термин. Основная запись также добавляется в варианты поиска.
     * @param topic тематика
     * @param label основная запись термина
     * @param extraVariants словоформы, разделённые символом |
     */
    public Keyword(String topic, String label, String extraVariants) {
        String normalizedTopic = TextNormalizer.normalize(topic).trim().replaceAll("\\s+", " ");
        if (normalizedTopic.isEmpty() || !normalizedTopic.matches("[\\p{L}\\p{N} ]+")) {
            throw new IllegalArgumentException("Название темы должно содержать буквы, цифры и пробелы");
        }
        this.topic = Character.toUpperCase(normalizedTopic.charAt(0)) + normalizedTopic.substring(1);
        this.label = TextNormalizer.normalize(label).trim().replaceAll("\\s+", " ");
        addVariant(this.label);
        for (String variant : extraVariants.split("\\|", -1)) {
            if (!variant.isBlank()) {
                addVariant(variant);
            }
        }
    }

    /**
     * Проверяет и добавляет вариант, исключая дубли после нормализации.
     * @param variant слово или выражение из букв, цифр и пробелов
     */
    private void addVariant(String variant) {
        List<String> words = TextNormalizer.tokenize(variant);
        if (words.isEmpty()) {
            throw new IllegalArgumentException("Пустой термин словаря");
        }
        for (String word : words) {
            if (!TextNormalizer.isWord(word)) {
                throw new IllegalArgumentException("В терминах допустимы буквы, цифры и пробелы: " + variant);
            }
        }
        if (!variants.contains(words)) {
            variants.add(List.copyOf(words));
        }
    }

    /** @return название тематики */
    public String getTopic() {
        return topic;
    }

    /** @return основная запись термина */
    public String getLabel() {
        return label;
    }

    /** @return неизменяемый список вариантов; основная запись всегда первая */
    public List<List<String>> getVariants() {
        return List.copyOf(variants);
    }
}
