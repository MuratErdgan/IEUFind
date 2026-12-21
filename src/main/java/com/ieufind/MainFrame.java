package com.ieufind;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

// The client: one window with buttons on the left and a text area on the right.
// Forms are shown with JOptionPane. It also holds the socket connection to the server.
public class MainFrame extends JFrame {

    private static final long serialVersionUID = 1L;

    private static final int ANSWER_TIMEOUT_SECONDS = 10;

    private static final String[] CATEGORIES = {
            "Electronics", "Wallet / Purse", "Keys", "ID / Card", "Bag",
            "Clothing", "Book / Notebook", "Accessory", "Other"
    };

    private static final String[] COLORS = {
            "", "Black", "White", "Gray", "Blue", "Red", "Green", "Yellow", "Brown", "Pink", "Silver"
    };

    private static final String[] LOCATIONS = {
            "Library", "Cafeteria", "A Block", "B Block", "C Block", "D Block",
            "Sports Center", "Parking Lot", "Shuttle Stop"
    };

    // Button texts. The listener uses them to know which button was clicked.
    private static final String LOST = "Report Lost Item";
    private static final String FOUND = "Report Found Item";
    private static final String MY_REPORTS = "My Reports";
    private static final String MY_MATCHES = "My Matches";
    private static final String ACCEPT = "Accept Match";
    private static final String REJECT = "Reject Match";
    private static final String RETURNED = "Mark as Returned";
    private static final String NOTIFICATIONS = "Notifications";
    private static final String LOGOUT = "Logout";

    // ---------- Connection ----------
    private Socket socket;
    private ObjectOutputStream output;
    private ObjectInputStream input;
    private LinkedBlockingQueue<Message> answers = new LinkedBlockingQueue<Message>();

    // ---------- Window ----------
    private User user;      // null until login
    private JLabel welcomeLabel = new JLabel(" ");
    private JTextArea outputArea = new JTextArea();

    public MainFrame(String host, int port) throws IOException {

        socket = new Socket(host, port);
        output = new ObjectOutputStream(socket.getOutputStream());
        output.flush();
        input = new ObjectInputStream(socket.getInputStream());

        ServerListenerThread listenerThread = new ServerListenerThread();
        listenerThread.setDaemon(true);
        listenerThread.start();

        setTitle("IEUFind");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(5, 5));

        welcomeLabel.setBorder(BorderFactory.createEmptyBorder(5, 5, 0, 5));
        add(welcomeLabel, BorderLayout.NORTH);

        // One listener object for all buttons
        MenuButtonListener listener = new MenuButtonListener();
        String[] buttonTexts = {LOST, FOUND, MY_REPORTS, MY_MATCHES,
                ACCEPT, REJECT, RETURNED, NOTIFICATIONS, LOGOUT};

        JPanel buttonPanel = new JPanel(new GridLayout(buttonTexts.length, 1, 5, 5));
        buttonPanel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
        for (String text : buttonTexts) {
            JButton button = new JButton(text);
            button.addActionListener(listener);
            buttonPanel.add(button);
        }
        add(buttonPanel, BorderLayout.WEST);

        outputArea.setEditable(false);
        outputArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        add(new JScrollPane(outputArea), BorderLayout.CENTER);

        setSize(900, 500);
        setLocationRelativeTo(null);
    }

    // Asks for email and password until the user logs in. Closes the app on "Exit".
    public void start() {

        while (user == null) {

            JTextField emailField = new JTextField(20);
            JPasswordField passwordField = new JPasswordField(20);

            JPanel panel = new JPanel(new GridLayout(2, 2, 5, 5));
            panel.add(new JLabel("Email:"));
            panel.add(emailField);
            panel.add(new JLabel("Password:"));
            panel.add(passwordField);

            String[] options = {"Login", "Register", "Exit"};
            int choice = JOptionPane.showOptionDialog(null, panel, "IEUFind - Login",
                    JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[0]);

            String email = emailField.getText().trim();
            String password = new String(passwordField.getPassword());

            if (choice == 0) {
                Message request = new Message(Message.Type.LOGIN);
                request.put("email", email);
                request.put("password", password);

                Message answer = sendRequest(request);
                if (answer != null) {
                    user = (User) answer.getResult();
                }

            } else if (choice == 1) {
                showRegisterForm(email);

            } else {
                System.exit(0);     // Exit button or window closed
            }
        }

        setTitle("IEUFind - " + user.getUsername());
        welcomeLabel.setText("Welcome, " + user.getUsername() + "!");
        outputArea.setText("");
        showMatches();
        setVisible(true);
    }

    // Register form: username, email, password and confirm password.
    // If something is wrong, the form opens again with the values the user already typed.
    private void showRegisterForm(String email) {

        JTextField usernameField = new JTextField(20);
        JTextField emailField = new JTextField(email, 20);
        JPasswordField passwordField = new JPasswordField(20);
        JPasswordField confirmField = new JPasswordField(20);

        JPanel panel = new JPanel(new GridLayout(4, 2, 5, 5));
        panel.add(new JLabel("Username:"));
        panel.add(usernameField);
        panel.add(new JLabel("Email:"));
        panel.add(emailField);
        panel.add(new JLabel("Password:"));
        panel.add(passwordField);
        panel.add(new JLabel("Confirm password:"));
        panel.add(confirmField);

        while (true) {
            int choice = JOptionPane.showConfirmDialog(null, panel, "IEUFind - Register",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (choice != JOptionPane.OK_OPTION) {
                return;       // cancelled, back to login
            }

            String password = new String(passwordField.getPassword());
            if (!password.equals(new String(confirmField.getPassword()))) {
                JOptionPane.showMessageDialog(null, "Passwords do not match.", "Register",
                        JOptionPane.WARNING_MESSAGE);
                continue;
            }

            Message request = new Message(Message.Type.REGISTER);
            request.put("username", usernameField.getText());
            request.put("email", emailField.getText());
            request.put("password", password);

            // The server checks empty username, wrong email and short password
            Message answer = sendRequest(request);
            if (answer != null) {
                JOptionPane.showMessageDialog(null, answer.getText());
                return;
            }
        }
    }

    // ==================== CONNECTION ====================

    // Sends a message and waits for the answer.
    // synchronized: only one request at a time, so answers do not get mixed.
    private synchronized Message send(Message request) throws IOException {

        output.writeObject(request);
        output.flush();
        output.reset();

        try {
            Message answer = answers.poll(ANSWER_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (answer == null) {
                throw new IOException("The server did not answer.");
            }
            return answer;

        } catch (InterruptedException e) {
            throw new IOException("Waiting for the server was interrupted.");
        }
    }

    // Sends a request and returns the answer. Shows an error and returns null if it fails.
    private Message sendRequest(Message request) {

        try {
            Message answer = send(request);

            if (!answer.isSuccess()) {
                JOptionPane.showMessageDialog(this, answer.getText(), "Error", JOptionPane.ERROR_MESSAGE);
                return null;
            }
            return answer;

        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Connection error: " + e.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
            return null;
        }
    }

    // ==================== BUTTON ACTIONS ====================

    @SuppressWarnings("unchecked")
    private void showReports(Message.Type type, String title) {

        Message answer = sendRequest(new Message(type));
        if (answer == null) {
            return;
        }

        ArrayList<Report> reports = (ArrayList<Report>) answer.getResult();
        outputArea.setText("===== " + title + " (" + reports.size() + ") =====\n\n");

        for (Report report : reports) {
            outputArea.append("#" + report.getId() + "  " + report.getType() + "  " + report.getItemName() +
                    "  [" + report.getStatus() + "]\n" +
                    "     " + report.getCategory() + ", " + report.getColor() + ", " + report.getBrand() +
                    " | " + report.getLocation() + " | " + report.getItemDate() +
                    " | by " + report.getOwnerName() + "\n" +
                    "     " + report.getDescription() + "\n\n");
        }
    }

    @SuppressWarnings("unchecked")
    private void showMatches() {

        Message answer = sendRequest(new Message(Message.Type.GET_MY_MATCHES));
        if (answer == null) {
            return;
        }

        ArrayList<Match> matches = (ArrayList<Match>) answer.getResult();
        outputArea.setText("===== MY MATCHES (" + matches.size() + ") =====\n");
        outputArea.append("Use the match number (#) for Accept, Reject or Mark as Returned.\n\n");

        for (Match match : matches) {
            Report mine = match.getReportOf(user.getId());
            Report other = match.getOtherReport(user.getId());

            outputArea.append("#" + match.getId() + "  " + match.getScorePercent() + "%  " +
                    "your " + mine.getType() + " '" + mine.getItemName() + "'  <->  " +
                    other.getType() + " '" + other.getItemName() + "' by " + other.getOwnerName() +
                    "  [" + match.getStatus() + "]\n" +
                    "     Their report: " + other.getCategory() + ", " + other.getColor() + ", " +
                    other.getBrand() + " | " + other.getLocation() + " | " + other.getItemDate() + "\n" +
                    "     " + other.getDescription() + "\n");

            // The owner of the lost item sees the finder's question
            if (mine.getType() == Report.Type.LOST && match.getStatus() == Match.Status.PENDING) {
                outputArea.append("     Security question: " + other.getSecurityQuestion() +
                        "  (answer it with Accept Match)\n");
            }
            outputArea.append("\n");
        }
    }

    @SuppressWarnings("unchecked")
    private void showNotifications() {

        Message answer = sendRequest(new Message(Message.Type.GET_NOTIFICATIONS));
        if (answer == null) {
            return;
        }

        ArrayList<String> notifications = (ArrayList<String>) answer.getResult();
        outputArea.setText("===== NOTIFICATIONS (" + notifications.size() + ") =====\n\n");
        for (String notification : notifications) {
            outputArea.append(notification + "\n\n");
        }

        // They are shown now, so they are not new anymore
        sendRequest(new Message(Message.Type.MARK_NOTIFICATIONS_READ));
    }

    // Shows the report form in a JOptionPane and sends the report
    private void showReportForm(Report.Type type) {

        JTextField nameField = new JTextField(20);
        JComboBox<String> categoryBox = new JComboBox<String>(CATEGORIES);
        JComboBox<String> colorBox = new JComboBox<String>(COLORS);
        JTextField brandField = new JTextField(20);
        JComboBox<String> locationBox = new JComboBox<String>(LOCATIONS);
        JTextField dateField = new JTextField(LocalDate.now().toString(), 20);
        JTextField descriptionField = new JTextField(20);
        JTextField questionField = new JTextField(20);
        JTextField answerField = new JTextField(20);

        // The user can also type a value that is not in the list
        colorBox.setEditable(true);
        locationBox.setEditable(true);

        Report report;
        if (type == Report.Type.LOST) {
            report = new LostReport();
        } else {
            report = new FoundReport();
        }

        JPanel panel = new JPanel(new GridLayout(0, 2, 5, 5));     // 0 = as many rows as needed
        panel.add(new JLabel("Item name *"));
        panel.add(nameField);
        panel.add(new JLabel("Category *"));
        panel.add(categoryBox);
        panel.add(new JLabel("Color"));
        panel.add(colorBox);
        panel.add(new JLabel("Brand"));
        panel.add(brandField);
        panel.add(new JLabel("Location *"));
        panel.add(locationBox);
        panel.add(new JLabel(report.getDateLabel() + " (yyyy-MM-dd) *"));
        panel.add(dateField);
        panel.add(new JLabel("Description"));
        panel.add(descriptionField);

        // Only the finder writes a security question; the owner must answer it to accept
        if (type == Report.Type.FOUND) {
            panel.add(new JLabel("Security question *"));
            panel.add(questionField);
            panel.add(new JLabel("Answer (kept secret) *"));
            panel.add(answerField);
        }

        int choice = JOptionPane.showConfirmDialog(this, panel, "New " + type + " report",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }

        report.setItemName(nameField.getText().trim());
        report.setCategory((String) categoryBox.getSelectedItem());
        report.setColor(colorBox.getEditor().getItem().toString().trim());
        report.setBrand(brandField.getText().trim());
        report.setLocation(locationBox.getEditor().getItem().toString().trim());
        report.setDescription(descriptionField.getText().trim());
        if (type == Report.Type.FOUND) {
            report.setSecurityQuestion(questionField.getText().trim());
            report.setSecurityAnswer(answerField.getText().trim());
        }

        try {
            report.setItemDate(LocalDate.parse(dateField.getText().trim()));
            report.validate();
        } catch (DateTimeParseException e) {
            JOptionPane.showMessageDialog(this, "Please write the date like 2026-12-20.");
            return;
        } catch (IllegalArgumentException e) {
            JOptionPane.showMessageDialog(this, e.getMessage());
            return;
        }

        Message request = new Message(Message.Type.ADD_REPORT);
        request.put("report", report);

        Message answer = sendRequest(request);
        if (answer != null) {
            JOptionPane.showMessageDialog(this, answer.getText());
            showReports(Message.Type.GET_MY_REPORTS, "MY REPORTS");
        }
    }

    // Asks for a match number, then sends ACCEPT_MATCH, REJECT_MATCH or MARK_RETURNED
    private void changeMatch(Message.Type type) {

        String text = JOptionPane.showInputDialog(this, "Match number (#):");
        if (text == null) {
            return;       // cancelled
        }

        int matchId;
        try {
            matchId = Integer.parseInt(text.replace("#", "").trim());
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Please enter a number.");
            return;
        }

        Message request = new Message(type);
        request.put("matchId", matchId);

        if (type == Message.Type.ACCEPT_MATCH) {
            String question = findSecurityQuestion(matchId);
            if (question == null) {
                return;
            }

            String securityAnswer = JOptionPane.showInputDialog(this,
                    "Security question from the finder:\n" + question, "Accept Match",
                    JOptionPane.QUESTION_MESSAGE);
            if (securityAnswer == null) {
                return;       // cancelled
            }
            request.put("answer", securityAnswer);
        }

        Message answer = sendRequest(request);
        if (answer != null) {
            JOptionPane.showMessageDialog(this, answer.getText());
        }
        showMatches();
    }

    // Finds the finder's security question of a match. Shows a message and returns null
    // if the match does not exist or the user is not the owner of the lost item.
    @SuppressWarnings("unchecked")
    private String findSecurityQuestion(int matchId) {

        Message answer = sendRequest(new Message(Message.Type.GET_MY_MATCHES));
        if (answer == null) {
            return null;
        }

        for (Match match : (ArrayList<Match>) answer.getResult()) {
            if (match.getId() == matchId) {
                if (match.getLostReport().getUserId() != user.getId()) {
                    JOptionPane.showMessageDialog(this,
                            "Only the person who lost the item can accept, by answering the security question.");
                    return null;
                }
                return match.getFoundReport().getSecurityQuestion();
            }
        }

        JOptionPane.showMessageDialog(this, "There is no match with number #" + matchId + ".");
        return null;
    }

    // ==================== INNER CLASSES ====================

    // One listener for all buttons. getActionCommand() returns the text of the clicked button.
    private class MenuButtonListener implements ActionListener {

        @Override
        public void actionPerformed(ActionEvent event) {

            String command = event.getActionCommand();

            if (command.equals(LOST)) {
                showReportForm(Report.Type.LOST);
            } else if (command.equals(FOUND)) {
                showReportForm(Report.Type.FOUND);
            } else if (command.equals(MY_REPORTS)) {
                showReports(Message.Type.GET_MY_REPORTS, "MY REPORTS");
            } else if (command.equals(MY_MATCHES)) {
                showMatches();
            } else if (command.equals(ACCEPT)) {
                changeMatch(Message.Type.ACCEPT_MATCH);
            } else if (command.equals(REJECT)) {
                changeMatch(Message.Type.REJECT_MATCH);
            } else if (command.equals(RETURNED)) {
                changeMatch(Message.Type.MARK_RETURNED);
            } else if (command.equals(NOTIFICATIONS)) {
                showNotifications();
            } else if (command.equals(LOGOUT)) {
                sendRequest(new Message(Message.Type.LOGOUT));
                user = null;
                setVisible(false);
                start();          // ask for login again
            }
        }
    }

    // Reads everything the server sends. Answers go into the queue for send(),
    // notifications are shown in the window.
    private class ServerListenerThread extends Thread {

        @Override
        public void run() {

            try {
                while (true) {
                    Message message = (Message) input.readObject();

                    if (message.getType() == Message.Type.NOTIFICATION) {
                        // Swing must only be changed on the Swing thread
                        SwingUtilities.invokeLater(new ShowNotificationTask(message.getText()));
                    } else {
                        answers.put(message);
                    }
                }

            } catch (IOException | ClassNotFoundException | InterruptedException e) {
                SwingUtilities.invokeLater(new ShowNotificationTask("Connection to the server was lost."));
            }
        }
    }

    // Runs on the Swing thread: adds the notification to the text area and shows a popup
    private class ShowNotificationTask implements Runnable {

        private String text;

        ShowNotificationTask(String text) {
            this.text = text;
        }

        @Override
        public void run() {

            if (user == null) {
                return;       // nobody is logged in
            }

            outputArea.append("\n*** NEW NOTIFICATION: " + text + "\n");
            JOptionPane.showMessageDialog(MainFrame.this, text, "IEUFind Notification",
                    JOptionPane.INFORMATION_MESSAGE);
        }
    }
}
