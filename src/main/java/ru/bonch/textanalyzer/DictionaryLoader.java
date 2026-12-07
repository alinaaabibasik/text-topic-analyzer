package ru.bonch.textanalyzer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Загружает встроенный словарь и необязательное дополнение в UTF-8. */
public class DictionaryLoader {
    /** Создаёт загрузчик словаря. */
    public DictionaryLoader() {
    }

    /**
     * Объединяет встроенные термины с внешними; одинаковые ключи объединяют словоформы.
     * @param external внешний CSV-файл или null
     * @return термины в порядке чтения
     * @throws IOException при ошибке чтения или неверной строке словаря
     */
    public List<Keyword> load(Path external) throws IOException {
        Map<String, Keyword> entries = new LinkedHashMap<>();
        try (InputStream input = getClass().getResourceAsStream("/dictionary.csv")) {
            if (input == null) {
                throw new IOException("Встроенный словарь не найден в JAR");
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8))) {
                readEntries(reader, entries);
            }
        }
        if (external != null) {
            loadExternal(external, entries);
        }
        return new ArrayList<>(entries.values());
    }

    /** Проверяет внешний файл и даёт понятное сообщение при неверной кодировке. */
    private void loadExternal(Path external, Map<String, Keyword> entries) throws IOException {
        if (!Files.isRegularFile(external) || Files.size(external) > 1_000_000) {
            throw new IOException("Внешний словарь должен быть файлом размером не более 1 МБ");
        }
        try (BufferedReader reader = Files.newBufferedReader(external, StandardCharsets.UTF_8)) {
            readEntries(reader, entries);
        } catch (CharacterCodingException exception) {
            throw new IOException("Внешний словарь должен быть сохранён в кодировке UTF-8", exception);
        }
    }

    /**
     * Читает формат тема;термин;вариант1|вариант2 и проверяет номера строк.
     * @param reader источник строк
     * @param entries таблица терминов
     * @throws IOException если строка некорректна
     */
    void readEntries(BufferedReader reader, Map<String, Keyword> entries) throws IOException {
        String line;
        int lineNumber = 0;
        while ((line = reader.readLine()) != null) {
            lineNumber++;
            line = line.replace("\uFEFF", "").trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            readEntry(line, lineNumber, entries);
        }
    }

    /** Проверяет одну строку и добавляет запись либо объединяет словоформы. */
    private void readEntry(String line, int lineNumber, Map<String, Keyword> entries) throws IOException {
        String[] parts = line.split(";", -1);
        if (parts.length != 3 || parts[0].isBlank() || parts[1].isBlank()) {
            throw new IOException("Словарь, строка " + lineNumber + ": нужно тема;термин;варианты");
        }
        try {
            Keyword keyword = new Keyword(parts[0], parts[1], parts[2]);
            String key = TextNormalizer.normalize(keyword.getTopic()) + ";" + keyword.getLabel();
            entries.merge(key, keyword, this::mergeVariants);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Словарь, строка " + lineNumber + ": " + exception.getMessage(), exception);
        }
    }
    /** Объединяет варианты одного термина; Keyword удаляет дубли при создании. */
    private Keyword mergeVariants(Keyword existing, Keyword added) {
        List<String> variants = new ArrayList<>();
        existing.getVariants().forEach(words -> variants.add(String.join(" ", words)));
        added.getVariants().forEach(words -> variants.add(String.join(" ", words)));
        return new Keyword(existing.getTopic(), existing.getLabel(), String.join("|", variants));
    }
}
