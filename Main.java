import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.datatransfer.StringSelection;
import java.sql.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.io.*;

public class Main {
    private static final String URL = "jdbc:postgresql://localhost:5432/postgres";
    private static final String USER = "postgres";
    private static final String PASSWORD = "1234";
    private static final int BATCH_SIZE = 1000;
    private static final int THREAD_POOL_SIZE = Runtime.getRuntime().availableProcessors();
    private static final double SIMILARITY_THRESHOLD = 0.6;

    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "и", "в", "во", "не", "как", "что", "на", "с", "за", "по", "из", "для", "то", "Eго", "Но", "но",
            "это", "так", "он", "она", "они", "мне", "меня", "его", "их", "те", "только", "которые",
            "да", "или", "ли", "все", "от", "до", "кем", "кто", "где", "который", "также", "же", "В",
            "Эти", "Этот", "Это", "эти", "этот", "До", "К", "Этой", "этой", "им", "уже", "том", "к", "чтобы", "были"
    ));

    private static final Set<String> EXCLUDED_WORDS = new HashSet<>(Arrays.asList(
            "я", " ты", "он", "она", "оно", "мы", "вы", "они",
            "мой", "твой", "его", "её", "наш", "ваш", "их",
            "себя", "кто", "что", "какой", "чей", "сколько",
            "а", "но", "да", "или", "либо", "ни", "то", "не",
            "в", "на", "с", "со", "из", "от", "до", "по", "под",
            "над", "за", "перед", "при", "через", "для", "без",
            "к", "ко", "у", "об", "о", "обо", "про", "и", "во"
    ));

    private List<String> documentContents = new ArrayList<>();
    private List<String> documentIds = new ArrayList<>();
    private Set<String> processedDocumentIds = new HashSet<>();

    private JFrame frame;
    private JTextArea outputArea;
    private JButton startButton;
    private CardLayout cardLayout;
    private JPanel mainPanel;
    private int windowWidth = 800;
    private int windowHeight = 600;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                Main main = new Main();
                main.initializeGUI();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    private void initializeGUI() {
        frame = new JFrame("Анализ производственных документов");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(windowWidth, windowHeight);

        cardLayout = new CardLayout();
        mainPanel = new JPanel(cardLayout);

        JPanel welcomePanel = createWelcomePanel();
        JPanel settingsPanel = createSettingsPanel();
        JPanel processingPanel = createProcessingPanel();

        mainPanel.add(welcomePanel, "welcome");
        mainPanel.add(settingsPanel, "settings");
        mainPanel.add(processingPanel, "processing");

        frame.add(mainPanel);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);

        cardLayout.show(mainPanel, "welcome");
    }

    private JPanel createWelcomePanel() {
        JPanel welcomePanel = new JPanel(new BorderLayout());
        welcomePanel.setBackground(new Color(240, 240, 240));

        JLabel titleLabel = new JLabel("Добро пожаловать в систему анализа производственных документов", SwingConstants.CENTER);
        titleLabel.setFont(new Font("Arial", Font.BOLD, 24));
        titleLabel.setForeground(new Color(50, 50, 150));
        titleLabel.setBorder(BorderFactory.createEmptyBorder(50, 20, 30, 20));

        JTextArea descriptionArea = new JTextArea();
        descriptionArea.setText("Эта программа предназначена для анализа производственных документов и поиска схожих документов.\n\n" +
                "Основные возможности:\n" +
                "• Загрузка документов из базы данных\n" +
                "• Анализ схожести документов с помощью шинглов\n" +
                "• Поиск общих слов и терминов\n" +
                "• Сохранение результатов в базу данных\n\n" +
                "Для начала работы нажмите кнопку 'Приступить'.");
        descriptionArea.setFont(new Font("Arial", Font.PLAIN, 14));
        descriptionArea.setBackground(new Color(240, 240, 240));
        descriptionArea.setEditable(false);
        descriptionArea.setLineWrap(true);
        descriptionArea.setWrapStyleWord(true);
        descriptionArea.setBorder(BorderFactory.createEmptyBorder(0, 50, 30, 50));

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 20, 20));
        buttonPanel.setBackground(new Color(240, 240, 240));

        JButton startButton = new JButton("Приступить");
        startButton.setFont(new Font("Arial", Font.BOLD, 16));
        startButton.setPreferredSize(new Dimension(150, 50));
        startButton.addActionListener(e -> cardLayout.show(mainPanel, "processing"));

        JButton settingsButton = new JButton("Настройки");
        settingsButton.setFont(new Font("Arial", Font.BOLD, 16));
        settingsButton.setPreferredSize(new Dimension(150, 50));
        settingsButton.addActionListener(e -> cardLayout.show(mainPanel, "settings"));

        buttonPanel.add(startButton);
        buttonPanel.add(settingsButton);

        welcomePanel.add(titleLabel, BorderLayout.NORTH);
        welcomePanel.add(descriptionArea, BorderLayout.CENTER);
        welcomePanel.add(buttonPanel, BorderLayout.SOUTH);

        return welcomePanel;
    }

    private JPanel createSettingsPanel() {
        JPanel settingsPanel = new JPanel(new BorderLayout());
        settingsPanel.setBackground(new Color(240, 240, 240));
        settingsPanel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        JLabel titleLabel = new JLabel("Настройки программы", SwingConstants.CENTER);
        titleLabel.setFont(new Font("Arial", Font.BOLD, 20));
        titleLabel.setForeground(new Color(50, 50, 150));
        titleLabel.setBorder(BorderFactory.createEmptyBorder(10, 0, 30, 0));

        JPanel sizePanel = new JPanel(new GridLayout(3, 2, 10, 10));
        sizePanel.setBackground(new Color(240, 240, 240));
        sizePanel.setBorder(BorderFactory.createTitledBorder("Размер окна"));

        JLabel widthLabel = new JLabel("Ширина окна:");
        widthLabel.setFont(new Font("Arial", Font.PLAIN, 14));

        JSpinner widthSpinner = new JSpinner(new SpinnerNumberModel(windowWidth, 600, 1200, 50));
        widthSpinner.addChangeListener(e -> windowWidth = (Integer) widthSpinner.getValue());

        JLabel heightLabel = new JLabel("Высота окна:");
        heightLabel.setFont(new Font("Arial", Font.PLAIN, 14));

        JSpinner heightSpinner = new JSpinner(new SpinnerNumberModel(windowHeight, 400, 900, 50));
        heightSpinner.addChangeListener(e -> windowHeight = (Integer) heightSpinner.getValue());

        JButton applySizeButton = new JButton("Применить размер");
        applySizeButton.addActionListener(e -> {
            frame.setSize(windowWidth, windowHeight);
            frame.setLocationRelativeTo(null);
            JOptionPane.showMessageDialog(frame, "Размер окна изменен!");
        });

        sizePanel.add(widthLabel);
        sizePanel.add(widthSpinner);
        sizePanel.add(heightLabel);
        sizePanel.add(heightSpinner);
        sizePanel.add(new JLabel());
        sizePanel.add(applySizeButton);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 20, 20));
        buttonPanel.setBackground(new Color(240, 240, 240));

        JButton backButton = new JButton("Назад");
        backButton.setFont(new Font("Arial", Font.BOLD, 14));
        backButton.setPreferredSize(new Dimension(120, 40));
        backButton.addActionListener(e -> cardLayout.show(mainPanel, "welcome"));

        buttonPanel.add(backButton);

        settingsPanel.add(titleLabel, BorderLayout.NORTH);
        settingsPanel.add(sizePanel, BorderLayout.CENTER);
        settingsPanel.add(buttonPanel, BorderLayout.SOUTH);

        return settingsPanel;
    }

    private JPanel createProcessingPanel() {
        JPanel processingPanel = new JPanel(new BorderLayout());
        processingPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        outputArea = new JTextArea();
        outputArea.setEditable(false);
        outputArea.setFont(new Font("Monospaced", Font.PLAIN, 12));
        JScrollPane scrollPane = new JScrollPane(outputArea);

        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));

        startButton = new JButton("Начать обработку");
        startButton.setFont(new Font("Arial", Font.BOLD, 14));
        startButton.addActionListener(e -> {
            startButton.setEnabled(false);
            new Thread(this::processAll).start();
        });

        JButton treeButton = new JButton("Дерево связей");
        treeButton.setFont(new Font("Arial", Font.BOLD, 14));
        treeButton.addActionListener(e -> showTreeWindow());

        JButton backButton = new JButton("Назад");
        backButton.setFont(new Font("Arial", Font.BOLD, 14));
        backButton.addActionListener(e -> cardLayout.show(mainPanel, "welcome"));

        controlPanel.add(startButton);
        controlPanel.add(treeButton);
        controlPanel.add(backButton);

        processingPanel.add(new JLabel("Панель обработки документов", SwingConstants.CENTER), BorderLayout.NORTH);
        processingPanel.add(scrollPane, BorderLayout.CENTER);
        processingPanel.add(controlPanel, BorderLayout.SOUTH);

        outputArea.append("Программа готова к работе.\n");
        outputArea.append("Нажмите кнопку 'Начать обработку' для запуска анализа документов.\n");

        return processingPanel;
    }

    private void showTreeWindow() {
        JFrame treeFrame = new JFrame("Дерево связей документов");
        treeFrame.setSize(1000, 700);
        treeFrame.setLocationRelativeTo(frame);
        treeFrame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        TreePanel treePanel = new TreePanel();
        treeFrame.add(treePanel, BorderLayout.CENTER);

        new Thread(() -> {
            List<DocumentNode> documents = loadDocumentsForTree();
            SwingUtilities.invokeLater(() -> {
                treePanel.setDocuments(documents);
                treePanel.loadConnectionsForAllDocuments();
                treePanel.repaint();
            });
        }).start();

        treeFrame.setVisible(true);
    }

    private List<DocumentNode> loadDocumentsForTree() {
        List<DocumentNode> documents = new ArrayList<>();

        try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD);
             Statement statement = connection.createStatement()) {

            String query = "SELECT id, content, author, number, date, subdivision, type FROM tbl_work_list";
            ResultSet rs = statement.executeQuery(query);

            while (rs.next()) {
                DocumentNode doc = new DocumentNode(
                        String.valueOf(rs.getInt("id")),
                        rs.getString("content")
                );
                doc.author = rs.getString("author");
                doc.number = rs.getString("number");
                doc.date = rs.getString("date");
                doc.subdivision = rs.getString("subdivision");
                doc.type = rs.getString("type");
                documents.add(doc);
            }

        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(frame,
                    "Ошибка загрузки документов: " + e.getMessage(),
                    "Ошибка", JOptionPane.ERROR_MESSAGE);
        }

        return documents;
    }

    private void processAll() {
        outputArea.append("\n=== НАЧАЛО ОБРАБОТКИ ===\n");
        outputArea.append("Загрузка данных из базы...\n");

        loadDataFromDatabase();

        outputArea.append("Загружено документов: " + documentContents.size() + "\n");
        outputArea.append("Начинаю обработку...\n");

        processDocuments();

        outputArea.append("\n=== ОБРАБОТКА ЗАВЕРШЕНА ===\n");
        outputArea.append("Результаты сохранены в базу данных.\n");

        SwingUtilities.invokeLater(() -> startButton.setEnabled(true));
    }

    public void loadDataFromDatabase() {
        try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD);
             Statement statement = connection.createStatement()) {

            outputArea.append("Получение обработанных ID документов...\n");
            String checkProcessedQuery = "SELECT first_id, second_id FROM tbl_shingl_cc";
            ResultSet processedRs = statement.executeQuery(checkProcessedQuery);
            while (processedRs.next()) {
                processedDocumentIds.add(String.valueOf(processedRs.getInt("first_id")));
                processedDocumentIds.add(String.valueOf(processedRs.getInt("second_id")));
            }

            outputArea.append("Загрузка новых документов для обработки...\n");
            String query = "SELECT content, id FROM tbl_work_list LIMIT 2000";
            ResultSet resultSet = statement.executeQuery(query);

            while (resultSet.next()) {
                documentContents.add(resultSet.getString("content"));
                documentIds.add(String.valueOf(resultSet.getInt("id")));
            }

            outputArea.append("Обработанных документов: " + processedDocumentIds.size() + "\n");
            outputArea.append("Новых документов: " + documentContents.size() + "\n");

        } catch (Exception e) {
            outputArea.append("Ошибка при работе с базой данных: " + e.getMessage() + "\n");
            e.printStackTrace();
        }
    }

    public void processDocuments() {
        if (documentContents.isEmpty()) {
            outputArea.append("Нет данных для обработки.\n");
            return;
        }

        outputArea.append("Вычисление средней длины слова...\n");
        int k = calculateAverageWordLength();
        outputArea.append("Длина шингла: " + k + "\n");

        outputArea.append("Генерация шинглов...\n");
        Set<String>[] shinglesArray = generateAllShingles(k);

        outputArea.append("Расчет матрицы схожести...\n");
        double[][] similarityMatrix = calculateSimilarityMatrix(shinglesArray);

        outputArea.append("Обработка результатов и запись в базу...\n");
        processResults(similarityMatrix);
    }

    private int calculateAverageWordLength() {
        int totalLength = 0;
        int totalWords = 0;

        for (String document : documentContents) {
            String[] words = preprocessText(document).split("\\s+");
            totalWords += words.length;
            for (String word : words) {
                totalLength += word.length();
            }
        }

        return totalWords > 0 ? totalLength / totalWords : 1;
    }

    private Set<String>[] generateAllShingles(int k) {
        @SuppressWarnings("unchecked")
        Set<String>[] shinglesArray = new HashSet[documentContents.size()];

        ExecutorService executor = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < documentContents.size(); i++) {
            final int index = i;
            futures.add(executor.submit(() -> {
                shinglesArray[index] = generateShingles(documentContents.get(index), k);
            }));
        }

        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (InterruptedException | ExecutionException e) {
                outputArea.append("Ошибка при генерации шинглов: " + e.getMessage() + "\n");
                e.printStackTrace();
            }
        }
        executor.shutdown();

        return shinglesArray;
    }

    public static Set<String> generateShingles(String documentContent, int k) {
        Set<String> shingles = new HashSet<>();
        String processedText = preprocessText(documentContent).replace(" ", "");

        for (int i = 0; i <= processedText.length() - k; i++) {
            shingles.add(processedText.substring(i, i + k));
        }
        return shingles;
    }

    private static String preprocessText(String text) {
        text = text.replaceAll("[^а-яА-ЯёЁ\\s]", "").trim();
        String[] words = text.split("\\s+");
        StringBuilder canonicalText = new StringBuilder();

        for (String word : words) {
            String lowerWord = word.toLowerCase();
            if (!STOP_WORDS.contains(lowerWord)) {
                canonicalText.append(stemWord(word)).append(" ");
            }
        }
        return canonicalText.toString().trim();
    }

    private static String stemWord(String word) {
        if (word.length() > 4) {
            if (word.endsWith("ем") || word.endsWith("ет") || word.endsWith("те")) {
                return word.substring(0, word.length() - 2);
            } else if (word.endsWith("ов") || word.endsWith("ев") || word.endsWith("ой") || word.endsWith("ий")) {
                return word.substring(0, word.length() - 2);
            } else if (word.endsWith("а") || word.endsWith("я")) {
                return word.substring(0, word.length() - 1);
            }
        }
        return word;
    }

    private double[][] calculateSimilarityMatrix(Set<String>[] shinglesArray) {
        int n = shinglesArray.length;
        double[][] similarityMatrix = new double[n][n];

        ExecutorService executor = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            final int row = i;
            futures.add(executor.submit(() -> {
                for (int j = 0; j < n; j++) {
                    similarityMatrix[row][j] = (row == j) ? 1.0 :
                            calculateJaccardSimilarity(shinglesArray[row], shinglesArray[j]);
                }
            }));
        }

        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (InterruptedException | ExecutionException e) {
                outputArea.append("Ошибка при расчете матрицы схожести: " + e.getMessage() + "\n");
                e.printStackTrace();
            }
        }
        executor.shutdown();

        return similarityMatrix;
    }

    public static double calculateJaccardSimilarity(Set<String> setA, Set<String> setB) {
        if (setA.isEmpty() || setB.isEmpty()) return 0.0;

        int intersectionSize = 0;
        for (String s : setA) {
            if (setB.contains(s)) {
                intersectionSize++;
            }
        }

        return (double) intersectionSize / (setA.size() + setB.size() - intersectionSize);
    }

    private static String normalizeWord(String word) {
        return word.replaceAll("[^а-яА-ЯёЁ]", "").toLowerCase();
    }

    private void processResults(double[][] matrix) {
        Map<String, Integer> wordsMap = new ConcurrentHashMap<>();
        List<String> uniqueWords = new CopyOnWriteArrayList<>();
        AtomicInteger wordIdCounter = new AtomicInteger(1);

        ExecutorService executor = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < matrix.length; i++) {
            final int row = i;
            futures.add(executor.submit(() -> {
                Set<String> localWords = new HashSet<>();

                for (int j = 0; j < matrix[row].length; j++) {
                    double similarity = matrix[row][j];

                    if (row < j && similarity > 0 && similarity < 1) {
                        Set<String> commonWords = getCommonWords(documentContents.get(row), documentContents.get(j));
                        localWords.addAll(commonWords);
                    }
                }

                if (!localWords.isEmpty()) {
                    synchronized (wordsMap) {
                        for (String word : localWords) {
                            wordsMap.computeIfAbsent(word, k -> {
                                int newId = wordIdCounter.getAndIncrement();
                                uniqueWords.add(word);
                                return newId;
                            });
                        }
                    }
                }
            }));
        }

        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (InterruptedException | ExecutionException e) {
                outputArea.append("Ошибка при обработке результатов: " + e.getMessage() + "\n");
                e.printStackTrace();
            }
        }
        executor.shutdown();

        outputArea.append("Найдено уникальных слов: " + uniqueWords.size() + "\n");

        if (!uniqueWords.isEmpty()) {
            insertBatchToDatabase(matrix, uniqueWords, wordsMap);
        }
    }

    private Set<String> getCommonWords(String document1, String document2) {
        Set<String> words1 = Arrays.stream(document1.split("\\s+"))
                .map(Main::normalizeWord)
                .filter(word -> !word.isEmpty() && !STOP_WORDS.contains(word) && !EXCLUDED_WORDS.contains(word))
                .collect(Collectors.toSet());
        Set<String> words2 = Arrays.stream(document2.split("\\s+"))
                .map(Main::normalizeWord)
                .filter(word -> !word.isEmpty() && !STOP_WORDS.contains(word) && !EXCLUDED_WORDS.contains(word))
                .collect(Collectors.toSet());

        words1.retainAll(words2);
        return words1;
    }

    private void insertBatchToDatabase(double[][] matrix,
                                       List<String> uniqueWords,
                                       Map<String, Integer> wordsMap) {
        try (Connection connection = DriverManager.getConnection(URL, USER, PASSWORD)) {
            connection.setAutoCommit(false);

            outputArea.append("Очистка таблиц...\n");
            try (Statement stmt = connection.createStatement()) {
                stmt.execute("TRUNCATE TABLE tbl_terms");
                stmt.execute("TRUNCATE TABLE tbl_terms_shingl");
                stmt.execute("TRUNCATE TABLE tbl_shingl_terms");
                stmt.execute("TRUNCATE TABLE tbl_dictionary");
            }

            outputArea.append("Запись уникальных слов...\n");
            String insertWordsSql = "INSERT INTO tbl_terms (termin_id, termins) VALUES (?, ?)";
            try (PreparedStatement pstmt = connection.prepareStatement(insertWordsSql)) {
                int counter = 0;
                for (String word : uniqueWords) {
                    String normalizedWord = normalizeWord(word);
                    if (!normalizedWord.isEmpty() && !EXCLUDED_WORDS.contains(normalizedWord)) {
                        pstmt.setInt(1, wordsMap.get(word));
                        pstmt.setString(2, normalizedWord);
                        pstmt.addBatch();

                        if (++counter % BATCH_SIZE == 0) {
                            pstmt.executeBatch();
                        }
                    }
                }
                pstmt.executeBatch();
            }

            outputArea.append("Запись данных в tbl_terms_shingl...\n");
            String insertTermin2Sql = "INSERT INTO tbl_terms_shingl (first_id, second_id, precent, termin_id) VALUES (?, ?, ?, ?)";
            try (PreparedStatement pstmt = connection.prepareStatement(insertTermin2Sql)) {
                int counter = 0;
                for (int i = 0; i < matrix.length; i++) {
                    for (int j = i + 1; j < matrix[i].length; j++) {
                        double similarity = matrix[i][j];
                        if (similarity > 0 && similarity < 1) {
                            Set<String> commonWords = getCommonWords(documentContents.get(i), documentContents.get(j));
                            for (String word : commonWords) {
                                pstmt.setInt(1, Integer.parseInt(documentIds.get(i)));
                                pstmt.setInt(2, Integer.parseInt(documentIds.get(j)));
                                pstmt.setDouble(3, similarity);
                                pstmt.setInt(4, wordsMap.get(word));
                                pstmt.addBatch();

                                if (++counter % BATCH_SIZE == 0) {
                                    pstmt.executeBatch();
                                }
                            }
                        }
                    }
                }
                pstmt.executeBatch();
            }

            outputArea.append("Запись данных в tbl_shingl_cc...\n");
            String insertShinglCCSql = "INSERT INTO tbl_shingl_cc (first_id, second_id, percent) VALUES (?, ?, ?)";
            try (PreparedStatement pstmt = connection.prepareStatement(insertShinglCCSql)) {
                int counter = 0;
                for (int i = 0; i < matrix.length; i++) {
                    String id1 = documentIds.get(i);
                    for (int j = i + 1; j < matrix[i].length; j++) {
                        String id2 = documentIds.get(j);

                        if (!processedDocumentIds.contains(id1) || !processedDocumentIds.contains(id2)) {
                            double similarity = matrix[i][j];
                            if (similarity > 0 && similarity < 1) {
                                pstmt.setInt(1, Integer.parseInt(id1));
                                pstmt.setInt(2, Integer.parseInt(id2));
                                pstmt.setDouble(3, similarity);
                                pstmt.addBatch();

                                if (++counter % BATCH_SIZE == 0) {
                                    pstmt.executeBatch();
                                }
                            }
                        }
                    }
                }
                pstmt.executeBatch();
            }

            outputArea.append("Запись данных в tbl_shingl_terms...\n");
            String insertShinglTermsSql = "INSERT INTO tbl_shingl_terms (termin_id1, termin_id2, ind) VALUES (?, ?, ?)";
            try (PreparedStatement pstmt = connection.prepareStatement(insertShinglTermsSql)) {
                int counter = 0;
                for (int i = 0; i < uniqueWords.size(); i++) {
                    for (int j = i + 1; j < uniqueWords.size(); j++) {
                        String term1 = uniqueWords.get(i);
                        String term2 = uniqueWords.get(j);

                        if (EXCLUDED_WORDS.contains(term1) || EXCLUDED_WORDS.contains(term2)) {
                            continue;
                        }

                        Set<String> shingles1 = getShingles(term1, 3);
                        Set<String> shingles2 = getShingles(term2, 3);

                        double similarity = calculateJaccardSimilarity(shingles1, shingles2);

                        if (similarity > 0) {
                            pstmt.setInt(1, wordsMap.get(term1));
                            pstmt.setInt(2, wordsMap.get(term2));
                            pstmt.setDouble(3, similarity);
                            pstmt.addBatch();

                            if (++counter % BATCH_SIZE == 0) {
                                pstmt.executeBatch();
                            }
                        }
                    }
                }
                pstmt.executeBatch();
            }

            outputArea.append("Создание словаря схожих слов...\n");
            createDictionary(connection, uniqueWords, wordsMap);

            connection.commit();
            outputArea.append("Данные успешно записаны в базу данных\n");
        } catch (SQLException e) {
            outputArea.append("SQLException: " + e.getMessage() + "\n");
            e.printStackTrace();
        } catch (NumberFormatException e) {
            outputArea.append("Ошибка преобразования ID: " + e.getMessage() + "\n");
            e.printStackTrace();
        }
    }

    private void createDictionary(Connection connection, List<String> uniqueWords, Map<String, Integer> wordsMap) throws SQLException {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("TRUNCATE TABLE tbl_dictionary");
        }

        Map<Integer, Set<Integer>> similarityGraph = new HashMap<>();
        for (int i = 0; i < uniqueWords.size(); i++) {
            String word = uniqueWords.get(i);
            if (!EXCLUDED_WORDS.contains(word)) {
                similarityGraph.put(wordsMap.get(word), new HashSet<>());
            }
        }

        String query = "SELECT termin_id1, termin_id2 FROM tbl_shingl_terms WHERE ind > ?";
        try (PreparedStatement pstmt = connection.prepareStatement(query)) {
            pstmt.setDouble(1, SIMILARITY_THRESHOLD);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                int id1 = rs.getInt(1);
                int id2 = rs.getInt(2);
                if (similarityGraph.containsKey(id1) && similarityGraph.containsKey(id2)) {
                    similarityGraph.get(id1).add(id2);
                    similarityGraph.get(id2).add(id1);
                }
            }
        }

        Set<Integer> visited = new HashSet<>();
        List<Set<Integer>> wordGroups = new ArrayList<>();

        for (Integer wordId : similarityGraph.keySet()) {
            if (!visited.contains(wordId)) {
                Set<Integer> component = new HashSet<>();
                Queue<Integer> queue = new LinkedList<>();
                queue.add(wordId);
                visited.add(wordId);

                while (!queue.isEmpty()) {
                    Integer current = queue.poll();
                    component.add(current);

                    for (Integer neighbor : similarityGraph.get(current)) {
                        if (!visited.contains(neighbor)) {
                            visited.add(neighbor);
                            queue.add(neighbor);
                        }
                    }
                }
                wordGroups.add(component);
            }
        }

        outputArea.append("Найдено групп схожих слов: " + wordGroups.size() + "\n");

        String insertDictSql = "INSERT INTO tbl_dictionary (term, term_id) VALUES (?, ?)";
        try (PreparedStatement pstmt = connection.prepareStatement(insertDictSql)) {
            for (Set<Integer> group : wordGroups) {
                if (!group.isEmpty()) {
                    String mainWord = "";
                    for (Map.Entry<String, Integer> entry : wordsMap.entrySet()) {
                        if (entry.getValue().equals(group.iterator().next())) {
                            mainWord = entry.getKey();
                            break;
                        }
                    }

                    StringBuilder idsBuilder = new StringBuilder();
                    for (Integer id : group) {
                        if (idsBuilder.length() > 0) idsBuilder.append(",");
                        idsBuilder.append(id);
                    }

                    pstmt.setString(1, mainWord);
                    pstmt.setString(2, idsBuilder.toString());
                    pstmt.addBatch();
                }
            }
            pstmt.executeBatch();
        }
    }

    private static Set<String> getShingles(String text, int k) {
        Set<String> shingles = new HashSet<>();
        for (int i = 0; i <= text.length() - k; i++) {
            shingles.add(text.substring(i, i + k));
        }
        return shingles;
    }

    class DocumentNode {
        String id;
        String text;
        String preview;
        boolean hasConnections;
        int connectionCount;
        String author;
        String number;
        String date;
        String subdivision;
        String type;

        public DocumentNode(String id, String text) {
            this.id = id;
            this.text = text;
            this.preview = text.length() > 50 ? text.substring(0, 50) + "..." : text;
            this.hasConnections = false;
            this.connectionCount = 0;
            this.author = "";
            this.number = "";
            this.date = "";
            this.subdivision = "";
            this.type = "";
        }
    }

    class DocumentConnection {
        String targetId;
        double similarity;

        public DocumentConnection(String targetId, double similarity) {
            this.targetId = targetId;
            this.similarity = similarity;
        }
    }

    class TreePanel extends JPanel {
        private List<DocumentNode> allDocuments = new ArrayList<>();
        private List<DocumentNode> filteredDocuments = new ArrayList<>();
        private DocumentNode selectedDocument;
        private Map<String, List<DocumentConnection>> connections = new HashMap<>();
        private DefaultListModel<String> listModel;
        private JList<String> documentList;
        private JSlider thresholdSlider;
        private JLabel filterInfoLabel;
        private JButton filterButton;
        private double connectionThreshold = 0.3;
        private Map<String, Integer> documentConnectionCounts = new HashMap<>();
        private Map<Rectangle, String> clickableAreas = new HashMap<>();

        private List<AddedDocument> addedDocuments = new ArrayList<>();
        private int nextAddedDocId = 1;

        private boolean showManyConnections = true;
        private boolean showMediumConnections = true;
        private boolean showFewConnections = true;
        private boolean showNoConnections = true;

        private double scale = 1.0;
        private static final double MIN_SCALE = 0.1;
        private static final double MAX_SCALE = 5.0;
        private static final double SCALE_STEP = 0.1;
        private int translateX = 0;
        private int translateY = 0;
        private Point lastDragPoint = null;
        private Rectangle viewportBounds = new Rectangle();

        private Map<Rectangle, String> tooltipAreas = new HashMap<>();

        public TreePanel() {
            setLayout(new BorderLayout());
            setBackground(Color.WHITE);

            JPanel leftPanel = createLeftPanel();
            JPanel centerPanel = createCenterPanel();
            JPanel controlPanel = createControlPanel();

            add(leftPanel, BorderLayout.WEST);
            add(centerPanel, BorderLayout.CENTER);
            add(controlPanel, BorderLayout.SOUTH);
        }

        private JPanel createLeftPanel() {
            JPanel leftPanel = new JPanel(new BorderLayout());
            leftPanel.setPreferredSize(new Dimension(350, 0));
            leftPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

            JPanel filterPanel = createFilterPanel();
            JPanel listPanel = createListPanel();
            JPanel legendPanel = createLegendPanel();

            leftPanel.add(filterPanel, BorderLayout.NORTH);
            leftPanel.add(listPanel, BorderLayout.CENTER);
            leftPanel.add(legendPanel, BorderLayout.SOUTH);

            return leftPanel;
        }

        private JPanel createFilterPanel() {
            JPanel filterPanel = new JPanel(new BorderLayout());
            filterPanel.setBorder(BorderFactory.createTitledBorder("Фильтры"));
            filterPanel.setBackground(Color.WHITE);

            JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
            buttonPanel.setBackground(Color.WHITE);

            filterButton = new JButton("⚙ Фильтры документов");
            filterButton.setFont(new Font("Arial", Font.BOLD, 13));
            filterButton.setPreferredSize(new Dimension(180, 35));
            filterButton.setMargin(new Insets(5, 15, 5, 15));
            filterButton.addActionListener(e -> showFilterDialog());

            JButton selectAllButton = new JButton("Выбрать все");
            selectAllButton.setFont(new Font("Arial", Font.PLAIN, 11));
            selectAllButton.setPreferredSize(new Dimension(100, 25));
            selectAllButton.addActionListener(e -> {
                showManyConnections = true;
                showMediumConnections = true;
                showFewConnections = true;
                showNoConnections = true;
                applyFilters();
            });

            JButton resetButton = new JButton("Сбросить");
            resetButton.setFont(new Font("Arial", Font.PLAIN, 11));
            resetButton.setPreferredSize(new Dimension(80, 25));
            resetButton.addActionListener(e -> {
                showManyConnections = false;
                showMediumConnections = false;
                showFewConnections = false;
                showNoConnections = false;
                applyFilters();
            });

            buttonPanel.add(filterButton);
            buttonPanel.add(Box.createHorizontalStrut(10));
            buttonPanel.add(selectAllButton);
            buttonPanel.add(resetButton);

            filterInfoLabel = new JLabel("Всего документов: 0");
            filterInfoLabel.setFont(new Font("Arial", Font.PLAIN, 10));
            filterInfoLabel.setForeground(Color.GRAY);

            JPanel bottomPanel = new JPanel(new BorderLayout());
            bottomPanel.setBackground(Color.WHITE);
            bottomPanel.add(filterInfoLabel, BorderLayout.CENTER);

            filterPanel.add(buttonPanel, BorderLayout.NORTH);
            filterPanel.add(bottomPanel, BorderLayout.SOUTH);

            return filterPanel;
        }

        private void showFilterDialog() {
            JDialog filterDialog = new JDialog((Frame)null, "Настройка фильтров документов", true);
            filterDialog.setSize(350, 300);
            filterDialog.setLocationRelativeTo(this);
            filterDialog.setLayout(new BorderLayout());

            JPanel filterOptionsPanel = new JPanel(new GridLayout(5, 1, 10, 10));
            filterOptionsPanel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
            filterOptionsPanel.setBackground(Color.WHITE);

            JCheckBox manyConnectionsCheckbox = new JCheckBox("Много связей (>5) - Зеленый", showManyConnections);
            JCheckBox mediumConnectionsCheckbox = new JCheckBox("Средние связи (3-5) - Голубой", showMediumConnections);
            JCheckBox fewConnectionsCheckbox = new JCheckBox("Мало связей (1-2) - Желтый", showFewConnections);
            JCheckBox noConnectionsCheckbox = new JCheckBox("Без связей - Белый", showNoConnections);

            manyConnectionsCheckbox.setBackground(new Color(144, 238, 144));
            mediumConnectionsCheckbox.setBackground(new Color(173, 216, 230));
            fewConnectionsCheckbox.setBackground(new Color(255, 255, 200));
            noConnectionsCheckbox.setBackground(Color.WHITE);

            manyConnectionsCheckbox.setFont(new Font("Arial", Font.BOLD, 12));
            mediumConnectionsCheckbox.setFont(new Font("Arial", Font.BOLD, 12));
            fewConnectionsCheckbox.setFont(new Font("Arial", Font.BOLD, 12));
            noConnectionsCheckbox.setFont(new Font("Arial", Font.BOLD, 12));

            filterOptionsPanel.add(manyConnectionsCheckbox);
            filterOptionsPanel.add(mediumConnectionsCheckbox);
            filterOptionsPanel.add(fewConnectionsCheckbox);
            filterOptionsPanel.add(noConnectionsCheckbox);

            JPanel infoPanel = new JPanel();
            infoPanel.setBackground(Color.WHITE);
            infoPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
            JLabel infoLabel = new JLabel("<html><center>Выберите типы документов для отображения<br>Цвета соответствуют легенде справа</center></html>");
            infoLabel.setFont(new Font("Arial", Font.PLAIN, 11));
            infoLabel.setForeground(Color.DARK_GRAY);
            infoPanel.add(infoLabel);

            filterOptionsPanel.add(infoPanel);

            JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));
            buttonPanel.setBackground(Color.WHITE);

            JButton applyButton = new JButton("Применить фильтры");
            applyButton.setFont(new Font("Arial", Font.BOLD, 12));
            applyButton.setPreferredSize(new Dimension(140, 30));
            applyButton.addActionListener(e -> {
                showManyConnections = manyConnectionsCheckbox.isSelected();
                showMediumConnections = mediumConnectionsCheckbox.isSelected();
                showFewConnections = fewConnectionsCheckbox.isSelected();
                showNoConnections = noConnectionsCheckbox.isSelected();

                applyFilters();
                filterDialog.dispose();
            });

            JButton cancelButton = new JButton("Отмена");
            cancelButton.setFont(new Font("Arial", Font.PLAIN, 12));
            cancelButton.setPreferredSize(new Dimension(100, 30));
            cancelButton.addActionListener(e -> filterDialog.dispose());

            JButton selectAllButton = new JButton("Выбрать все");
            selectAllButton.setFont(new Font("Arial", Font.PLAIN, 12));
            selectAllButton.setPreferredSize(new Dimension(120, 30));
            selectAllButton.addActionListener(e -> {
                manyConnectionsCheckbox.setSelected(true);
                mediumConnectionsCheckbox.setSelected(true);
                fewConnectionsCheckbox.setSelected(true);
                noConnectionsCheckbox.setSelected(true);
            });

            buttonPanel.add(selectAllButton);
            buttonPanel.add(applyButton);
            buttonPanel.add(cancelButton);

            filterDialog.add(filterOptionsPanel, BorderLayout.CENTER);
            filterDialog.add(buttonPanel, BorderLayout.SOUTH);

            filterDialog.setVisible(true);
        }

        private JPanel createListPanel() {
            JPanel listPanel = new JPanel(new BorderLayout());
            listPanel.setBorder(BorderFactory.createTitledBorder("Список документов"));

            listModel = new DefaultListModel<>();
            documentList = new JList<>(listModel);

            documentList.setCellRenderer(new DefaultListCellRenderer() {
                @Override
                public Component getListCellRendererComponent(JList<?> list, Object value,
                                                              int index, boolean isSelected,
                                                              boolean cellHasFocus) {
                    Component c = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);

                    if (c instanceof JLabel && value instanceof String) {
                        JLabel label = (JLabel) c;
                        String docId = (String) value;
                        int connCount = documentConnectionCounts.getOrDefault(docId, 0);

                        boolean isAdded = false;
                        for (AddedDocument ad : addedDocuments) {
                            if (ad.id.equals(docId)) {
                                isAdded = true;
                                break;
                            }
                        }

                        if (connCount > 0) {
                            if (connCount > 5) {
                                label.setBackground(new Color(144, 238, 144));
                            } else if (connCount > 2) {
                                label.setBackground(new Color(173, 216, 230));
                            } else {
                                label.setBackground(new Color(255, 255, 200));
                            }
                            label.setText(docId + " (" + connCount + " связей)");
                        } else {
                            label.setBackground(Color.WHITE);
                            label.setText(docId);
                        }

                        if (isAdded) {
                            label.setForeground(new Color(255, 69, 0));
                            label.setFont(new Font("Arial", Font.BOLD, 12));
                        }

                        if (isSelected) {
                            label.setBackground(new Color(100, 149, 237));
                            label.setForeground(Color.WHITE);
                        } else if (!isAdded) {
                            label.setForeground(Color.BLACK);
                        }

                        label.setOpaque(true);
                        label.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));

                        DocumentNode doc = allDocuments.stream()
                                .filter(d -> d.id.equals(docId))
                                .findFirst()
                                .orElse(null);
                        if (doc == null) {
                            for (AddedDocument ad : addedDocuments) {
                                if (ad.id.equals(docId)) {
                                    String tooltip = String.format("<html><b>ID: %s</b><br>✎ Автор: Добавленный документ<br>№ Номер: Внешний файл<br>📅 Дата: %s<br>🏢 Подразделение: —<br>📄 Тип: Внешний</html>",
                                            docId, new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new java.util.Date()));
                                    label.setToolTipText(tooltip);
                                    break;
                                }
                            }
                        } else if (doc != null) {
                            String tooltip = String.format("<html><b>ID: %s</b><br>✎ Автор: %s<br>№ Номер: %s<br>📅 Дата: %s<br>🏢 Подразделение: %s<br>📄 Тип: %s</html>",
                                    doc.id, doc.author, doc.number, doc.date, doc.subdivision, doc.type);
                            label.setToolTipText(tooltip);
                        }
                    }

                    return c;
                }
            });

            documentList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            documentList.setFont(new Font("Arial", Font.PLAIN, 12));
            documentList.setFixedCellHeight(30);

            documentList.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    int index = documentList.locationToIndex(e.getPoint());
                    if (index >= 0) {
                        String selectedId = documentList.getModel().getElementAt(index);
                        selectedDocument = filteredDocuments.stream()
                                .filter(doc -> doc.id.equals(selectedId))
                                .findFirst()
                                .orElse(null);
                        if (selectedDocument == null) {
                            for (AddedDocument ad : addedDocuments) {
                                if (ad.id.equals(selectedId)) {
                                    selectedDocument = new DocumentNode(ad.id, ad.text);
                                    selectedDocument.hasConnections = ad.connectionCount > 0;
                                    selectedDocument.connectionCount = ad.connectionCount;
                                    selectedDocument.author = "Добавленный документ";
                                    selectedDocument.number = "Внешний файл";
                                    selectedDocument.date = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new java.util.Date());
                                    selectedDocument.subdivision = "—";
                                    selectedDocument.type = "Внешний";
                                    break;
                                }
                            }
                        }
                        if (selectedDocument != null) {
                            loadDocumentConnections(selectedDocument.id);
                            resetView();
                            repaint();
                        }
                    }
                }
            });

            JScrollPane scrollPane = new JScrollPane(documentList);
            scrollPane.setBorder(BorderFactory.createLineBorder(Color.GRAY));

            listPanel.add(scrollPane, BorderLayout.CENTER);
            return listPanel;
        }

        private JPanel createLegendPanel() {
            JPanel legendPanel = new JPanel(new GridLayout(5, 1, 5, 5));
            legendPanel.setBorder(BorderFactory.createTitledBorder("Легенда"));
            legendPanel.setBackground(Color.WHITE);

            addLegendItem(legendPanel, "Много связей (>5)", new Color(144, 238, 144));
            addLegendItem(legendPanel, "Средние связи (3-5)", new Color(173, 216, 230));
            addLegendItem(legendPanel, "Мало связей (1-2)", new Color(255, 255, 200));
            addLegendItem(legendPanel, "Без связей", Color.WHITE);
            addLegendItem(legendPanel, "Добавленный документ", new Color(255, 200, 200));

            return legendPanel;
        }

        private void addLegendItem(JPanel panel, String text, Color color) {
            JPanel itemPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
            itemPanel.setBackground(Color.WHITE);

            JLabel colorLabel = new JLabel("   ");
            colorLabel.setOpaque(true);
            colorLabel.setBackground(color);
            colorLabel.setBorder(BorderFactory.createLineBorder(Color.GRAY));
            colorLabel.setPreferredSize(new Dimension(20, 15));

            JLabel textLabel = new JLabel(text);
            textLabel.setFont(new Font("Arial", Font.PLAIN, 11));

            itemPanel.add(colorLabel);
            itemPanel.add(textLabel);
            panel.add(itemPanel);
        }

        private JPanel createCenterPanel() {
            JPanel centerPanel = new JPanel(new BorderLayout());
            centerPanel.setBorder(BorderFactory.createTitledBorder("Дерево связей (Зажмите колесо мыши для перемещения, колесико для масштабирования)"));

            JPanel drawPanel = new JPanel() {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    Graphics2D g2d = (Graphics2D) g;

                    AffineTransform originalTransform = g2d.getTransform();
                    g2d.translate(translateX, translateY);
                    g2d.scale(scale, scale);

                    clickableAreas.clear();
                    tooltipAreas.clear();
                    drawTree(g2d);
                    drawSimilarityLegend(g2d);
                    drawScaleInfo(g2d);

                    g2d.setTransform(originalTransform);
                }
            };

            drawPanel.setBackground(Color.WHITE);
            drawPanel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            drawPanel.addMouseMotionListener(new MouseMotionAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    Point transformedPoint = transformPoint(e.getPoint());
                    String tooltipText = null;

                    for (Map.Entry<Rectangle, String> entry : tooltipAreas.entrySet()) {
                        if (entry.getKey().contains(transformedPoint)) {
                            tooltipText = entry.getValue();
                            break;
                        }
                    }

                    if (tooltipText != null) {
                        drawPanel.setToolTipText(tooltipText);
                    } else {
                        drawPanel.setToolTipText(null);
                    }
                }
            });

            drawPanel.addMouseWheelListener(new MouseWheelListener() {
                @Override
                public void mouseWheelMoved(MouseWheelEvent e) {
                    double oldScale = scale;
                    int rotation = e.getWheelRotation();

                    if (rotation < 0) {
                        scale = Math.min(MAX_SCALE, scale + SCALE_STEP);
                    } else {
                        scale = Math.max(MIN_SCALE, scale - SCALE_STEP);
                    }

                    Point mousePoint = e.getPoint();
                    double scaleChange = scale / oldScale;
                    translateX = (int) (mousePoint.x - (mousePoint.x - translateX) * scaleChange);
                    translateY = (int) (mousePoint.y - (mousePoint.y - translateY) * scaleChange);

                    repaint();
                }
            });

            drawPanel.addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    if (e.getButton() == MouseEvent.BUTTON2) {
                        lastDragPoint = e.getPoint();
                        drawPanel.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                    }

                    if (e.getButton() == MouseEvent.BUTTON1) {
                        Point transformedPoint = transformPoint(e.getPoint());

                        for (Map.Entry<Rectangle, String> entry : clickableAreas.entrySet()) {
                            if (entry.getKey().contains(transformedPoint)) {
                                String docId = entry.getValue();
                                DocumentNode clickedDoc = allDocuments.stream()
                                        .filter(d -> d.id.equals(docId))
                                        .findFirst()
                                        .orElse(null);
                                if (clickedDoc == null) {
                                    for (AddedDocument ad : addedDocuments) {
                                        if (ad.id.equals(docId)) {
                                            clickedDoc = new DocumentNode(ad.id, ad.text);
                                            break;
                                        }
                                    }
                                }
                                if (clickedDoc != null) {
                                    showDocumentText(clickedDoc);
                                    return;
                                }
                            }
                        }
                    }
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (e.getButton() == MouseEvent.BUTTON2) {
                        lastDragPoint = null;
                        drawPanel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                    }
                }
            });

            drawPanel.addMouseMotionListener(new MouseMotionAdapter() {
                @Override
                public void mouseDragged(MouseEvent e) {
                    if (lastDragPoint != null && SwingUtilities.isMiddleMouseButton(e)) {
                        Point currentPoint = e.getPoint();
                        int dx = currentPoint.x - lastDragPoint.x;
                        int dy = currentPoint.y - lastDragPoint.y;

                        translateX += dx;
                        translateY += dy;

                        lastDragPoint = currentPoint;
                        repaint();
                    }
                }
            });

            drawPanel.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (e.getClickCount() == 2 && e.getButton() == MouseEvent.BUTTON1) {
                        resetView();
                        repaint();
                    }
                }
            });

            centerPanel.add(new JScrollPane(drawPanel), BorderLayout.CENTER);
            return centerPanel;
        }

        private Point transformPoint(Point p) {
            return new Point(
                    (int)((p.x - translateX) / scale),
                    (int)((p.y - translateY) / scale)
            );
        }

        private void resetView() {
            scale = 1.0;
            translateX = 0;
            translateY = 0;
        }

        private void drawScaleInfo(Graphics2D g2d) {
            g2d.setColor(Color.DARK_GRAY);
            g2d.setFont(new Font("Arial", Font.PLAIN, 12));
            String scaleInfo = String.format("Масштаб: %.1fx", scale);
            g2d.drawString(scaleInfo, 20, getHeight() - 20);
        }

        private JPanel createControlPanel() {
            JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 5));
            controlPanel.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
            controlPanel.setBackground(Color.WHITE);

            JLabel thresholdLabel = new JLabel("Порог схожести:");
            thresholdLabel.setFont(new Font("Arial", Font.PLAIN, 12));

            thresholdSlider = new JSlider(10, 100, 30);
            thresholdSlider.setMajorTickSpacing(20);
            thresholdSlider.setMinorTickSpacing(5);
            thresholdSlider.setPaintTicks(true);
            thresholdSlider.setPaintLabels(true);
            thresholdSlider.addChangeListener(e -> {
                connectionThreshold = thresholdSlider.getValue() / 100.0;
                loadConnectionsForAllDocuments();
                applyFilters();
                if (selectedDocument != null) {
                    loadDocumentConnections(selectedDocument.id);
                    resetView();
                }
                repaint();
            });

            JButton groupsButton = new JButton("📊 Группы");
            groupsButton.setFont(new Font("Arial", Font.BOLD, 12));
            groupsButton.setBackground(new Color(100, 149, 237));
            groupsButton.setForeground(Color.WHITE);
            groupsButton.setFocusPainted(false);
            groupsButton.addActionListener(e -> showGroupsDialog());

            JButton addDocumentButton = new JButton("📄 Добавить документ");
            addDocumentButton.setFont(new Font("Arial", Font.BOLD, 12));
            addDocumentButton.setBackground(new Color(50, 205, 50));
            addDocumentButton.setForeground(Color.WHITE);
            addDocumentButton.setFocusPainted(false);
            addDocumentButton.addActionListener(e -> addNewDocument());

            JButton refreshButton = new JButton("Обновить");
            refreshButton.addActionListener(e -> {
                if (selectedDocument != null) {
                    loadDocumentConnections(selectedDocument.id);
                }
                repaint();
            });

            JButton viewTextButton = new JButton("Просмотреть документ");
            viewTextButton.addActionListener(e -> {
                if (selectedDocument != null) {
                    showDocumentText(selectedDocument);
                }
            });

            JButton showAllConnectionsButton = new JButton("Показать все связи");
            showAllConnectionsButton.addActionListener(e -> {
                showAllConnectionsReport();
            });

            JButton zoomInButton = new JButton("+ Увеличить");
            zoomInButton.addActionListener(e -> {
                scale = Math.min(MAX_SCALE, scale + SCALE_STEP);
                repaint();
            });

            JButton zoomOutButton = new JButton("- Уменьшить");
            zoomOutButton.addActionListener(e -> {
                scale = Math.max(MIN_SCALE, scale - SCALE_STEP);
                repaint();
            });

            JButton resetViewButton = new JButton("Сбросить вид");
            resetViewButton.addActionListener(e -> {
                resetView();
                repaint();
            });

            controlPanel.add(thresholdLabel);
            controlPanel.add(thresholdSlider);
            controlPanel.add(groupsButton);
            controlPanel.add(addDocumentButton);
            controlPanel.add(refreshButton);
            controlPanel.add(viewTextButton);
            controlPanel.add(showAllConnectionsButton);
            controlPanel.add(new JSeparator(SwingConstants.VERTICAL));
            controlPanel.add(zoomInButton);
            controlPanel.add(zoomOutButton);
            controlPanel.add(resetViewButton);

            return controlPanel;
        }

        private String getDocumentTooltip(DocumentNode doc) {
            if (doc == null) {
                return null;
            }

            return String.format("<html><b>ID: %s</b><br>✎ Автор: %s<br>№ Номер: %s<br>📅 Дата: %s<br>🏢 Подразделение: %s<br>📄 Тип: %s</html>",
                    doc.id,
                    doc.author != null && !doc.author.isEmpty() ? doc.author : "—",
                    doc.number != null && !doc.number.isEmpty() ? doc.number : "—",
                    doc.date != null && !doc.date.isEmpty() ? doc.date : "—",
                    doc.subdivision != null && !doc.subdivision.isEmpty() ? doc.subdivision : "—",
                    doc.type != null && !doc.type.isEmpty() ? doc.type : "—");
        }

        private String getAddedDocumentTooltip(String docId) {
            return String.format("<html><b>ID: %s</b><br>✎ Автор: Добавленный документ<br>№ Номер: Внешний файл<br>📅 Дата: %s<br>🏢 Подразделение: —<br>📄 Тип: Внешний</html>",
                    docId, new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new java.util.Date()));
        }

        private void addNewDocument() {
            if (selectedDocument == null) {
                JOptionPane.showMessageDialog(this,
                        "Сначала выберите центральный документ из списка слева",
                        "Нет выбранного документа",
                        JOptionPane.WARNING_MESSAGE);
                return;
            }

            JFileChooser fileChooser = new JFileChooser();
            fileChooser.setDialogTitle("Выберите текстовый документ");
            fileChooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                    "Текстовые файлы", "txt", "text", "doc", "docx"));

            int result = fileChooser.showOpenDialog(this);
            if (result == JFileChooser.APPROVE_OPTION) {
                File selectedFile = fileChooser.getSelectedFile();

                String content = readFileContent(selectedFile);
                if (content == null || content.trim().isEmpty()) {
                    JOptionPane.showMessageDialog(this,
                            "Не удалось прочитать файл или файл пуст",
                            "Ошибка",
                            JOptionPane.ERROR_MESSAGE);
                    return;
                }

                JDialog loadingDialog = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), "Сравнение документа", true);
                loadingDialog.setSize(300, 100);
                loadingDialog.setLocationRelativeTo(this);
                JLabel loadingLabel = new JLabel("Сравнение документа с выбранным...", SwingConstants.CENTER);
                loadingDialog.add(loadingLabel);

                new Thread(() -> {
                    try {
                        double similarity = calculateSimilarityBetweenDocuments(selectedDocument.text, content);
                        int percentGroup = (int) Math.floor(similarity * 100);
                        String newDocId = "ADD_" + (nextAddedDocId++);

                        AddedDocument addedDoc = new AddedDocument(newDocId, content, similarity, percentGroup);
                        addedDocuments.add(addedDoc);

                        SwingUtilities.invokeLater(() -> {
                            loadingDialog.dispose();

                            String message = String.format(
                                    "Документ '%s' добавлен!\n\n" +
                                            "ID документа: %s\n" +
                                            "Схожесть с документом %s: %.1f%%\n" +
                                            "Группа схожести: %d%%\n\n" +
                                            "Документ отображается оранжевым цветом в дереве и списке.",
                                    selectedFile.getName(), newDocId, selectedDocument.id,
                                    similarity * 100, percentGroup);

                            JOptionPane.showMessageDialog(this, message,
                                    "Документ добавлен", JOptionPane.INFORMATION_MESSAGE);

                            updateDocumentList();
                            repaint();
                        });

                    } catch (Exception ex) {
                        SwingUtilities.invokeLater(() -> {
                            loadingDialog.dispose();
                            JOptionPane.showMessageDialog(this,
                                    "Ошибка при сравнении документов: " + ex.getMessage(),
                                    "Ошибка", JOptionPane.ERROR_MESSAGE);
                        });
                    }
                }).start();

                loadingDialog.setVisible(true);
            }
        }

        private String readFileContent(File file) {
            StringBuilder content = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    content.append(line).append(" ");
                }
                return content.toString();
            } catch (IOException e) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), "Windows-1251"))) {
                    String line;
                    content = new StringBuilder();
                    while ((line = reader.readLine()) != null) {
                        content.append(line).append(" ");
                    }
                    return content.toString();
                } catch (IOException ex) {
                    ex.printStackTrace();
                    return null;
                }
            }
        }

        private double calculateSimilarityBetweenDocuments(String doc1, String doc2) {
            String processed1 = preprocessText(doc1);
            String processed2 = preprocessText(doc2);

            String[] words1 = processed1.split("\\s+");
            String[] words2 = processed2.split("\\s+");

            int totalLength = 0;
            int totalWords = 0;
            for (String word : words1) {
                totalLength += word.length();
                totalWords++;
            }
            for (String word : words2) {
                totalLength += word.length();
                totalWords++;
            }
            int k = totalWords > 0 ? totalLength / totalWords : 3;
            k = Math.max(2, Math.min(k, 5));

            Set<String> shingles1 = generateShingles(doc1, k);
            Set<String> shingles2 = generateShingles(doc2, k);

            return calculateJaccardSimilarity(shingles1, shingles2);
        }

        class AddedDocument {
            String id;
            String text;
            double similarity;
            int percentGroup;
            int connectionCount;

            AddedDocument(String id, String text, double similarity, int percentGroup) {
                this.id = id;
                this.text = text;
                this.similarity = similarity;
                this.percentGroup = percentGroup;
                this.connectionCount = 1;
            }
        }

        private void showGroupsDialog() {
            if (selectedDocument == null) {
                JOptionPane.showMessageDialog(this,
                        "Сначала выберите документ из списка слева",
                        "Нет выбранного документа",
                        JOptionPane.WARNING_MESSAGE);
                return;
            }

            List<DocumentConnection> docConnections = connections.get(selectedDocument.id);
            if (docConnections == null) {
                docConnections = new ArrayList<>();
            }

            for (AddedDocument ad : addedDocuments) {
                if (!ad.id.equals(selectedDocument.id)) {
                    boolean exists = false;
                    for (DocumentConnection conn : docConnections) {
                        if (conn.targetId.equals(ad.id)) {
                            exists = true;
                            break;
                        }
                    }
                    if (!exists) {
                        DocumentConnection newConn = new DocumentConnection(ad.id, ad.similarity);
                        docConnections.add(newConn);
                    }
                }
            }

            if (docConnections.isEmpty()) {
                JOptionPane.showMessageDialog(this,
                        "У выбранного документа нет связей с другими документами",
                        "Нет связей",
                        JOptionPane.INFORMATION_MESSAGE);
                return;
            }

            Map<Integer, List<DocumentConnection>> groups = new TreeMap<>(Collections.reverseOrder());

            for (DocumentConnection conn : docConnections) {
                int percentGroup = (int) Math.floor(conn.similarity * 100);
                groups.computeIfAbsent(percentGroup, k -> new ArrayList<>()).add(conn);
            }

            JDialog groupsDialog = new JDialog((Frame) SwingUtilities.getWindowAncestor(this),
                    "Группы связей для документа " + selectedDocument.id, true);
            groupsDialog.setSize(550, 450);
            groupsDialog.setLocationRelativeTo(this);
            groupsDialog.setLayout(new BorderLayout());

            JTabbedPane tabbedPane = new JTabbedPane();

            for (Map.Entry<Integer, List<DocumentConnection>> entry : groups.entrySet()) {
                int percent = entry.getKey();
                List<DocumentConnection> connectionsInGroup = entry.getValue();

                JPanel groupPanel = new JPanel(new BorderLayout());
                groupPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

                JLabel infoLabel = new JLabel(String.format("Группа схожести: %d%%  (всего документов: %d)",
                        percent, connectionsInGroup.size()));
                infoLabel.setFont(new Font("Arial", Font.BOLD, 14));
                infoLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));

                DefaultListModel<String> listModel = new DefaultListModel<>();
                JList<String> documentsList = new JList<>(listModel);
                documentsList.setFont(new Font("Monospaced", Font.PLAIN, 12));
                documentsList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

                connectionsInGroup.sort((a, b) -> Double.compare(b.similarity, a.similarity));

                for (DocumentConnection conn : connectionsInGroup) {
                    boolean isAdded = false;
                    for (AddedDocument ad : addedDocuments) {
                        if (ad.id.equals(conn.targetId)) {
                            isAdded = true;
                            break;
                        }
                    }
                    String marker = isAdded ? " [ДОБАВЛЕН]" : "";
                    String docInfo = String.format("ID: %-8s | Схожесть: %.1f%%%s",
                            conn.targetId, conn.similarity * 100, marker);
                    listModel.addElement(docInfo);
                }

                documentsList.addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseClicked(MouseEvent e) {
                        if (e.getClickCount() == 2) {
                            int index = documentsList.locationToIndex(e.getPoint());
                            if (index >= 0) {
                                String selected = listModel.getElementAt(index);
                                String docId = selected.substring(selected.indexOf("ID: ") + 4,
                                        selected.indexOf(" |"));
                                DocumentNode targetDoc = allDocuments.stream()
                                        .filter(d -> d.id.equals(docId))
                                        .findFirst()
                                        .orElse(null);
                                if (targetDoc == null) {
                                    for (AddedDocument ad : addedDocuments) {
                                        if (ad.id.equals(docId)) {
                                            targetDoc = new DocumentNode(ad.id, ad.text);
                                            break;
                                        }
                                    }
                                }
                                if (targetDoc != null) {
                                    showDocumentText(targetDoc);
                                }
                            }
                        }
                    }
                });

                JScrollPane scrollPane = new JScrollPane(documentsList);
                scrollPane.setBorder(BorderFactory.createTitledBorder("Документы в группе"));

                JPanel actionPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));

                JButton showInTreeButton = new JButton("Показать в дереве");
                showInTreeButton.addActionListener(e -> {
                    if (!connectionsInGroup.isEmpty()) {
                        String firstDocId = connectionsInGroup.get(0).targetId;
                        DocumentNode targetDoc = allDocuments.stream()
                                .filter(d -> d.id.equals(firstDocId))
                                .findFirst()
                                .orElse(null);
                        if (targetDoc == null) {
                            for (AddedDocument ad : addedDocuments) {
                                if (ad.id.equals(firstDocId)) {
                                    targetDoc = new DocumentNode(ad.id, ad.text);
                                    break;
                                }
                            }
                        }
                        if (targetDoc != null) {
                            selectedDocument = targetDoc;
                            loadDocumentConnections(selectedDocument.id);
                            resetView();
                            repaint();
                            groupsDialog.dispose();
                        }
                    }
                });

                JButton selectAllButton = new JButton("Копировать все ID");
                selectAllButton.addActionListener(e -> {
                    StringBuilder sb = new StringBuilder();
                    for (DocumentConnection conn : connectionsInGroup) {
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(conn.targetId);
                    }
                    StringSelection stringSelection = new StringSelection(sb.toString());
                    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(stringSelection, null);
                    JOptionPane.showMessageDialog(groupsDialog,
                            "ID документов скопированы в буфер обмена",
                            "Скопировано",
                            JOptionPane.INFORMATION_MESSAGE);
                });

                actionPanel.add(showInTreeButton);
                actionPanel.add(selectAllButton);

                groupPanel.add(infoLabel, BorderLayout.NORTH);
                groupPanel.add(scrollPane, BorderLayout.CENTER);
                groupPanel.add(actionPanel, BorderLayout.SOUTH);

                tabbedPane.addTab(String.format("%d%% (%d)", percent, connectionsInGroup.size()), groupPanel);
            }

            groupsDialog.add(tabbedPane, BorderLayout.CENTER);

            JPanel bottomPanel = new JPanel();
            bottomPanel.setBorder(BorderFactory.createEmptyBorder(5, 10, 10, 10));
            JLabel totalLabel = new JLabel(String.format("Всего связей: %d | Групп: %d",
                    docConnections.size(), groups.size()));
            totalLabel.setFont(new Font("Arial", Font.PLAIN, 11));
            totalLabel.setForeground(Color.GRAY);
            bottomPanel.add(totalLabel);

            JButton closeButton = new JButton("Закрыть");
            closeButton.addActionListener(e -> groupsDialog.dispose());
            bottomPanel.add(closeButton);

            groupsDialog.add(bottomPanel, BorderLayout.SOUTH);
            groupsDialog.setVisible(true);
        }

        private void drawTree(Graphics2D g2d) {
            if (selectedDocument == null) {
                g2d.setColor(Color.GRAY);
                g2d.setFont(new Font("Arial", Font.BOLD, 16));
                String message = "Выберите документ из списка слева";
                FontMetrics fm = g2d.getFontMetrics();
                int x = (getWidth() - fm.stringWidth(message)) / 2;
                int y = getHeight() / 2;
                g2d.drawString(message, x, y);
                return;
            }

            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);

            int centerX = getWidth() / 2;
            int centerY = getHeight() / 3;

            boolean isSelectedAdded = false;
            for (AddedDocument ad : addedDocuments) {
                if (ad.id.equals(selectedDocument.id)) {
                    isSelectedAdded = true;
                    break;
                }
            }
            Color centerColor = isSelectedAdded ? new Color(255, 100, 100) : Color.BLUE;

            Rectangle centerRect = drawDocumentNode(g2d, selectedDocument, centerX, centerY, centerColor, true, isSelectedAdded);
            clickableAreas.put(centerRect, selectedDocument.id);

            String centerTooltip = getDocumentTooltip(selectedDocument);
            if (centerTooltip != null) {
                tooltipAreas.put(centerRect, centerTooltip);
            }

            List<DocumentConnection> docConnections = connections.get(selectedDocument.id);
            if (docConnections == null) {
                docConnections = new ArrayList<>();
            }

            for (AddedDocument ad : addedDocuments) {
                if (!ad.id.equals(selectedDocument.id)) {
                    boolean exists = false;
                    for (DocumentConnection conn : docConnections) {
                        if (conn.targetId.equals(ad.id)) {
                            exists = true;
                            break;
                        }
                    }
                    if (!exists) {
                        DocumentConnection newConn = new DocumentConnection(ad.id, ad.similarity);
                        docConnections.add(newConn);
                    }
                }
            }

            if (!docConnections.isEmpty()) {
                int maxConnections = Math.min(docConnections.size(),
                        (int)(8 * Math.sqrt(scale)));

                double angleStep = 2 * Math.PI / Math.min(docConnections.size(), maxConnections);
                double angle = 0;
                int connectionCount = Math.min(docConnections.size(), maxConnections);

                for (int i = 0; i < connectionCount; i++) {
                    DocumentConnection conn = docConnections.get(i);
                    int distance = (int)(400 * Math.sqrt(scale));
                    int targetX = centerX + (int)(distance * Math.cos(angle));
                    int targetY = centerY + (int)(300 * Math.sqrt(scale) * Math.sin(angle));

                    DocumentNode targetDoc = allDocuments.stream()
                            .filter(d -> d.id.equals(conn.targetId))
                            .findFirst()
                            .orElse(null);

                    boolean isTargetAdded = false;
                    if (targetDoc == null) {
                        for (AddedDocument ad : addedDocuments) {
                            if (ad.id.equals(conn.targetId)) {
                                targetDoc = new DocumentNode(ad.id, ad.text);
                                isTargetAdded = true;
                                break;
                            }
                        }
                    }

                    if (targetDoc != null) {
                        Color lineColor = getColorBySimilarity(conn.similarity);
                        g2d.setColor(lineColor);
                        g2d.setStroke(new BasicStroke((float)(3 / Math.sqrt(scale))));
                        g2d.drawLine(centerX + 60, centerY, targetX - 60, targetY);

                        drawArrow(g2d, centerX + 60, centerY, targetX - 60, targetY);

                        String percent = String.format("%.1f%%", conn.similarity * 100);
                        g2d.setColor(Color.BLACK);
                        g2d.setFont(new Font("Arial", Font.BOLD, (int)(12 / Math.sqrt(scale))));
                        int textX = (centerX + targetX) / 2 - 20;
                        int textY = (centerY + targetY) / 2;

                        FontMetrics fm = g2d.getFontMetrics();
                        int textWidth = fm.stringWidth(percent);
                        Rectangle percentRect = new Rectangle(textX - 5, textY - 20, textWidth + 10, 25);
                        clickableAreas.put(percentRect, targetDoc.id);

                        g2d.setColor(new Color(255, 255, 255, 200));
                        g2d.fillRoundRect(textX - 5, textY - 20, textWidth + 10, 25, 5, 5);
                        g2d.setColor(Color.DARK_GRAY);
                        g2d.drawRoundRect(textX - 5, textY - 20, textWidth + 10, 25, 5, 5);

                        g2d.setColor(Color.BLACK);
                        g2d.drawString(percent, textX, textY);

                        Color targetColor = isTargetAdded ? new Color(255, 200, 200) : lineColor;
                        Rectangle targetRect = drawDocumentNode(g2d, targetDoc, targetX, targetY, targetColor, false, isTargetAdded);
                        clickableAreas.put(targetRect, targetDoc.id);

                        String targetTooltip = isTargetAdded ?
                                getAddedDocumentTooltip(targetDoc.id) :
                                getDocumentTooltip(targetDoc);
                        if (targetTooltip != null) {
                            tooltipAreas.put(targetRect, targetTooltip);
                        }
                    }

                    angle += angleStep;
                }

                g2d.setColor(Color.DARK_GRAY);
                g2d.setFont(new Font("Arial", Font.PLAIN, 12));
                String info = String.format("Всего связей: %d (показано: %d)",
                        docConnections.size(), connectionCount);
                g2d.drawString(info, 20, getHeight() - 40);

                g2d.drawString(String.format("Масштаб: %.1fx", scale), getWidth() - 100, getHeight() - 40);
            } else {
                g2d.setColor(Color.GRAY);
                g2d.setFont(new Font("Arial", Font.ITALIC, 14));
                String message = "Нет связей с другими документами";
                FontMetrics fm = g2d.getFontMetrics();
                int x = (getWidth() - fm.stringWidth(message)) / 2;
                int y = centerY + 100;
                g2d.drawString(message, x, y);
            }
        }

        private Rectangle drawDocumentNode(Graphics2D g2d, DocumentNode doc,
                                           int x, int y, Color color, boolean isCenter, boolean isAdded) {
            int width = (int)(120 / Math.sqrt(scale));
            int height = (int)(40 / Math.sqrt(scale));
            int arc = (int)(15 / Math.sqrt(scale));

            width = Math.max(width, 80);
            height = Math.max(height, 30);
            arc = Math.max(arc, 10);

            Rectangle rect = new Rectangle(x - width/2, y - height/2, width, height);

            g2d.setColor(new Color(0, 0, 0, 50));
            g2d.fillRoundRect(x - width/2 + 3, y - height/2 + 3, width, height, arc, arc);

            g2d.setColor(color);
            g2d.fillRoundRect(x - width/2, y - height/2, width, height, arc, arc);

            if (isAdded) {
                g2d.setColor(new Color(255, 100, 100));
                g2d.setStroke(new BasicStroke((float)(2 / Math.sqrt(scale))));
                g2d.drawRoundRect(x - width/2 - 2, y - height/2 - 2, width + 4, height + 4, arc + 2, arc + 2);
            }

            g2d.setColor(Color.BLACK);
            g2d.setStroke(new BasicStroke((float)(1 / Math.sqrt(scale))));
            g2d.drawRoundRect(x - width/2, y - height/2, width, height, arc, arc);

            g2d.setColor(Color.WHITE);
            int fontSize = isCenter ? (int)(14 / Math.sqrt(scale)) : (int)(12 / Math.sqrt(scale));
            fontSize = Math.max(fontSize, 8);
            g2d.setFont(new Font("Arial", Font.BOLD, fontSize));

            String displayId = doc.id;
            FontMetrics fm = g2d.getFontMetrics();
            int idWidth = fm.stringWidth(displayId);
            g2d.drawString(displayId, x - idWidth/2, y);

            return rect;
        }

        private void drawArrow(Graphics2D g2d, int x1, int y1, int x2, int y2) {
            int arrowSize = (int)(10 / Math.sqrt(scale));
            arrowSize = Math.max(arrowSize, 5);

            double angle = Math.atan2(y2 - y1, x2 - x1);

            int x3 = (int)(x2 - arrowSize * Math.cos(angle - Math.PI/6));
            int y3 = (int)(y2 - arrowSize * Math.sin(angle - Math.PI/6));
            int x4 = (int)(x2 - arrowSize * Math.cos(angle + Math.PI/6));
            int y4 = (int)(y2 - arrowSize * Math.sin(angle + Math.PI/6));

            g2d.drawLine(x2, y2, x3, y3);
            g2d.drawLine(x2, y2, x4, y4);
        }

        private void drawSimilarityLegend(Graphics2D g2d) {
            int legendX = 20;
            int legendY = 20;
            int boxSize = (int)(15 / Math.sqrt(scale));
            boxSize = Math.max(boxSize, 10);
            int spacing = (int)(25 / Math.sqrt(scale));
            spacing = Math.max(spacing, 20);

            g2d.setColor(Color.BLACK);
            int legendFontSize = Math.max((int)(12 / Math.sqrt(scale)), 10);
            g2d.setFont(new Font("Arial", Font.BOLD, legendFontSize));
            g2d.drawString("Легенда схожести:", legendX, legendY);

            String[] labels = {"Высокая (>80%)", "Средняя (60-80%)",
                    "Низкая (40-60%)", "Очень низкая (<40%)"};
            Color[] colors = {new Color(0, 150, 0), new Color(0, 200, 0),
                    new Color(255, 165, 0), new Color(200, 0, 0)};

            for (int i = 0; i < labels.length; i++) {
                g2d.setColor(colors[i]);
                g2d.fillRect(legendX, legendY + 10 + i * spacing, boxSize, boxSize);
                g2d.setColor(Color.BLACK);
                int labelFontSize = Math.max((int)(11 / Math.sqrt(scale)), 9);
                g2d.setFont(new Font("Arial", Font.PLAIN, labelFontSize));
                g2d.drawString(labels[i], legendX + boxSize + 5,
                        legendY + 10 + i * spacing + boxSize - 2);
            }
        }

        private Color getColorBySimilarity(double similarity) {
            if (similarity > 0.8) return new Color(0, 150, 0);
            if (similarity > 0.6) return new Color(0, 200, 0);
            if (similarity > 0.4) return new Color(255, 165, 0);
            return new Color(200, 0, 0);
        }

        private String getConnectionsInfo(String docId) {
            List<DocumentConnection> conns = connections.get(docId);
            if (conns != null) {
                return conns.size() + " связей";
            }
            return "0 связей";
        }

        public void setDocuments(List<DocumentNode> docs) {
            this.allDocuments = docs;
            this.filteredDocuments = new ArrayList<>(docs);
            updateFilterInfo();
            updateDocumentList();
        }

        private void applyFilters() {
            filteredDocuments.clear();

            for (DocumentNode doc : allDocuments) {
                int count = documentConnectionCounts.getOrDefault(doc.id, 0);

                if (matchesConnectionFilters(count)) {
                    filteredDocuments.add(doc);
                }
            }

            for (AddedDocument ad : addedDocuments) {
                int count = ad.connectionCount;
                if (matchesConnectionFilters(count)) {
                    boolean exists = false;
                    for (DocumentNode doc : filteredDocuments) {
                        if (doc.id.equals(ad.id)) {
                            exists = true;
                            break;
                        }
                    }
                    if (!exists) {
                        DocumentNode addedNode = new DocumentNode(ad.id, ad.text);
                        addedNode.hasConnections = count > 0;
                        addedNode.connectionCount = count;
                        addedNode.author = "Добавленный документ";
                        addedNode.number = "Внешний файл";
                        addedNode.date = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new java.util.Date());
                        addedNode.subdivision = "—";
                        addedNode.type = "Внешний";
                        filteredDocuments.add(addedNode);
                    }
                }
            }

            updateDocumentList();
            updateFilterInfo();
        }

        private boolean matchesConnectionFilters(int connectionCount) {
            if (connectionCount > 5) {
                return showManyConnections;
            } else if (connectionCount > 2) {
                return showMediumConnections;
            } else if (connectionCount > 0) {
                return showFewConnections;
            } else {
                return showNoConnections;
            }
        }

        private void updateDocumentList() {
            listModel.clear();
            for (DocumentNode doc : filteredDocuments) {
                listModel.addElement(doc.id);
            }
            for (AddedDocument ad : addedDocuments) {
                boolean exists = false;
                for (int i = 0; i < listModel.size(); i++) {
                    if (listModel.get(i).equals(ad.id)) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    listModel.addElement(ad.id);
                }
            }

            if (selectedDocument != null) {
                boolean stillInList = filteredDocuments.stream()
                        .anyMatch(doc -> doc.id.equals(selectedDocument.id));
                if (!stillInList) {
                    for (AddedDocument ad : addedDocuments) {
                        if (ad.id.equals(selectedDocument.id)) {
                            stillInList = true;
                            break;
                        }
                    }
                }
                if (!stillInList) {
                    selectedDocument = null;
                }
            }

            documentList.repaint();
        }

        private void updateFilterInfo() {
            int totalDocs = allDocuments.size() + addedDocuments.size();
            int filteredDocs = filteredDocuments.size() + addedDocuments.size();
            int docsWithConnections = 0;

            for (DocumentNode doc : allDocuments) {
                if (documentConnectionCounts.getOrDefault(doc.id, 0) > 0) {
                    docsWithConnections++;
                }
            }
            for (AddedDocument ad : addedDocuments) {
                if (ad.connectionCount > 0) {
                    docsWithConnections++;
                }
            }

            StringBuilder filterStatus = new StringBuilder();
            filterStatus.append("Активные фильтры: ");

            List<String> activeFilters = new ArrayList<>();
            if (showManyConnections) activeFilters.add("Много");
            if (showMediumConnections) activeFilters.add("Средние");
            if (showFewConnections) activeFilters.add("Мало");
            if (showNoConnections) activeFilters.add("Без связей");

            if (activeFilters.isEmpty()) {
                filterStatus.append("НЕТ (ничего не выбрано)");
            } else {
                filterStatus.append(String.join(", ", activeFilters));
            }

            String info = String.format("%s | Всего: %d, Показано: %d, Со связями: %d",
                    filterStatus.toString(), totalDocs, filteredDocs, docsWithConnections);

            if (filterInfoLabel != null) {
                filterInfoLabel.setText(info);
            }
        }

        public void loadConnectionsForAllDocuments() {
            documentConnectionCounts.clear();
            Set<String> processedConnections = new HashSet<>();

            try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD)) {
                String query = "SELECT first_id, second_id FROM tbl_shingl_cc WHERE percent >= ?";
                try (PreparedStatement pstmt = conn.prepareStatement(query)) {
                    pstmt.setDouble(1, connectionThreshold);
                    ResultSet rs = pstmt.executeQuery();

                    while (rs.next()) {
                        String firstId = String.valueOf(rs.getInt("first_id"));
                        String secondId = String.valueOf(rs.getInt("second_id"));

                        String connectionKey = firstId.compareTo(secondId) < 0 ?
                                firstId + "-" + secondId : secondId + "-" + firstId;

                        if (processedConnections.add(connectionKey)) {
                            documentConnectionCounts.put(firstId,
                                    documentConnectionCounts.getOrDefault(firstId, 0) + 1);
                            documentConnectionCounts.put(secondId,
                                    documentConnectionCounts.getOrDefault(secondId, 0) + 1);
                        }
                    }
                }

                for (DocumentNode doc : allDocuments) {
                    int count = documentConnectionCounts.getOrDefault(doc.id, 0);
                    doc.hasConnections = count > 0;
                    doc.connectionCount = count;
                }

                applyFilters();

            } catch (SQLException e) {
                e.printStackTrace();
            }
        }

        private void loadDocumentConnections(String docId) {
            Map<String, Double> connectionMap = new HashMap<>();

            try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD)) {
                String query = "SELECT first_id, second_id, percent FROM tbl_shingl_cc " +
                        "WHERE (first_id = CAST(? AS INTEGER) OR second_id = CAST(? AS INTEGER)) AND percent >= ? " +
                        "ORDER BY percent DESC";

                try (PreparedStatement pstmt = conn.prepareStatement(query)) {
                    pstmt.setString(1, docId);
                    pstmt.setString(2, docId);
                    pstmt.setDouble(3, connectionThreshold);

                    ResultSet rs = pstmt.executeQuery();

                    while (rs.next()) {
                        String firstId = String.valueOf(rs.getInt("first_id"));
                        String secondId = String.valueOf(rs.getInt("second_id"));
                        double similarity = rs.getDouble("percent");

                        String targetId = firstId.equals(docId) ? secondId : firstId;

                        if (!connectionMap.containsKey(targetId) || similarity > connectionMap.get(targetId)) {
                            connectionMap.put(targetId, similarity);
                        }
                    }
                }
            } catch (SQLException e) {
                e.printStackTrace();
                JOptionPane.showMessageDialog(this,
                        "Ошибка загрузки связей: " + e.getMessage(),
                        "Ошибка", JOptionPane.ERROR_MESSAGE);
            } catch (NumberFormatException e) {
            }

            for (AddedDocument ad : addedDocuments) {
                if (ad.id.equals(docId)) {
                    if (selectedDocument != null && !selectedDocument.id.equals(docId)) {
                        connectionMap.put(selectedDocument.id, ad.similarity);
                    }
                } else {
                    if (selectedDocument != null && selectedDocument.id.equals(docId)) {
                        connectionMap.put(ad.id, ad.similarity);
                    }
                }
            }

            List<DocumentConnection> conns = connectionMap.entrySet().stream()
                    .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                    .map(entry -> new DocumentConnection(entry.getKey(), entry.getValue()))
                    .collect(Collectors.toList());

            connections.put(docId, conns);
        }

        private void showDocumentText(DocumentNode doc) {
            JTextArea textArea = new JTextArea(doc.text);
            textArea.setEditable(false);
            textArea.setLineWrap(true);
            textArea.setWrapStyleWord(true);
            textArea.setFont(new Font("Monospaced", Font.PLAIN, 12));

            JScrollPane scrollPane = new JScrollPane(textArea);
            scrollPane.setPreferredSize(new Dimension(600, 400));

            JOptionPane.showMessageDialog(this, scrollPane,
                    "Содержание документа ID: " + doc.id, JOptionPane.INFORMATION_MESSAGE);
        }

        private void showAllConnectionsReport() {
            StringBuilder report = new StringBuilder();
            report.append("Отчет по связям документов (порог: ").append((int)(connectionThreshold * 100)).append("%)\n");
            report.append("=".repeat(50)).append("\n\n");

            List<Map.Entry<String, Integer>> sortedDocs = new ArrayList<>(documentConnectionCounts.entrySet());
            sortedDocs.sort((a, b) -> b.getValue().compareTo(a.getValue()));

            int totalConnections = 0;
            int docsWithConnections = 0;

            for (Map.Entry<String, Integer> entry : sortedDocs) {
                if (entry.getValue() > 0) {
                    report.append("Документ ID: ").append(entry.getKey())
                            .append(" - ").append(entry.getValue()).append(" связей\n");
                    totalConnections += entry.getValue();
                    docsWithConnections++;
                }
            }

            if (!addedDocuments.isEmpty()) {
                report.append("\n").append("=".repeat(50)).append("\n");
                report.append("ДОБАВЛЕННЫЕ ДОКУМЕНТЫ:\n");
                for (AddedDocument ad : addedDocuments) {
                    report.append("ID: ").append(ad.id)
                            .append(" | Схожесть с ").append(selectedDocument != null ? selectedDocument.id : "?")
                            .append(": ").append(String.format("%.1f%%", ad.similarity * 100)).append("\n");
                }
            }

            report.append("\n").append("=".repeat(50)).append("\n");
            report.append("Итого:\n");
            report.append("• Всего документов: ").append(allDocuments.size() + addedDocuments.size()).append("\n");
            report.append("• Документов со связями: ").append(docsWithConnections).append("\n");
            report.append("• Документов без связей: ").append((allDocuments.size() + addedDocuments.size()) - docsWithConnections).append("\n");
            report.append("• Всего связей: ").append(totalConnections + addedDocuments.size()).append("\n");
            report.append("• Среднее количество связей: ").append(docsWithConnections > 0 ?
                    String.format("%.2f", (double)(totalConnections + addedDocuments.size()) / docsWithConnections) : "0").append("\n");

            JTextArea reportArea = new JTextArea(report.toString());
            reportArea.setEditable(false);
            reportArea.setFont(new Font("Monospaced", Font.PLAIN, 12));

            JScrollPane scrollPane = new JScrollPane(reportArea);
            scrollPane.setPreferredSize(new Dimension(500, 400));

            JOptionPane.showMessageDialog(this, scrollPane,
                    "Отчет по связям документов", JOptionPane.INFORMATION_MESSAGE);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(800, 600);
        }
    }
}