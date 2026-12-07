package com.example.printtrack.model;

import org.json.JSONObject;

/**
 * Represents a signed-in user account.
 */
public class User {

    public static final String ROLE_STAFF_REQUESTER = "staff_requester";
    public static final String ROLE_PRINT_OPERATOR = "print_operator";

    private final int userId;
    private final String fullName;
    private final String username;
    private final String role;

    public User(int userId, String fullName, String username, String role) {
        this.userId = userId;
        this.fullName = fullName != null ? fullName : "";
        this.username = username != null ? username : "";
        this.role = role != null ? role : "";
    }

    public static User fromJson(JSONObject obj) {
        return new User(
                obj.optInt("user_id", 0),
                obj.optString("full_name", ""),
                obj.optString("username", ""),
                obj.optString("role", "")
        );
    }

    public int getUserId() {
        return userId;
    }

    public String getFullName() {
        return fullName;
    }

    public String getUsername() {
        return username;
    }

    public String getRole() {
        return role;
    }

    public boolean isStaffRequester() {
        return ROLE_STAFF_REQUESTER.equals(role);
    }

    public boolean isPrintOperator() {
        return ROLE_PRINT_OPERATOR.equals(role);
    }

    public String getRoleDisplayName() {
        if (isPrintOperator()) {
            return "Print Operator";
        }
        if (isStaffRequester()) {
            return "Staff Requester";
        }
        return role;
    }
}
