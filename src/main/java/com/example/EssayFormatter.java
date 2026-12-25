package com.example;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;
import java.util.UUID;

import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;

public class EssayFormatter {

    private static final Scanner IN = new Scanner(System.in);

    public static void main(String[] args) {

        String name = ask("Please enter your name:");

        String email = ask("Please enter your email:")
                .trim().toLowerCase();

        List<String> header;

        do {
            header = createHeader();

            System.out.println(
                    "Your header will look like this:\n\n"
                    + String.join("\n", header));

        } while (!yes("Does this header look correct?"));

        String filePath = writeDocument(header);

        if (filePath != null) {
            saveToDatabase(name, email, filePath);
        }
    }

    // Ask the user a question
    private static String ask(String prompt) {
        System.out.println(prompt);
        return IN.nextLine();
    }

    // Handle Yes or No questions
    private static boolean yes(String prompt) {
        return ask(prompt + " (Yes or No)")
                .trim().equalsIgnoreCase("Yes");
    }

    // Create the essay header
    private static List<String> createHeader() {

        List<String> header = new ArrayList<>();

        header.add(ask("Please submit your name:"));
        header.add(ask("Please submit professor name:"));
        header.add(ask("Please submit class name:"));

        if (yes("Would you like to use today's date?")) {

            DateTimeFormatter format =
                    DateTimeFormatter.ofPattern(
                            "d MMMM yyyy", Locale.US);

            header.add(LocalDate.now().format(format));

        } else {
            header.add(ask("Please enter desired date:"));
        }

        header.add(ask("Please submit a title for your essay:"));

        return header;
    }

    // Read either a Word document or a text file
    private static List<String> readEssay(String sourcePath)
            throws IOException {

        List<String> essay = new ArrayList<>();

        sourcePath = sourcePath.trim();

        if (sourcePath.startsWith("\"")
                && sourcePath.endsWith("\"")) {

            sourcePath = sourcePath.substring(
                    1, sourcePath.length() - 1);
        }

        Path path = Path.of(sourcePath);

        if (sourcePath.toLowerCase(Locale.ROOT)
                .endsWith(".docx")) {

            try (InputStream input = Files.newInputStream(path);
                 XWPFDocument source = new XWPFDocument(input)) {

                for (XWPFParagraph paragraph :
                        source.getParagraphs()) {

                    essay.add(paragraph.getText());
                }
            }

        } else if (sourcePath.toLowerCase(Locale.ROOT)
                .endsWith(".txt")) {

            essay.addAll(Files.readAllLines(path));

        } else {

            throw new IOException(
                    "Please provide a .txt or .docx file.");
        }

        return essay;
    }

    // Generate the final Word document
    private static String writeDocument(List<String> header) {

        String fileName = ask(
                "What would you like to name your file?").trim();

        if (!fileName.toLowerCase().endsWith(".docx")) {
            fileName += ".docx";
        }

        String sourcePath = ask(
                "Please enter the path of your essay file to copy from:");

        List<String> essay;

        try {

            essay = readEssay(sourcePath);

        } catch (IOException e) {

            System.out.println(
                    "Could not read the essay: " + e.getMessage());

            return null;
        }

        // AI integration
        if (yes("Send the essay to an AI service for a formatting review?")) {

            reviewEssay(essay);
        }

        List<String> citations = collectCitations();

        try (XWPFDocument doc = new XWPFDocument()) {

            // Add name, professor, class and date
            for (int i = 0; i < 4; i++) {

                addParagraph(
                        doc,
                        header.get(i),
                        ParagraphAlignment.LEFT,
                        0);
            }

            // Center the essay title
            addParagraph(
                    doc,
                    header.get(4),
                    ParagraphAlignment.CENTER,
                    0);

            // Add essay paragraphs
            for (String line : essay) {

                if (!line.isBlank()) {

                    addParagraph(
                            doc,
                            line.strip(),
                            ParagraphAlignment.LEFT,
                            720);
                }
            }

            // Add Works Cited
            if (!citations.isEmpty()) {

                addParagraph(
                        doc,
                        "Works Cited",
                        ParagraphAlignment.CENTER,
                        0);

                for (String citation : citations) {

                    addParagraph(
                            doc,
                            citation,
                            ParagraphAlignment.LEFT,
                            0);
                }
            }

            // Save the Word document
            try (FileOutputStream out =
                         new FileOutputStream(fileName)) {

                doc.write(out);
            }

            System.out.println(
                    "Word document written to: " + fileName);

            return Path.of(fileName)
                    .toAbsolutePath().toString();

        } catch (IOException e) {

            System.out.println(
                    "Could not write document: " + e.getMessage());

            return null;
        }
    }

    // Send essay to OpenAI and review suggestions
    private static void reviewEssay(List<String> essay) {

        try {

            System.out.println("Reviewing essay with AI...");

            List<AIReviewer.Suggestion> suggestions =
                    new AIReviewer().review(essay);

            if (suggestions.isEmpty()) {

                System.out.println("No corrections suggested.");
                return;
            }

            System.out.println(
                    "AI found " + suggestions.size() + " suggestions.");

            for (AIReviewer.Suggestion s : suggestions) {

                System.out.printf(
                        """

                        Line %d [%s]
                        Current:   %s
                        Suggested: %s
                        Why:       %s
                        """,
                        s.line(),
                        s.category(),
                        s.original(),
                        s.suggested(),
                        s.explanation());

                // Ask permission before applying corrections
                if (yes("Apply this correction?")) {

                    if (s.line() < 1 || s.line() > essay.size()) {
                        System.out.println("Invalid line number.");
                        continue;
                    }

                    String line = essay.get(s.line() - 1);

                    int at = line.indexOf(s.original());

                    if (at < 0
                            || at != line.lastIndexOf(s.original())) {

                        System.out.println(
                                "Skipped: original text changed "
                                + "or is ambiguous.");

                    } else {

                        String corrected =
                                line.substring(0, at)
                                + s.suggested()
                                + line.substring(
                                        at + s.original().length());

                        essay.set(s.line() - 1, corrected);

                        System.out.println("Correction applied.");
                    }

                } else {

                    System.out.println("Correction rejected.");
                }
            }

        } catch (AIReviewer.ReviewException e) {

            System.out.println(
                    "AI review unavailable: " + e.getMessage());

            System.out.println("Continuing without AI review.");
        }
    }

    // Collect citations from the user
    private static List<String> collectCitations() {

        List<String> citations = new ArrayList<>();

        boolean more = yes("Would you like to add citations?");

        while (more) {

            String author = ask(
                    "Author's name (Last name, First name):");

            String title = ask("Title of your website:");

            String publisher = ask("Publisher of your website:");

            String date = ask("Publish date:");

            String link = ask("Link to your reference:");

            citations.add(
                    author + ". \"" + title + ".\" "
                    + publisher + ", " + date + ", " + link + ".");

            more = yes("Would you like to add another citation?");
        }

        return citations;
    }

    // Apply basic MLA paragraph formatting
    private static void addParagraph(
            XWPFDocument doc,
            String text,
            ParagraphAlignment alignment,
            int firstLineIndent) {

        XWPFParagraph paragraph = doc.createParagraph();

        paragraph.setAlignment(alignment);

        paragraph.setSpacingBetween(2.0);

        paragraph.setSpacingAfter(0);

        paragraph.setFirstLineIndent(firstLineIndent);

        XWPFRun run = paragraph.createRun();

        run.setFontSize(12);

        run.setFontFamily("Times New Roman");

        run.setText(text);
    }

    // Save user and essay information to MySQL
    private static void saveToDatabase(
            String name, String email, String filePath) {

        String url = env(
                "DB_URL",
                "jdbc:mysql://localhost:3306/EssayFormatterDatabase");

        String user = env("DB_USER", "root");

        String password = env("DB_PASSWORD", "");

        try (Connection con =
                     DriverManager.getConnection(
                             url, user, password)) {

            con.setAutoCommit(false);

            try {

                // Insert user, or keep existing user with same email
                String insertUser =
                        "INSERT INTO USERS (userid, name, email) "
                        + "VALUES (?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE userid = userid";

                try (PreparedStatement statement =
                             con.prepareStatement(insertUser)) {

                    statement.setString(
                            1, UUID.randomUUID().toString());

                    statement.setString(2, name);

                    statement.setString(3, email);

                    statement.executeUpdate();
                }

                // Insert essay using the user's existing ID
                String insertEssay =
                        "INSERT INTO ESSAYS (userid, fileName) "
                        + "SELECT userid, ? FROM USERS WHERE email = ?";

                try (PreparedStatement statement =
                             con.prepareStatement(insertEssay)) {

                    statement.setString(1, filePath);

                    statement.setString(2, email);

                    if (statement.executeUpdate() != 1) {
                        throw new SQLException(
                                "Could not save essay record.");
                    }
                }

                con.commit();

                System.out.println("Saved to the database.");

            } catch (SQLException e) {

                con.rollback();

                throw e;
            }

        } catch (SQLException e) {

            System.out.println(
                    "Database error: " + e.getMessage());

            System.out.println(
                    "Your Word document was still created.");
        }
    }

    // Retrieve environment variables
    private static String env(String key, String fallback) {

        return System.getenv().getOrDefault(key, fallback);
    }
}