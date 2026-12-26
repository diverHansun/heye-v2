package cn.heye.model;

import jakarta.persistence.*;

@Entity
@Table(name = "accounts")
public class Account {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String username;
    private String passwordHash;
    private String nickname;
    private String role;
    private String intro;
    private boolean enabled = true;

    protected Account() {}

    public Account(
            String username, String passwordHash, String role, String nickname, String intro) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
        updateProfile(nickname, intro);
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void updateProfile(String nickname, String intro) {
        this.nickname = nickname;
        this.intro = intro;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getNickname() {
        return nickname;
    }

    public String getRole() {
        return role;
    }

    public String getIntro() {
        return intro;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isFarmer() {
        return "FARMER".equals(role);
    }

    public String getDashboard() {
        return isAdmin() ? "/admin/dashboard" : "/farmer/dashboard";
    }

    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }

    public boolean isManager() {
        return isAdmin() || "FARMER".equals(role);
    }

    public boolean canManage(Account owner) {
        return isAdmin() || id.equals(owner.id);
    }
}
