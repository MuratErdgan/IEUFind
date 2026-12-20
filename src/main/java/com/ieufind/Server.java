package com.ieufind;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;

// Multi-threaded server: the loop accepts connections and gives
// every client its own thread (ClientHandler), like in Week 10.
public class Server implements Runnable {

    public static final int DEFAULT_PORT = 5050;

    private ServerSocket serverSocket;
    private SimilarityStrategy strategy;
    private volatile boolean running;

    // userId -> the connection of that user, only for users who are logged in
    private HashMap<Integer, ClientHandler> onlineClients = new HashMap<Integer, ClientHandler>();

    // All open connections, so we can close them when the server stops
    private ArrayList<ClientHandler> allClients = new ArrayList<ClientHandler>();

    // Use port 0 to let the system choose a free port (used in tests)
    public Server(int port) throws IOException, SQLException {
        DatabaseManager.createAllTables();
        strategy = new WeightedSimilarityCalculator();
        serverSocket = new ServerSocket(port);
    }

    public int getPort() {
        return serverSocket.getLocalPort();
    }

    @Override
    public void run() {

        running = true;
        System.out.println("IEUFind server is running on port " + getPort());

        while (running) {
            try {
                Socket socket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(socket);

                synchronized (this) {
                    allClients.add(handler);
                }

                Thread thread = new Thread(handler, "Client-" + socket.getPort());
                thread.start();

            } catch (IOException e) {
                if (running) {
                    System.out.println("Could not accept client: " + e.getMessage());
                }
            }
        }

        System.out.println("IEUFind server stopped.");
    }

    public void stop() {

        running = false;

        try {
            serverSocket.close();
        } catch (IOException e) {
            e.printStackTrace();
        }

        ArrayList<ClientHandler> copy;
        synchronized (this) {
            copy = new ArrayList<ClientHandler>(allClients);
        }
        for (ClientHandler handler : copy) {
            handler.close();
        }
    }

    // Sends the notifications to the users who are online.
    // Offline users will see them in the Notifications tab after logging in.
    private void sendNotifications(HashMap<Integer, ArrayList<String>> toSend) {

        for (Integer userId : toSend.keySet()) {
            ClientHandler handler;
            synchronized (this) {
                handler = onlineClients.get(userId);
            }

            if (handler != null) {
                for (String text : toSend.get(userId)) {
                    handler.send(Message.notification(text));
                }
            }
        }
    }

    // ==================== CLIENT HANDLER (inner class) ====================

    // Runs in its own thread and talks to one client.
    // It reads a Message, does the work, and writes back a RESPONSE message.
    // It is an inner class, so it can use onlineClients and strategy of the Server.
    private class ClientHandler implements Runnable {

        private Socket socket;
        private ObjectOutputStream output;
        private ObjectInputStream input;
        private User loggedInUser;       // null until the client logs in

        ClientHandler(Socket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {

            try {
                output = new ObjectOutputStream(socket.getOutputStream());
                output.flush();
                input = new ObjectInputStream(socket.getInputStream());

                while (true) {
                    Message request = (Message) input.readObject();
                    send(handle(request));
                }

            } catch (EOFException | SocketException e) {
                // The client closed the connection, this is normal
            } catch (IOException | ClassNotFoundException e) {
                System.out.println("Client error: " + e.getMessage());
            } finally {
                close();
            }
        }

        // synchronized: other client threads can also send notifications to this client
        synchronized void send(Message message) {

            if (output == null) {
                return;
            }

            try {
                output.writeObject(message);
                output.flush();
                output.reset();      // do not reuse old cached objects in the stream
            } catch (IOException e) {
                System.out.println("Could not send to client: " + e.getMessage());
            }
        }

        void close() {

            synchronized (Server.this) {
                if (loggedInUser != null && onlineClients.get(loggedInUser.getId()) == this) {
                    onlineClients.remove(loggedInUser.getId());
                }
                allClients.remove(this);
            }

            try {
                socket.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }

        private Message handle(Message request) {

            try {
                Message.Type type = request.getType();

                if (type != Message.Type.REGISTER && type != Message.Type.LOGIN && loggedInUser == null) {
                    return Message.error("Please log in first.");
                }

                switch (type) {
                    case REGISTER:
                        User user = DatabaseManager.register(request.getString("username"),
                                request.getString("email"), request.getString("password"));
                        return Message.response(true, "Registration successful. You can log in now.",
                                user.withoutPassword());
                    case LOGIN:
                        return login(request);
                    case LOGOUT:
                        logout();
                        return Message.response(true, "Logged out.", null);
                    case ADD_REPORT:
                        return addReport(request);
                    case GET_MY_REPORTS:
                        return Message.response(true, "", DatabaseManager.getReportsByUser(loggedInUser.getId()));
                    case GET_MY_MATCHES:
                        return Message.response(true, "", DatabaseManager.getMatchesForUser(loggedInUser.getId()));
                    case ACCEPT_MATCH:
                        return acceptMatch(request);
                    case REJECT_MATCH:
                        sendNotifications(DatabaseManager.rejectMatch(request.getInt("matchId"), loggedInUser.getId()));
                        return Message.response(true, "Match rejected.", null);
                    case MARK_RETURNED:
                        sendNotifications(DatabaseManager.markReturned(request.getInt("matchId"), loggedInUser.getId()));
                        return Message.response(true, "Item marked as returned.", null);
                    case GET_NOTIFICATIONS:
                        return Message.response(true, "", DatabaseManager.getNotifications(loggedInUser.getId()));
                    case MARK_NOTIFICATIONS_READ:
                        DatabaseManager.markNotificationsAsRead(loggedInUser.getId());
                        return Message.response(true, "All notifications marked as read.", null);
                    default:
                        return Message.error("Unknown request.");
                }

            } catch (IllegalArgumentException e) {
                return Message.error(e.getMessage());
            } catch (SQLException e) {
                e.printStackTrace();
                return Message.error("Database error: " + e.getMessage());
            }
        }

        private Message login(Message request) throws SQLException {

            User user = DatabaseManager.login(request.getString("email"), request.getString("password"));

            if (user == null) {
                return Message.error("Wrong email or password.");
            }

            logout();      // if this connection was logged in as someone else before
            loggedInUser = user;

            synchronized (Server.this) {
                onlineClients.put(user.getId(), this);
            }

            return Message.response(true, "Welcome, " + user.getUsername() + "!", user.withoutPassword());
        }

        private void logout() {

            if (loggedInUser == null) {
                return;
            }

            synchronized (Server.this) {
                if (onlineClients.get(loggedInUser.getId()) == this) {
                    onlineClients.remove(loggedInUser.getId());
                }
            }
            loggedInUser = null;
        }

        private Message acceptMatch(Message request) throws SQLException {

            int matchId = request.getInt("matchId");
            sendNotifications(DatabaseManager.acceptMatch(matchId, loggedInUser.getId(), request.getString("answer")));

            // A 3rd wrong answer rejects the match instead of accepting it
            if (DatabaseManager.getMatchById(matchId).getStatus() == Match.Status.REJECTED) {
                return Message.error("Wrong answer. The match was rejected after "
                        + DatabaseManager.MAX_WRONG_ANSWERS + " wrong answers.");
            }

            return Message.response(true, "Correct answer! Match accepted. Check your notifications for contact details.", null);
        }

        private Message addReport(Message request) throws SQLException {

            Report report = (Report) request.get("report");

            if (report == null) {
                throw new IllegalArgumentException("Report is missing.");
            }

            // The server decides who owns the report, not the client
            report.setUserId(loggedInUser.getId());
            report.setStatus(Report.Status.OPEN);
            report.validate();

            DatabaseManager.addReport(report);

            HashMap<Integer, ArrayList<String>> toSend = DatabaseManager.findMatches(report, strategy);
            sendNotifications(toSend);

            // Every match sends one notification to the owner of the new report
            int matchCount = 0;
            if (toSend.containsKey(loggedInUser.getId())) {
                matchCount = toSend.get(loggedInUser.getId()).size();
            }

            String text = "Report saved.";
            if (matchCount > 0) {
                text += " " + matchCount + " possible match(es) found! See the Matches tab.";
            }

            return Message.response(true, text, report);
        }
    }
}
