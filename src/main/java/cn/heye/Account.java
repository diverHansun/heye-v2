package cn.heye;

import jakarta.persistence.*;

@Entity
@Table(name = "accounts")
public class Account {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    String username;
    String passwordHash;
    String nickname;
    String role;
    String intro;
    boolean enabled = true;

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getNickname() { return nickname; }
    public String getRole() { return role; }
    public String getIntro() { return intro; }
    public boolean isEnabled() { return enabled; }
    public boolean isFarmer() { return "FARMER".equals(role); }
    public String getDashboard() { return isAdmin() ? "/admin/dashboard" : "/farmer/dashboard"; }

    public boolean isAdmin() { return "ADMIN".equals(role); }
    public boolean isManager() { return isAdmin() || "FARMER".equals(role); }
    public boolean canManage(Account owner) { return isAdmin() || id.equals(owner.id); }
}
