package com.ieufind;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.time.LocalDate;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

// JUnit tests of IEUFind. Every test uses its own empty database.
public class IEUFindTest {

    private static final double DELTA = 0.0001;
    private static final String ANSWER = "Pikachu";

    // JUnit creates an empty folder before each test and deletes it after
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private SimilarityStrategy calculator;
    private LocalDate today;

    @Before
    public void setUp() throws Exception {
        DatabaseManager.setDatabasePath(new File(folder.getRoot(), "test.db").toPath());
        DatabaseManager.createAllTables();
        calculator = new WeightedSimilarityCalculator();
        today = LocalDate.now();
    }

    // Creates a report with the given values
    private static Report createReport(Report.Type type, int userId, String name, String category,
                                       String color, String brand, String location,
                                       LocalDate date, String description) {
        Report report = Report.create(type);
        report.setUserId(userId);
        report.setItemName(name);
        report.setCategory(category);
        report.setColor(color);
        report.setBrand(brand);
        report.setLocation(location);
        report.setItemDate(date);
        report.setDescription(description);
        return report;
    }

    // The same black iPhone is used in most tests
    private static Report blackIphone(Report.Type type, int userId) {
        Report report = createReport(type, userId, "iPhone 13", "Electronics", "Black", "Apple",
                "Library", LocalDate.now(), "black phone with a blue case");
        report.setSecurityQuestion("Which sticker is on the back?");
        report.setSecurityAnswer(ANSWER);
        return report;
    }

    // Alice loses the phone, Bob finds it. Returns the id of the match.
    private int createMatch(int aliceId, int bobId) throws Exception {
        Report lost = blackIphone(Report.Type.LOST, aliceId);
        DatabaseManager.addReport(lost);
        DatabaseManager.findMatches(lost, calculator);

        Report found = blackIphone(Report.Type.FOUND, bobId);
        DatabaseManager.addReport(found);
        DatabaseManager.findMatches(found, calculator);

        assertEquals(1, DatabaseManager.getMatchesForUser(aliceId).size());
        return DatabaseManager.getMatchesForUser(aliceId).get(0).getId();
    }

    // ==================== SIMILARITY ====================

    @Test
    public void testSimilarReportsPassThreshold() {
        Report lost = blackIphone(Report.Type.LOST, 1);
        // Same phone, written a bit differently and found 2 days later
        Report found = createReport(Report.Type.FOUND, 2, "iphone", "electronics",
                "black", "APPLE", "Cafeteria", today.plusDays(2), "phone with blue case");

        double score = calculator.calculate(lost, found);
        assertTrue(score >= calculator.getThreshold());
    }

    @Test
    public void testDifferentReportsGiveZero() {
        Report lost = blackIphone(Report.Type.LOST, 1);
        Report found = createReport(Report.Type.FOUND, 2, "Water bottle", "Other",
                "Red", "Stanley", "Sports Center", today.plusDays(20), "big red bottle");

        assertEquals(0.0, calculator.calculate(lost, found), DELTA);
    }

    @Test
    public void testTurkishLettersAreNormalized() {
        assertEquals(1.0, WeightedSimilarityCalculator.fieldSimilarity("İSTANBUL", "istanbul"), DELTA);
        assertEquals(1.0, WeightedSimilarityCalculator.fieldSimilarity("Kütüphane", "kutuphane"), DELTA);
    }

    @Test
    public void testDateSimilarity() {
        assertEquals(1.0, WeightedSimilarityCalculator.dateSimilarity(today, today), DELTA);
        // Found before it was lost: not possible
        assertEquals(0.0, WeightedSimilarityCalculator.dateSimilarity(today, today.minusDays(1)), DELTA);
    }

    // ==================== REPORTS ====================

    @Test(expected = IllegalArgumentException.class)
    public void testEmptyNameIsInvalid() {
        Report report = blackIphone(Report.Type.LOST, 1);
        report.setItemName("");
        report.validate();
    }

    @Test(expected = IllegalArgumentException.class)
    public void testFoundReportNeedsSecurityQuestion() {
        Report found = blackIphone(Report.Type.FOUND, 1);
        found.setSecurityQuestion("");
        found.validate();
    }

    // ==================== USERS ====================

    @Test
    public void testRegisterAndLogin() throws Exception {
        DatabaseManager.register("batuhan", "batuhan@ieu.edu.tr", "1234");

        User user = DatabaseManager.login("batuhan@ieu.edu.tr", "1234");
        assertNotNull(user);
        assertEquals("batuhan", user.getUsername());

        assertNull(DatabaseManager.login("batuhan@ieu.edu.tr", "wrong"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testDuplicateEmail() throws Exception {
        DatabaseManager.register("batuhan", "batuhan@ieu.edu.tr", "1234");
        DatabaseManager.register("murat", "batuhan@ieu.edu.tr", "1234");
    }

    // ==================== MATCHING ====================

    @Test
    public void testAcceptMatchWithCorrectAnswer() throws Exception {
        User alice = DatabaseManager.register("alice", "alice@ieu.edu.tr", "1234");
        User bob = DatabaseManager.register("bob", "bob@ieu.edu.tr", "1234");
        int matchId = createMatch(alice.getId(), bob.getId());

        DatabaseManager.acceptMatch(matchId, alice.getId(), ANSWER);

        Match match = DatabaseManager.getMatchById(matchId);
        assertEquals(Match.Status.ACCEPTED, match.getStatus());
        assertEquals(Report.Status.MATCHED, match.getLostReport().getStatus());
    }

    @Test
    public void testThreeWrongAnswersRejectTheMatch() throws Exception {
        User alice = DatabaseManager.register("alice", "alice@ieu.edu.tr", "1234");
        User bob = DatabaseManager.register("bob", "bob@ieu.edu.tr", "1234");
        int matchId = createMatch(alice.getId(), bob.getId());

        for (int i = 1; i <= 2; i++) {
            try {
                DatabaseManager.acceptMatch(matchId, alice.getId(), "wrong");
                fail("Expected a wrong answer error");
            } catch (IllegalArgumentException e) {
                // still PENDING, the user can try again
            }
        }
        // 3rd wrong answer: the match is rejected
        DatabaseManager.acceptMatch(matchId, alice.getId(), "wrong");
        assertEquals(Match.Status.REJECTED, DatabaseManager.getMatchById(matchId).getStatus());
    }
}
