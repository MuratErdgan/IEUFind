package com.ieufind;

import java.io.IOException;
import java.net.BindException;
import java.sql.SQLException;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

// Main class of IEUFind.
//
//  - Run it normally: starts the server (if it is not already running) and opens a client window.
//    Run it a second time to open another client; the second one uses the same server.
//  - Run it with the argument "server": only the server runs, no window.
public class ErdoganBulut implements Runnable {

    public static final String HOST = "localhost";

    public static void main(String[] args) {

        boolean serverOnly = args.length > 0 && args[0].equalsIgnoreCase("server");

        ErdoganBulut app = new ErdoganBulut();
        app.startServer(serverOnly);

        if (!serverOnly) {
            // run() below opens the client window on the Swing thread
            SwingUtilities.invokeLater(app);
        }
    }

    private void startServer(boolean serverOnly) {

        try {
            Server server = new Server(Server.DEFAULT_PORT);
            Thread serverThread = new Thread(server, "IEUFind-Server");

            // With a window, the server should stop when the window is closed
            serverThread.setDaemon(!serverOnly);
            serverThread.start();

        } catch (BindException e) {
            // The port is in use, so another ErdoganBulut is already running the server
            System.out.println("Server is already running, starting only the client.");
        } catch (IOException | SQLException e) {
            System.out.println("Server could not start: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // Opens the client on the Swing thread
    @Override
    public void run() {

        try {
            MainFrame frame = new MainFrame(HOST, Server.DEFAULT_PORT);
            frame.start();

        } catch (IOException e) {
            JOptionPane.showMessageDialog(null,
                    "Could not connect to the server: " + e.getMessage(),
                    "IEUFind", JOptionPane.ERROR_MESSAGE);
        }
    }
}
