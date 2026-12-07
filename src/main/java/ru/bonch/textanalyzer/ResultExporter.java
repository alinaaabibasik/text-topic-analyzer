package ru.bonch.textanalyzer;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Формирует текстовый отчёт, CSV и диаграмму PNG из одного результата. */
public class ResultExporter {
    private static final Logger LOG = LogManager.getLogger(ResultExporter.class);

    /** Создаёт экспортёр. */
    public ResultExporter() {
    }

    /**
     * Строит сводку по темам и список найденных терминов; полные счётчики остаются в CSV.
     * @param result результат анализа
     * @return отчёт для окна и TXT-файла
     */
    public String toText(AnalysisResult result) {
        StringBuilder text = new StringBuilder();
        appendHeader(text, result);
        appendTopicSummary(text, result);
        appendFoundTerms(text, result);
        return text.toString();
    }

    /** Добавляет заключение, параметры и число проверенных записей. */
    private void appendHeader(StringBuilder text, AnalysisResult result) {
        text.append("Результат: ").append(result.getConclusion()).append('\n');
        text.append("Файл: ").append(result.getSource().getFileName()).append('\n');
        text.append("Слов и чисел: ").append(result.getTotalWords()).append('\n');
        text.append("Словоформы: ").append(result.isUseVariants() ? "включены" : "выключены").append('\n');
        text.append("Внешний словарь: ").append(result.getDictionary() == null ? "не выбран" : result.getDictionary()).append('\n');
        text.append("Проверено терминов: ").append(result.getCheckedTermCount())
                .append("; найдено разных записей: ").append(result.getFoundTermCount()).append("\n\n");
    }

    /** Добавляет все темы по убыванию покрытия, включая нулевые. */
    private void appendTopicSummary(StringBuilder text, AnalysisResult result) {
        text.append("СВОДКА ПО ТЕМАМ\n");
        for (TopicResult topic : result.getRankedTopics()) {
            text.append(String.format(Locale.ROOT,
                    "%s: покрытие %.2f %% (%d/%d слов) | найдено %d, учтено %d%n",
                    topic.getTopic(), topic.getPercent(), topic.getCoveredWords(),
                    result.getTotalWords(), topic.getTotalHits(), topic.getCountedHits()));
        }
    }

    /** Добавляет только найденные термины; полный набор сохраняется в CSV. */
    private void appendFoundTerms(StringBuilder text, AnalysisResult result) {
        text.append("\nНАЙДЕННЫЕ ТЕРМИНЫ\n");
        if (result.getFoundTermCount() == 0) {
            text.append("Совпадений со словарём нет.\n");
        }
        for (TopicResult topic : result.getRankedTopics()) {
            if (topic.getFoundTermCount() > 0) {
                text.append(topic.getTopic()).append(':').append('\n');
                Map<String, Integer> counted = topic.getCountedCounts();
                topic.getMatchedTerms().forEach(entry -> text.append("  ")
                        .append(entry.getKey()).append(" — ").append(entry.getValue()).append(" найдено; ")
                        .append(counted.get(entry.getKey())).append(" учтено\n"));
                text.append('\n');
            }
        }
    }

    /** Краткая справка о расчёте для отдельного окна. */
    public static String explanation() {
        return "Покрытие — процент слов текста, относящихся к теме. Это не вероятность.\n"
                + "Найдено — все совпадения; учтено — непересекающиеся длиннейшие совпадения.\n"
                + "Поиск идёт слева направо. Общий термин учитывается в каждой подходящей теме.\n"
                + "Побеждает тема с максимальным покрытием.\n"
                + "Полные счётчики, включая нули, доступны в CSV.";
    }

    /**
     * Сохраняет TXT в UTF-8.
     * @param result результат анализа
     * @param output конечный путь
     * @throws IOException при ошибке записи или попытке затереть вход
     */
    public void saveText(AnalysisResult result, Path output) throws IOException {
        checkOutput(result, output);
        writeTextFile(output, toText(result));
        LOG.info("Сохранён TXT: {}", output);
    }

    /**
     * Сохраняет CSV с разделителем ; и UTF-8 BOM для табличных редакторов.
     * @param result результат анализа
     * @param output конечный путь
     * @throws IOException при ошибке записи или попытке затереть вход
     */
    public void saveCsv(AnalysisResult result, Path output) throws IOException {
        checkOutput(result, output);
        StringBuilder csv = new StringBuilder("\uFEFFТема;Термин;Найдено;Учтено;Покрытые слова темы;Всего слов;Покрытие темы, %\n");
        for (TopicResult topic : result.getTopics()) {
            Map<String, Integer> counted = topic.getCountedCounts();
            for (Map.Entry<String, Integer> entry : topic.getCounts().entrySet()) {
                csv.append(quote(topic.getTopic())).append(';').append(quote(entry.getKey())).append(';')
                        .append(entry.getValue()).append(';').append(counted.get(entry.getKey())).append(';')
                        .append(topic.getCoveredWords()).append(';')
                        .append(result.getTotalWords()).append(';')
                        .append(String.format(Locale.ROOT, "%.2f", topic.getPercent())).append('\n');
            }
        }
        writeTextFile(output, csv.toString());
        LOG.info("Сохранён CSV: {}", output);
    }

    /**
     * Экранирует текстовую ячейку CSV.
     * @param value значение
     * @return значение в кавычках с удвоением внутренних кавычек
     */
    private String quote(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    /**
     * Рисует диаграмму в отдельное изображение; окно не требуется.
     * @param result результат анализа
     * @param output конечный путь
     * @throws IOException при ошибке записи или попытке затереть вход
     */
    public void saveChart(AnalysisResult result, Path output) throws IOException {
        checkOutput(result, output);
        Path temporary = createTemporary(output);
        try {
            if (!ImageIO.write(renderChart(result), "png", temporary.toFile())) {
                throw new IOException("Не найден модуль записи PNG");
            }
            commitOutput(temporary, output);
        } finally {
            deleteTemporary(temporary);
        }
        LOG.info("Сохранён PNG: {}", output);
    }

    /** Рисует готовую статистику без создания видимого окна. */
    private BufferedImage renderChart(AnalysisResult result) {
        BarChartPanel chart = new BarChartPanel();
        chart.setResult(result);
        chart.setSize(1050, chart.getPreferredSize().height);
        BufferedImage image = new BufferedImage(chart.getWidth(), chart.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            chart.paint(graphics);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    /** Записывает UTF-8 во временный файл перед заменой конечного файла. */
    private void writeTextFile(Path output, String text) throws IOException {
        Path temporary = createTemporary(output);
        try {
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            commitOutput(temporary, output);
        } finally {
            deleteTemporary(temporary);
        }
    }

    /** Удаляет временный файл; невозможность очистки записывается в журнал. */
    private void deleteTemporary(Path temporary) {
        try {
            Files.deleteIfExists(temporary);
        } catch (IOException exception) {
            LOG.warn("Не удалось удалить временный файл: {}", temporary, exception);
        }
    }

    /** Создаёт временный файл в той же папке; ошибки доступа передаются вызывающему коду. */
    private Path createTemporary(Path output) throws IOException {
        Path parent = output.toAbsolutePath().normalize().getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            throw new IOException("Папка для сохранения не найдена: " + parent);
        }
        return Files.createTempFile(parent, ".text-topic-", ".tmp");
    }

    /** Заменяет конечный файл после полной записи; при недоступности атомарного перемещения использует обычное. */
    private void commitOutput(Path temporary, Path output) throws IOException {
        try {
            Files.move(temporary, output, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, output, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Защищает исходный документ и внешний словарь, в том числе через ссылки.
     * @param result результат с входными путями
     * @param output проверяемый путь
     * @throws IOException если выход совпадает с одним из входов
     */
    public void checkOutput(AnalysisResult result, Path output) throws IOException {
        if (result == null || output == null) {
            throw new IOException("Для сохранения нужны результат анализа и выходной путь");
        }
        if (Files.isDirectory(output)) {
            throw new IOException("Вместо выходного файла выбрана папка: " + output);
        }
        Path target = output.toAbsolutePath().normalize();
        Path[] inputs = {result.getSource(), result.getDictionary()};
        for (Path input : inputs) {
            if (input != null && (target.equals(input)
                    || Files.exists(target) && Files.exists(input) && Files.isSameFile(target, input))) {
                throw new IOException("Нельзя перезаписывать исходный документ или внешний словарь");
            }
        }
    }
}
