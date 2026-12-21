package com.ieufind;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;

public class DatabaseManager {

    private Path databasePath;

    // Used to normalize the security answer before it is hashed
    private WeightedSimilarityCalculator calculator = new WeightedSimilarityCalculator();

    // Uses the normal database file data/ieufind.db
    public DatabaseManager() {
        this(Path.of("data", "ieufind.db"));
    }

    // Lets the tests use a separate database file
    public DatabaseManager(Path databasePath) {
        this.databasePath = databasePath;
    }

    public Path getDatabasePath() {
        return databasePath;
    }

    public Connection getConnection()
            throws SQLException {

        try {
            Path parent = databasePath.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (java.io.IOException e) {
            throw new SQLException(
                    "Could not create database directory.", e);
        }

        String databaseUrl = "jdbc:sqlite:" + databasePath.toAbsolutePath();
        Connection connection = DriverManager.getConnection(databaseUrl);

        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
        } catch (SQLException e) {
            connection.close();
            throw e;
        }

        return connection;
    }

    // Creates all tables. Order matters because of the foreign keys.
    public void createAllTables() throws SQLException {
        createUsersTable();
        createItemsTable();
        createMatchesTable();
        createNotificationsTable();
    }

    public void createUsersTable() throws SQLException {

        String sql = "CREATE TABLE IF NOT EXISTS users (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "username TEXT NOT NULL UNIQUE, " +
                "email TEXT NOT NULL UNIQUE, " +
                "password TEXT NOT NULL)";

        try (Connection connection = getConnection();
             Statement statement = connection.createStatement()) {

            statement.execute(sql);
            System.out.println("Users table created!");

        }
    }

    public void createItemsTable() throws SQLException {

        String sql = "CREATE TABLE IF NOT EXISTS items (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "user_id INTEGER NOT NULL, " +
                "item_name TEXT NOT NULL, " +
                "category TEXT, " +
                "color TEXT, " +
                "brand TEXT, " +
                "location TEXT, " +
                "item_date TEXT, " +
                "description TEXT, " +
                "report_type TEXT NOT NULL CHECK (report_type IN ('LOST', 'FOUND')), " +
                "status TEXT NOT NULL DEFAULT 'OPEN' " +
                "CHECK (status IN ('OPEN', 'MATCHED', 'RETURNED')), " +
                "security_question TEXT, " +
                "security_answer TEXT, " +
                "FOREIGN KEY (user_id) REFERENCES users(id))";

        try (Connection connection = getConnection();
             Statement statement = connection.createStatement()) {

            statement.execute(sql);
            System.out.println("Items table created!");

        }
    }

    public void createMatchesTable() throws SQLException {

        String sql = "CREATE TABLE IF NOT EXISTS matches (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "lost_item_id INTEGER NOT NULL, " +
                "found_item_id INTEGER NOT NULL, " +
                "similarity_score REAL NOT NULL, " +
                "status TEXT NOT NULL DEFAULT 'PENDING' " +
                "CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED')), " +
                "wrong_attempts INTEGER NOT NULL DEFAULT 0, " +
                "UNIQUE (lost_item_id, found_item_id), " +
                "FOREIGN KEY (lost_item_id) REFERENCES items(id), " +
                "FOREIGN KEY (found_item_id) REFERENCES items(id))";

        try (Connection connection = getConnection();
             Statement statement = connection.createStatement()) {

            statement.execute(sql);
            System.out.println("Matches table created!");

        }
    }
    public void createNotificationsTable() throws SQLException {

        String sql = "CREATE TABLE IF NOT EXISTS notifications (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "user_id INTEGER NOT NULL, " +
                "match_id INTEGER, " +
                "message TEXT NOT NULL, " +
                "is_read INTEGER NOT NULL DEFAULT 0, " +
                "FOREIGN KEY (user_id) REFERENCES users(id), " +
                "FOREIGN KEY (match_id) REFERENCES matches(id))";

        try (Connection connection = getConnection();
             Statement statement = connection.createStatement()) {

            statement.execute(sql);
            System.out.println("Notifications table created!");
        }
    }

    // ==================== USER METHODS ====================

    // Saves a new user and returns it with its new id
    public User addUser(User user) throws SQLException {

        String sql = "INSERT INTO users (username, email, password) VALUES (?, ?, ?)";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     sql, Statement.RETURN_GENERATED_KEYS)) {

            statement.setString(1, user.getUsername());
            statement.setString(2, user.getEmail());
            statement.setString(3, user.getPassword());
            statement.executeUpdate();

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    int newId = keys.getInt(1);
                    return new User(newId, user.getUsername(),
                            user.getEmail(), user.getPassword());
                }
            }
        }

        throw new SQLException("User could not be saved.");
    }

    // Finds a user by email, returns null if there is no such user
    public User findByEmail(String email) throws SQLException {

        String sql = "SELECT id, username, email, password FROM users WHERE email = ?";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, email);

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return new User(
                            result.getInt("id"),
                            result.getString("username"),
                            result.getString("email"),
                            result.getString("password"));
                }
            }
        }

        return null;
    }

    // Finds a user by id, returns null if there is no such user
    public User findById(int id) throws SQLException {

        String sql = "SELECT id, username, email, password FROM users WHERE id = ?";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, id);

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return new User(
                            result.getInt("id"),
                            result.getString("username"),
                            result.getString("email"),
                            result.getString("password"));
                }
            }
        }

        return null;
    }

    // Checks email and password, returns the user if they are correct, otherwise null
    public User login(String email, String password) throws SQLException {

        User user = findByEmail(email);

        if (user == null) {
            return null;    // No user with this email
        }

        // Passwords are stored as SHA-256 hashes, so we compare the hashes
        if (password == null || !user.getPassword().equals(hashPassword(password))) {
            return null;    // Wrong password
        }

        return user;        // Login successful
    }
    // Checks the inputs, then saves the user. Throws an error with a readable message if something is wrong.
    public User register(String username, String email, String password) throws SQLException {

        if (username == null || username.trim().isEmpty()) {
            throw new IllegalArgumentException("Username cannot be empty.");
        }

        if (email == null || !email.contains("@") || !email.contains(".")) {
            throw new IllegalArgumentException("Please enter a valid email.");
        }

        if (password == null || password.length() < 4) {
            throw new IllegalArgumentException("Password must be at least 4 characters.");
        }

        User newUser = new User(username.trim(), email.trim(), hashPassword(password));

        try {
            return addUser(newUser);
        } catch (SQLException e) {
            String message = e.getMessage();
            if (message != null && message.contains("users.email")) {
                throw new IllegalArgumentException("This email is already registered.");
            }
            if (message != null && message.contains("users.username")) {
                throw new IllegalArgumentException("This username is already taken.");
            }
            throw e;
        }
    }

    // Turns a password into a SHA-256 hash, so we never store the real password
    public String hashPassword(String password) {

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(password.getBytes(StandardCharsets.UTF_8));

            StringBuilder hex = new StringBuilder();
            for (byte b : bytes) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();

        } catch (NoSuchAlgorithmException e) {
            // Every Java installation has SHA-256, so this should never happen
            throw new IllegalStateException("SHA-256 is not available.", e);
        }
    }

    // Answers are compared without caring about upper/lower case, Turkish letters or extra spaces
    public String hashAnswer(String answer) {
        return hashPassword(calculator.normalize(answer));
    }

    // ==================== REPORT METHODS ====================

    // Every report query joins users, so we also know the owner's username
    private static final String SELECT_REPORT =
            "SELECT items.*, users.username FROM items " +
            "JOIN users ON items.user_id = users.id ";

    // Saves a new report and sets its new id
    public Report addReport(Report report) throws SQLException {

        String sql = "INSERT INTO items (user_id, item_name, category, color, brand, " +
                "location, item_date, description, report_type, status, " +
                "security_question, security_answer) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     sql, Statement.RETURN_GENERATED_KEYS)) {

            statement.setInt(1, report.getUserId());
            statement.setString(2, report.getItemName());
            statement.setString(3, report.getCategory());
            statement.setString(4, report.getColor());
            statement.setString(5, report.getBrand());
            statement.setString(6, report.getLocation());
            statement.setString(7, report.getItemDate().toString());
            statement.setString(8, report.getDescription());
            statement.setString(9, report.getType().name());
            statement.setString(10, report.getStatus().name());
            statement.setString(11, report.getSecurityQuestion());

            // The answer is stored as a hash, like a password
            if (report.getSecurityAnswer() != null) {
                statement.setString(12, hashAnswer(report.getSecurityAnswer()));
            } else {
                statement.setNull(12, Types.VARCHAR);
            }
            statement.executeUpdate();

            // Forget the plain answer, so it is never sent back to a client
            report.setSecurityAnswer(null);

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    report.setId(keys.getInt(1));
                    return report;
                }
            }
        }

        throw new SQLException("Report could not be saved.");
    }

    // Returns the report with this id, or null
    public Report getReportById(int id) throws SQLException {

        String sql = SELECT_REPORT + "WHERE items.id = ?";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, id);
            ArrayList<Report> reports = readReports(statement);

            if (reports.isEmpty()) {
                return null;
            }
            return reports.get(0);
        }
    }

    // All reports of one user, newest first
    public ArrayList<Report> getReportsByUser(int userId) throws SQLException {

        String sql = SELECT_REPORT + "WHERE items.user_id = ? ORDER BY items.id DESC";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);
            return readReports(statement);
        }
    }

    // Open reports of one type (LOST or FOUND). Only the server uses this, when matching.
    // Users never get this list; they only see their own reports and their matches.
    public ArrayList<Report> getOpenReportsByType(Report.Type type) throws SQLException {

        String sql = SELECT_REPORT + "WHERE items.status = 'OPEN' AND items.report_type = ?";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, type.name());
            return readReports(statement);
        }
    }

    public void updateReportStatus(int reportId, Report.Status status) throws SQLException {

        String sql = "UPDATE items SET status = ? WHERE id = ?";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, status.name());
            statement.setInt(2, reportId);
            statement.executeUpdate();
        }
    }

    // Turns every row into a LostReport or FoundReport object
    private ArrayList<Report> readReports(PreparedStatement statement) throws SQLException {

        ArrayList<Report> reports = new ArrayList<Report>();

        try (ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                Report report;
                if (Report.Type.valueOf(result.getString("report_type")) == Report.Type.LOST) {
                    report = new LostReport();
                } else {
                    report = new FoundReport();
                }

                report.setId(result.getInt("id"));
                report.setUserId(result.getInt("user_id"));
                report.setOwnerName(result.getString("username"));
                report.setItemName(result.getString("item_name"));
                report.setCategory(result.getString("category"));
                report.setColor(result.getString("color"));
                report.setBrand(result.getString("brand"));
                report.setLocation(result.getString("location"));
                report.setDescription(result.getString("description"));
                report.setStatus(Report.Status.valueOf(result.getString("status")));
                report.setSecurityQuestion(result.getString("security_question"));
                // security_answer is never read here, so it never leaves the server

                String date = result.getString("item_date");
                if (date != null && !date.isEmpty()) {
                    report.setItemDate(LocalDate.parse(date));
                }

                reports.add(report);
            }
        }

        return reports;
    }

    // ==================== MATCH METHODS ====================

    // Saves a new PENDING match. Returns the new id,
    // or -1 if these two reports were already matched before.
    public int addMatch(int lostReportId, int foundReportId, double score) throws SQLException {

        String sql = "INSERT OR IGNORE INTO matches (lost_item_id, found_item_id, similarity_score) " +
                "VALUES (?, ?, ?)";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     sql, Statement.RETURN_GENERATED_KEYS)) {

            statement.setInt(1, lostReportId);
            statement.setInt(2, foundReportId);
            statement.setDouble(3, score);

            if (statement.executeUpdate() == 0) {
                return -1;     // UNIQUE (lost_item_id, found_item_id) already exists
            }

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
        }

        throw new SQLException("Match could not be saved.");
    }

    // Returns the match with both reports, or null
    public Match getMatchById(int matchId) throws SQLException {

        String sql = "SELECT * FROM matches WHERE id = ?";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, matchId);
            ArrayList<Match> matches = readMatches(statement);

            if (matches.isEmpty()) {
                return null;
            }
            return matches.get(0);
        }
    }

    // All matches where the user owns the lost or the found report, highest score first
    public ArrayList<Match> getMatchesForUser(int userId) throws SQLException {

        String sql = "SELECT matches.* FROM matches " +
                "JOIN items lost ON matches.lost_item_id = lost.id " +
                "JOIN items found ON matches.found_item_id = found.id " +
                "WHERE lost.user_id = ? OR found.user_id = ?";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);
            statement.setInt(2, userId);

            ArrayList<Match> matches = readMatches(statement);
            Collections.sort(matches);   // uses Match.compareTo (highest score first)
            return matches;
        }
    }

    // PENDING matches of a report, used to close them when another match is accepted
    private ArrayList<Match> getPendingMatchesForReport(int reportId) throws SQLException {

        String sql = "SELECT * FROM matches WHERE status = 'PENDING' " +
                "AND (lost_item_id = ? OR found_item_id = ?)";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, reportId);
            statement.setInt(2, reportId);
            return readMatches(statement);
        }
    }

    public void updateMatchStatus(int matchId, Match.Status status) throws SQLException {

        String sql = "UPDATE matches SET status = ? WHERE id = ?";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, status.name());
            statement.setInt(2, matchId);
            statement.executeUpdate();
        }
    }

    // Reads the rows, then loads the two reports of every match
    private ArrayList<Match> readMatches(PreparedStatement statement) throws SQLException {

        ArrayList<Match> matches = new ArrayList<Match>();

        try (ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                matches.add(new Match(
                        result.getInt("id"),
                        getReportById(result.getInt("lost_item_id")),
                        getReportById(result.getInt("found_item_id")),
                        result.getDouble("similarity_score"),
                        Match.Status.valueOf(result.getString("status"))));
            }
        }

        return matches;
    }

    // ==================== NOTIFICATION METHODS ====================

    // Saves a new unread notification. matchId can be 0 if it is not about a match.
    // The message is also added to "toSend" (userId -> messages), so the server
    // can send it to the user right away if they are online.
    public void addNotification(int userId, int matchId, String message,
                                       HashMap<Integer, ArrayList<String>> toSend) throws SQLException {

        String sql = "INSERT INTO notifications (user_id, match_id, message) VALUES (?, ?, ?)";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);
            if (matchId > 0) {
                statement.setInt(2, matchId);
            } else {
                statement.setNull(2, Types.INTEGER);
            }
            statement.setString(3, message);
            statement.executeUpdate();
        }

        if (!toSend.containsKey(userId)) {
            toSend.put(userId, new ArrayList<String>());
        }
        toSend.get(userId).add(message);
    }

    // All notifications of a user, newest first. Unread ones start with "[NEW] ".
    public ArrayList<String> getNotifications(int userId) throws SQLException {

        String sql = "SELECT message, is_read FROM notifications WHERE user_id = ? ORDER BY id DESC";
        ArrayList<String> notifications = new ArrayList<String>();

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);

            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    if (result.getInt("is_read") == 0) {
                        notifications.add("[NEW] " + result.getString("message"));
                    } else {
                        notifications.add(result.getString("message"));
                    }
                }
            }
        }

        return notifications;
    }

    public int countUnreadNotifications(int userId) throws SQLException {

        String sql = "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = 0";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return result.getInt(1);
                }
            }
        }

        return 0;
    }

    public void markNotificationsAsRead(int userId) throws SQLException {

        String sql = "UPDATE notifications SET is_read = 1 WHERE user_id = ?";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, userId);
            statement.executeUpdate();
        }
    }

    // ==================== MATCHING ====================
    // These methods are synchronized because every client has its own thread on the server:
    // two threads cannot accept the same match at the same time.
    // Each method returns the notifications it created (userId -> messages).

    // Compares a new report with all open reports of the opposite type.
    // Creates a match and two notifications for every score above the threshold.
    public synchronized HashMap<Integer, ArrayList<String>> findMatches(
            Report newReport, SimilarityStrategy strategy) throws SQLException {

        HashMap<Integer, ArrayList<String>> toSend = new HashMap<Integer, ArrayList<String>>();
        ArrayList<Report> candidates = getOpenReportsByType(newReport.getOppositeType());

        Iterator<Report> iterator = candidates.iterator();
        while (iterator.hasNext()) {
            Report candidate = iterator.next();

            // A user cannot match with their own report
            if (candidate.getUserId() == newReport.getUserId()) {
                continue;
            }

            Report lost;
            Report found;
            if (newReport.getType() == Report.Type.LOST) {
                lost = newReport;
                found = candidate;
            } else {
                lost = candidate;
                found = newReport;
            }

            double score = strategy.calculate(lost, found);
            if (score < strategy.getThreshold()) {
                continue;
            }

            int matchId = addMatch(lost.getId(), found.getId(), score);
            if (matchId < 0) {
                continue;      // already matched before
            }

            int percent = (int) Math.round(score * 100);

            addNotification(lost.getUserId(), matchId,
                    "Possible match (" + percent + "%) for your lost item '" + lost.getItemName() +
                    "': someone found '" + found.getItemName() + "' at " + found.getLocation() + ".", toSend);

            addNotification(found.getUserId(), matchId,
                    "Possible match (" + percent + "%) for the item you found '" + found.getItemName() +
                    "': someone lost '" + lost.getItemName() + "' at " + lost.getLocation() + ".", toSend);
        }

        return toSend;
    }

    public static final int MAX_WRONG_ANSWERS = 3;

    // Only the owner of the lost item can accept, and only with the correct answer
    // to the finder's security question.
    //  - Correct answer: both reports become MATCHED, other pending matches of these
    //    reports are rejected, and both users get each other's email.
    //  - Wrong answer: an error with the number of tries left.
    //  - 3rd wrong answer: the match is REJECTED and the finder is told.
    // Check the match status after calling this method to know which one happened.
    public synchronized HashMap<Integer, ArrayList<String>> acceptMatch(
            int matchId, int userId, String answer) throws SQLException {

        Match match = getMatchOfUser(matchId, userId);
        Report lost = match.getLostReport();
        Report found = match.getFoundReport();

        if (lost.getUserId() != userId) {
            throw new IllegalArgumentException(
                    "Only the person who lost the item can accept, by answering the security question.");
        }

        if (match.getStatus() != Match.Status.PENDING) {
            throw new IllegalArgumentException("Only pending matches can be accepted.");
        }

        if (lost.getStatus() != Report.Status.OPEN || found.getStatus() != Report.Status.OPEN) {
            throw new IllegalArgumentException("One of these items is already matched or returned.");
        }

        HashMap<Integer, ArrayList<String>> toSend = new HashMap<Integer, ArrayList<String>>();

        // ---------- Check the security answer ----------
        if (answer == null || !hashAnswer(answer).equals(getSecurityAnswerHash(found.getId()))) {

            int wrongAttempts = addWrongAttempt(matchId);

            if (wrongAttempts < MAX_WRONG_ANSWERS) {
                throw new IllegalArgumentException("Wrong answer. You have " +
                        (MAX_WRONG_ANSWERS - wrongAttempts) + " tries left.");
            }

            updateMatchStatus(matchId, Match.Status.REJECTED);
            addNotification(found.getUserId(), matchId,
                    "The possible match for '" + found.getItemName() + "' was rejected: " +
                    "the security question was answered wrong " + MAX_WRONG_ANSWERS + " times.", toSend);
            return toSend;
        }

        // ---------- Correct answer ----------
        updateMatchStatus(matchId, Match.Status.ACCEPTED);
        updateReportStatus(lost.getId(), Report.Status.MATCHED);
        updateReportStatus(found.getId(), Report.Status.MATCHED);

        // Close the other pending matches of both reports
        closeOtherMatches(lost.getId(), toSend);
        closeOtherMatches(found.getId(), toSend);

        User lostOwner = findById(lost.getUserId());
        User foundOwner = findById(found.getUserId());

        addNotification(lostOwner.getId(), matchId,
                "Match accepted for '" + lost.getItemName() + "'. Contact " +
                foundOwner.getUsername() + " (" + foundOwner.getEmail() + ") to get your item back.", toSend);

        addNotification(foundOwner.getId(), matchId,
                "Match accepted for '" + found.getItemName() + "': the owner answered your security question. " +
                "Contact " + lostOwner.getUsername() + " (" + lostOwner.getEmail() + ") to return the item.", toSend);

        return toSend;
    }

    // The stored hash of the answer, only used inside the server
    private String getSecurityAnswerHash(int reportId) throws SQLException {

        String sql = "SELECT security_answer FROM items WHERE id = ?";

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setInt(1, reportId);

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return result.getString("security_answer");
                }
            }
        }

        return null;
    }

    // Adds 1 to the wrong answers of a match and returns the new number
    private int addWrongAttempt(int matchId) throws SQLException {

        try (Connection connection = getConnection()) {

            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE matches SET wrong_attempts = wrong_attempts + 1 WHERE id = ?")) {
                update.setInt(1, matchId);
                update.executeUpdate();
            }

            try (PreparedStatement select = connection.prepareStatement(
                    "SELECT wrong_attempts FROM matches WHERE id = ?")) {
                select.setInt(1, matchId);

                try (ResultSet result = select.executeQuery()) {
                    if (result.next()) {
                        return result.getInt(1);
                    }
                }
            }
        }

        return 0;
    }

    // Rejects a match. The reports stay OPEN, so they can match with other reports.
    public synchronized HashMap<Integer, ArrayList<String>> rejectMatch(int matchId, int userId)
            throws SQLException {

        Match match = getMatchOfUser(matchId, userId);

        if (match.getStatus() != Match.Status.PENDING) {
            throw new IllegalArgumentException("Only pending matches can be rejected.");
        }

        HashMap<Integer, ArrayList<String>> toSend = new HashMap<Integer, ArrayList<String>>();
        updateMatchStatus(matchId, Match.Status.REJECTED);

        Report other = match.getOtherReport(userId);
        addNotification(other.getUserId(), matchId,
                "The possible match for '" + other.getItemName() + "' was rejected.", toSend);

        return toSend;
    }

    // After the item is given back, both reports become RETURNED
    public synchronized HashMap<Integer, ArrayList<String>> markReturned(int matchId, int userId)
            throws SQLException {

        Match match = getMatchOfUser(matchId, userId);

        if (match.getStatus() != Match.Status.ACCEPTED) {
            throw new IllegalArgumentException("Only accepted matches can be marked as returned.");
        }

        if (match.getLostReport().getStatus() == Report.Status.RETURNED) {
            throw new IllegalArgumentException("This item is already marked as returned.");
        }

        HashMap<Integer, ArrayList<String>> toSend = new HashMap<Integer, ArrayList<String>>();
        updateReportStatus(match.getLostReport().getId(), Report.Status.RETURNED);
        updateReportStatus(match.getFoundReport().getId(), Report.Status.RETURNED);

        Report other = match.getOtherReport(userId);
        addNotification(other.getUserId(), matchId,
                "'" + other.getItemName() + "' was marked as returned. Thank you for using IEUFind!", toSend);

        return toSend;
    }

    // Loads the match and checks that the user is part of it
    private Match getMatchOfUser(int matchId, int userId) throws SQLException {

        Match match = getMatchById(matchId);

        if (match == null) {
            throw new IllegalArgumentException("Match not found.");
        }

        if (!match.involvesUser(userId)) {
            throw new IllegalArgumentException("You can only change your own matches.");
        }

        return match;
    }

    // Rejects every other pending match of a report and tells the user on the other side
    private void closeOtherMatches(int reportId, HashMap<Integer, ArrayList<String>> toSend)
            throws SQLException {

        for (Match other : getPendingMatchesForReport(reportId)) {
            updateMatchStatus(other.getId(), Match.Status.REJECTED);

            Report otherSide;
            if (other.getLostReport().getId() == reportId) {
                otherSide = other.getFoundReport();
            } else {
                otherSide = other.getLostReport();
            }

            addNotification(otherSide.getUserId(), other.getId(),
                    "A possible match for '" + otherSide.getItemName() +
                    "' was closed because the other item was matched with another report.", toSend);
        }
    }
}
