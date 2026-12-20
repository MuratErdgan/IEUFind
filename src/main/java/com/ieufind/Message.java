package com.ieufind;

import java.io.Serializable;
import java.util.HashMap;

// Everything sent over the socket is a Message (with ObjectOutputStream, so it is Serializable).
//  - The client sends a request, e.g. type LOGIN with "email" and "password".
//  - The server answers with type RESPONSE (success or error, a text and maybe a "result").
//  - The server can also send type NOTIFICATION on its own, when a match is found.
public class Message implements Serializable {

    private static final long serialVersionUID = 1L;

    public enum Type {
        // requests from the client
        REGISTER, LOGIN, LOGOUT, ADD_REPORT,
        GET_MY_REPORTS, GET_MY_MATCHES,
        ACCEPT_MATCH, REJECT_MATCH, MARK_RETURNED,
        GET_NOTIFICATIONS, MARK_NOTIFICATIONS_READ,
        // messages from the server
        RESPONSE, NOTIFICATION
    }

    private Type type;
    private boolean success = true;
    private String text = "";
    private HashMap<String, Serializable> data = new HashMap<String, Serializable>();

    public Message(Type type) {
        this.type = type;
    }

    // Answer from the server. result can be null.
    public static Message response(boolean success, String text, Serializable result) {
        Message message = new Message(Type.RESPONSE);
        message.success = success;
        message.text = text;
        message.put("result", result);
        return message;
    }

    public static Message error(String text) {
        return response(false, text, null);
    }

    public static Message notification(String text) {
        Message message = new Message(Type.NOTIFICATION);
        message.text = text;
        return message;
    }

    public Type getType() {
        return type;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getText() {
        return text;
    }

    public void put(String key, Serializable value) {
        data.put(key, value);
    }

    public Serializable get(String key) {
        return data.get(key);
    }

    public Serializable getResult() {
        return data.get("result");
    }

    public String getString(String key) {
        return (String) data.get(key);
    }

    public int getInt(String key) {
        Integer value = (Integer) data.get(key);
        if (value == null) {
            return 0;
        }
        return value;
    }

    @Override
    public String toString() {
        return "Message{" + type + ", success=" + success + ", text='" + text + "'}";
    }
}
