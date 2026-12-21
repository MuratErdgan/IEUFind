package com.ieufind;

import java.io.Serializable;

public class User implements Serializable {

    //avoid for InvalidClassException
    private static final long serialVersionUID = 1L;

    private int id;
    private String username;
    private String email;
    private String password;


    //for new users
    public User(String username, String email, String password) {
        this.username = username;
        this.email = email;
        this.password = password;
    }

    //for read from db
    public User(int id, String username, String email, String password) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.password = password;
    }

    public int getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getPassword() {
        return password;
    }

    // Returns a copy without the password, so the password hash is never sent to a client
    public User withoutPassword() {
        return new User(id, username, email, null);
    }

    @Override
    public String toString() {
        return "User{id=" + id + ", username='" + username + "', email='" + email + "'}";
    }
}
