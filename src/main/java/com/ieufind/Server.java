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
    private DatabaseManager database;
    private volatile boolean running;

    // userId -> the connection of that user, only for users who are logged in
    private HashMap<Integer, ClientHandler> onlineClients = new HashMap<Integer, ClientHandler>();

    // All open connections, so we can close them when the server stops
    private ArrayList<ClientHandler> allClients = new ArrayList<ClientHandler>();

    // Use port 0 to let the system choose a free port (used in tests)
    public Server(int port) throws IOException, SQLException {
        database = new DatabaseManager();
        database.createAllTables();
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
                    handler.send(new Message(Message.Type.NOTIFICATION, text));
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
                    return new Message(false, "Please log in first.", null);
                }

                switch (type) {
                    case REGISTER:
                        User user = database.register(request.getString("username"),
                                request.getString("email"), request.getString("password"));
                        return new Message(true, "Registration successful. You can log in now.",
                                user.withoutPassword());
                    case LOGIN:
                        return login(request);
                    case LOGOUT:
                        logout();
                        return new Message(true, "Logged out.", null);
                    case ADD_REPORT:
                        return addReport(request);
                    case GET_MY_REPORTS:
                        return new Message(true, "", database.getReportsByUser(loggedInUser.getId()));
                    case GET_MY_MATCHES:
                        return new Message(true, "", database.getMatchesForUser(loggedInUser.getId()));
                    case ACCEPT_MATCH:
                        return acceptMatch(request);
                    case REJECT_MATCH:
                        sendNotifications(database.rejectMatch(request.getInt("matchId"), loggedInUser.getId()));
                        return new Message(true, "Match rejected.", null);
                    case MARK_RETURNED:
                        sendNotifications(database.markReturned(request.getInt("matchId"), loggedInUser.getId()));
                        return new Message(true, "Item marked as returned.", null);
                    case GET_NOTIFICATIONS:
                        return new Message(true, "", database.getNotifications(loggedInUser.getId()));
                    case MARK_NOTIFICATIONS_READ:
                        database.markNotificationsAsRead(loggedInUser.getId());
                        return new Message(true, "All notifications marked as read.", null);
                    default:
                        return new Message(false, "Unknown request.", null);
                }

            } catch (IllegalArgumentException e) {
                return new Message(false, e.getMessage(), null);
            } catch (SQLException e) {
                e.printStackTrace();
                return new Message(false, "Database error: " + e.getMessage(), null);
            }
        }

        private Message login(Message request) throws SQLException {

            User user = database.login(request.getString("email"), request.getString("password"));

            if (user == null) {
                return new Message(false, "Wrong email or password.", null);
            }

            logout();      // if this connection was logged in as someone else before
            loggedInUser = user;

            synchronized (Server.this) {
                onlineClients.put(user.getId(), this);
            }

            return new Message(true, "Welcome, " + user.getUsername() + "!", user.withoutPassword());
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
            sendNotifications(database.acceptMatch(matchId, loggedInUser.getId(), request.getString("answer")));

            // A 3rd wrong answer rejects the match instead of accepting it
            if (database.getMatchById(matchId).getStatus() == Match.Status.REJECTED) {
                return new Message(false, "Wrong answer. The match was rejected after "
                        + DatabaseManager.MAX_WRONG_ANSWERS + " wrong answers.", null);
            }

            return new Message(true, "Correct answer! Match accepted. Check your notifications for contact details.", null);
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

            database.addReport(report);

            HashMap<Integer, ArrayList<String>> toSend = database.findMatches(report, strategy);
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

            return new Message(true, text, report);
        }
    }
}
