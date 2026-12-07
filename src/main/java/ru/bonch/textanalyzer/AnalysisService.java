package ru.bonch.textanalyzer;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Общий сценарий анализа для окна и командной строки. */
public class AnalysisService {
    private static final Logger LOG = LogManager.getLogger(AnalysisService.class);

    /** Создаёт службу анализа. */
    public AnalysisService() {
    }

    /**
     * Читает документ и словарь, затем запускает независимый алгоритм.
     * @param source исходный документ
     * @param dictionary внешний словарь или null
     * @param charset кодировка TXT
     * @param useVariants учитывать ли словоформы
     * @return готовая статистика
     * @throws IOException при ошибке входных файлов
     */
    public AnalysisResult analyze(Path source, Path dictionary, Charset charset,
                                   boolean useVariants) throws IOException {
        LOG.info("Начало анализа: {}, словоформы: {}", source.getFileName(), useVariants);
        String text = new FileTextReader().read(source, charset);
        List<Keyword> keywords = new DictionaryLoader().load(dictionary);
        AnalysisResult result = new TextAnalyzer().analyze(text, keywords, source, dictionary, useVariants);
        LOG.info("Анализ завершён: {} слов, результат: {}", result.getTotalWords(), result.getConclusion());
        return result;
    }
}
