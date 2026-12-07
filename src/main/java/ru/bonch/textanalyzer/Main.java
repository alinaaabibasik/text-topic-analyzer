package ru.bonch.textanalyzer;

import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.SwingUtilities;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Точка входа: без аргументов открывает окно, с --cli выполняет консольный анализ. */
public final class Main {
    private static final Logger LOG = LogManager.getLogger(Main.class);
    private static final String HELP = """
            Окно: java -jar text-topic-analyzer.jar
            Консоль: java -jar text-topic-analyzer.jar --cli INPUT OUTPUT_DIR
                     [--dictionary FILE] [--encoding UTF-8|windows-1251] [--exact]
            Справка: java -jar text-topic-analyzer.jar --help
            """;

    /** Запрещает создание объекта точки входа. */
    private Main() {
    }

    /**
     * Запускает нужный режим. Ошибки консоли возвращают ненулевой код завершения.
     * @param args аргументы командной строки
     */
    public static void main(String[] args) {
        if (args.length == 0) {
            if (GraphicsEnvironment.isHeadless()) {
                System.err.println("Графическая среда недоступна. Используйте --cli или --help.");
                System.exit(2);
            }
            SwingUtilities.invokeLater(() -> new AnalyzerFrame().setVisible(true));
        } else if (args.length == 1 && args[0].equals("--help")) {
            System.out.print(HELP);
        } else {
            System.setProperty("java.awt.headless", "true");
            System.exit(runCli(args));
        }
    }

    /**
     * Выполняет анализ и сохраняет TXT, CSV и PNG в выбранную папку.
     * @param args аргументы, начиная с --cli
     * @return 0 при успехе, 2 при ошибке
     */
    static int runCli(String[] args) {
        try {
            Map<String, String> options = parseOptions(args);
            Path source = Path.of(args[1]);
            Path output = Path.of(args[2]);
            Path dictionary = options.containsKey("--dictionary") ? Path.of(options.get("--dictionary")) : null;
            Charset charset = readCharset(options.getOrDefault("--encoding", "UTF-8"));
            AnalysisResult result = new AnalysisService().analyze(source, dictionary, charset,
                    !options.containsKey("--exact"));
            saveCliResults(result, output);
            System.out.println("Результат: " + result.getConclusion());
            System.out.println("Файлы сохранены: " + output.toAbsolutePath());
            return 0;
        } catch (IOException | RuntimeException exception) {
            LOG.error("Ошибка консольного анализа", exception);
            System.err.println("Ошибка: " + exception.getMessage());
            return 2;
        }
    }

    /** Проверяет и разбирает необязательные параметры, отклоняя повторы и неизвестные имена. */
    private static Map<String, String> parseOptions(String[] args) {
        if (args.length < 3 || !args[0].equals("--cli")) {
            throw new IllegalArgumentException(HELP);
        }
        Map<String, String> options = new LinkedHashMap<>();
        for (int index = 3; index < args.length; index++) {
            String option = args[index];
            if (options.containsKey(option)) {
                throw new IllegalArgumentException("Повторный параметр: " + option);
            }
            if (option.equals("--exact")) {
                options.put(option, "true");
            } else if ((option.equals("--dictionary") || option.equals("--encoding"))
                    && index + 1 < args.length && !args[index + 1].startsWith("--")) {
                options.put(option, args[++index]);
            } else {
                throw new IllegalArgumentException("Неверный или незавершённый параметр: " + option);
            }
        }
        return options;
    }

    /** Возвращает одну из двух поддерживаемых кодировок TXT. */
    private static Charset readCharset(String name) {
        if (!name.equalsIgnoreCase("UTF-8") && !name.equalsIgnoreCase("windows-1251")) {
            throw new IllegalArgumentException("Доступны кодировки UTF-8 и windows-1251");
        }
        return Charset.forName(name);
    }

    /** Проверяет все имена до записи; существующие файлы и ссылки не перезаписываются. */
    private static void saveCliResults(AnalysisResult result, Path directory) throws IOException {
        ResultExporter exporter = new ResultExporter();
        String[] names = {"analysis.txt", "statistics.csv", "chart.png"};
        for (String name : names) {
            Path output = directory.resolve(name);
            exporter.checkOutput(result, output);
            if (Files.exists(output, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Файл уже существует: " + output + ". Выберите другую папку результата");
            }
        }
        Files.createDirectories(directory);
        exporter.saveText(result, directory.resolve(names[0]));
        exporter.saveCsv(result, directory.resolve(names[1]));
        exporter.saveChart(result, directory.resolve(names[2]));
    }
}
